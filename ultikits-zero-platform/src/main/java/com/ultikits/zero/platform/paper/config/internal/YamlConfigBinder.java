package com.ultikits.zero.platform.paper.config.internal;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.NotEmpty;
import com.ultikits.zero.kernel.config.Range;
import com.ultikits.zero.kernel.config.Size;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.bukkit.plugin.java.JavaPlugin;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * Binds a {@link ConfigModel} to a YAML file. Values are validated before any field changes;
 * missing keys are appended with their comments while existing comments and unknown keys stay
 * untouched.
 */
public final class YamlConfigBinder {

    private static final Pattern KEY_LINE = Pattern.compile("^(\\s*)([A-Za-z0-9_.-]+):(.*)$");

    private final JavaPlugin plugin;

    public YamlConfigBinder(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public void bind(ConfigModel model, Class<?> type) {
        ConfigFile configFile = type.getAnnotation(ConfigFile.class);
        if (configFile == null) {
            throw fail(
                    ErrorCode.CONFIG_VALIDATION_FAILED, "missing @ConfigFile on " + type.getName());
        }
        Path file = resolveFile(configFile.value());
        Map<String, Object> root = read(file);
        List<FieldBinding> bindings = bindings(type);

        Map<Field, Object> staged = new LinkedHashMap<>();
        List<MissingEntry> missing = new ArrayList<>();
        for (FieldBinding binding : bindings) {
            Object raw = valueAt(root, binding.path());
            Object value;
            if (raw == null) {
                value = readField(binding.field(), model);
                missing.add(new MissingEntry(binding.path(), value, binding.comment()));
            } else {
                try {
                    value = convert(raw, binding.field().getType());
                } catch (IllegalArgumentException failure) {
                    throw fail(
                            ErrorCode.CONFIG_VALIDATION_FAILED,
                            binding.path() + ": " + failure.getMessage());
                }
            }
            validate(binding, value);
            staged.put(binding.field(), value);
        }

        if (!missing.isEmpty()) {
            writeMissing(file, missing);
        }
        for (Map.Entry<Field, Object> entry : staged.entrySet()) {
            writeField(entry.getKey(), model, entry.getValue());
        }
        attachReloader(model, type);
    }

    private List<FieldBinding> bindings(Class<?> type) {
        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> current = type;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            hierarchy.add(0, current);
        }
        Map<String, FieldBinding> byPath = new LinkedHashMap<>();
        for (Class<?> current : hierarchy) {
            for (Field field : current.getDeclaredFields()) {
                Entry entry = field.getAnnotation(Entry.class);
                if (entry == null) {
                    continue;
                }
                if (Modifier.isStatic(field.getModifiers())) {
                    throw fail(
                            ErrorCode.CONFIG_VALIDATION_FAILED,
                            "configuration fields must not be static: " + field);
                }
                String path = entry.path().isBlank() ? field.getName() : entry.path().trim();
                if (!validPath(path)) {
                    throw fail(ErrorCode.CONFIG_VALIDATION_FAILED, "invalid entry path: " + path);
                }
                if (byPath.putIfAbsent(path, new FieldBinding(field, path, entry.comment()))
                        != null) {
                    throw fail(ErrorCode.CONFIG_DUPLICATE_KEY, "entry declared twice: " + path);
                }
            }
        }
        return List.copyOf(byPath.values());
    }

    private static boolean validPath(String path) {
        for (String part : path.split("\\.", -1)) {
            if (part.isEmpty() || !part.matches("[A-Za-z0-9_-]+")) {
                return false;
            }
        }
        return true;
    }

    private Path resolveFile(String value) {
        if (value == null || value.isBlank()) {
            throw fail(ErrorCode.CONFIG_VALIDATION_FAILED, "@ConfigFile needs a path");
        }
        Path relative;
        try {
            relative = Path.of(value);
        } catch (InvalidPathException failure) {
            throw fail(ErrorCode.CONFIG_VALIDATION_FAILED, "invalid configuration path: " + value);
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if (relative.isAbsolute()
                || relative.normalize().startsWith("..")
                || (!lower.endsWith(".yml") && !lower.endsWith(".yaml"))) {
            throw fail(
                    ErrorCode.CONFIG_VALIDATION_FAILED,
                    "configuration path must be a relative .yml file: " + value);
        }
        return plugin.getDataFolder().toPath().resolve(relative);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> read(Path file) {
        if (!Files.exists(file)) {
            return new LinkedHashMap<>();
        }
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Object loaded = yaml.load(reader);
            if (loaded == null) {
                return new LinkedHashMap<>();
            }
            if (!(loaded instanceof Map<?, ?> map)) {
                throw fail(
                        ErrorCode.CONFIG_VALIDATION_FAILED,
                        "configuration root must be a mapping: " + file);
            }
            return (Map<String, Object>) normalize(map);
        } catch (IOException | YAMLException failure) {
            throw fail(
                    ErrorCode.CONFIG_VALIDATION_FAILED,
                    "cannot read " + file + ": " + failure.getMessage(),
                    failure);
        }
    }

    private static Object normalize(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw fail(
                            ErrorCode.CONFIG_VALIDATION_FAILED,
                            "configuration keys must be strings");
                }
                normalized.put(key, normalize(entry.getValue()));
            }
            return normalized;
        }
        if (value instanceof List<?> list) {
            List<Object> normalized = new ArrayList<>(list.size());
            for (Object element : list) {
                normalized.add(normalize(element));
            }
            return normalized;
        }
        return value;
    }

    private static Object valueAt(Map<String, Object> root, String path) {
        Object current = root;
        for (String part : path.split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(part);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    private static Object convert(Object raw, Class<?> type) {
        if (type == String.class) {
            if (raw instanceof Collection<?> || raw instanceof Map<?, ?>) {
                throw new IllegalArgumentException("expected a string");
            }
            return String.valueOf(raw);
        }
        if (type == boolean.class || type == Boolean.class) {
            if (raw instanceof Boolean value) {
                return value;
            }
            String value = String.valueOf(raw).toLowerCase(Locale.ROOT);
            if (value.equals("true") || value.equals("yes") || value.equals("on")) {
                return true;
            }
            if (value.equals("false") || value.equals("no") || value.equals("off")) {
                return false;
            }
            throw new IllegalArgumentException("expected a boolean");
        }
        if (type == int.class || type == Integer.class) {
            return number(raw, Integer.MIN_VALUE, Integer.MAX_VALUE).intValue();
        }
        if (type == long.class || type == Long.class) {
            return number(raw, Long.MIN_VALUE, Long.MAX_VALUE).longValue();
        }
        if (type == double.class || type == Double.class) {
            return number(raw, -Double.MAX_VALUE, Double.MAX_VALUE).doubleValue();
        }
        if (type == float.class || type == Float.class) {
            return number(raw, -Double.MAX_VALUE, Double.MAX_VALUE).floatValue();
        }
        if (type == List.class) {
            if (!(raw instanceof List<?> list)) {
                throw new IllegalArgumentException("expected a list");
            }
            List<String> values = new ArrayList<>(list.size());
            for (Object element : list) {
                values.add(String.valueOf(element));
            }
            return List.copyOf(values);
        }
        if (type.isEnum()) {
            String value = String.valueOf(raw);
            return enumValue(type, value);
        }
        throw new IllegalArgumentException(
                "unsupported configuration type: " + type.getSimpleName());
    }

    private static Number number(Object raw, double min, double max) {
        Number value;
        if (raw instanceof Number number) {
            value = number;
        } else {
            try {
                value = Double.parseDouble(String.valueOf(raw));
            } catch (NumberFormatException failure) {
                throw new IllegalArgumentException("expected a number");
            }
        }
        double asDouble = value.doubleValue();
        if (asDouble < min || asDouble > max) {
            throw new IllegalArgumentException("number is out of range");
        }
        return value;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(Class<?> type, String value) {
        for (Object constant : ((Class<? extends Enum>) type).getEnumConstants()) {
            if (((Enum) constant).name().equalsIgnoreCase(value)) {
                return constant;
            }
        }
        throw new IllegalArgumentException(
                "expected one of " + java.util.Arrays.toString(type.getEnumConstants()));
    }

    private static void validate(FieldBinding binding, Object value) {
        Range range = binding.field().getAnnotation(Range.class);
        if (range != null) {
            if (!(value instanceof Number number)) {
                throw fail(
                        ErrorCode.CONFIG_VALIDATION_FAILED,
                        binding.path() + ": @Range needs a number");
            }
            long asLong = number.longValue();
            if (asLong < range.min() || asLong > range.max()) {
                throw fail(
                        ErrorCode.CONFIG_VALIDATION_FAILED,
                        binding.path()
                                + ": expected "
                                + range.min()
                                + ".."
                                + range.max()
                                + ", got "
                                + asLong);
            }
        }
        com.ultikits.zero.kernel.config.Pattern pattern =
                binding.field().getAnnotation(com.ultikits.zero.kernel.config.Pattern.class);
        if (pattern != null) {
            if (!(value instanceof String text)) {
                throw fail(
                        ErrorCode.CONFIG_VALIDATION_FAILED,
                        binding.path() + ": @Pattern needs a string");
            }
            try {
                if (!Pattern.compile(pattern.value()).matcher(text).matches()) {
                    throw fail(
                            ErrorCode.CONFIG_VALIDATION_FAILED,
                            binding.path() + ": value does not match " + pattern.value());
                }
            } catch (PatternSyntaxException failure) {
                throw fail(
                        ErrorCode.CONFIG_VALIDATION_FAILED,
                        binding.path() + ": invalid @Pattern expression");
            }
        }
        Size size = binding.field().getAnnotation(Size.class);
        if (size != null) {
            int length = length(value, binding.path());
            if (length < size.min() || length > size.max()) {
                throw fail(
                        ErrorCode.CONFIG_VALIDATION_FAILED,
                        binding.path()
                                + ": expected length "
                                + size.min()
                                + ".."
                                + size.max()
                                + ", got "
                                + length);
            }
        }
        if (binding.field().isAnnotationPresent(NotEmpty.class)) {
            int length = length(value, binding.path());
            if (length == 0) {
                throw fail(
                        ErrorCode.CONFIG_VALIDATION_FAILED, binding.path() + ": must not be empty");
            }
        }
    }

    private static int length(Object value, String path) {
        if (value instanceof String text) {
            return text.length();
        }
        if (value instanceof Collection<?> collection) {
            return collection.size();
        }
        throw fail(
                ErrorCode.CONFIG_VALIDATION_FAILED,
                path + ": @Size/@NotEmpty needs a string or list");
    }

    private static Object readField(Field field, Object model) {
        try {
            field.setAccessible(true);
            return field.get(model);
        } catch (IllegalAccessException failure) {
            throw fail(ErrorCode.CONFIG_VALIDATION_FAILED, "cannot read " + field, failure);
        }
    }

    private static void writeField(Field field, Object model, Object value) {
        try {
            field.setAccessible(true);
            field.set(model, value);
        } catch (IllegalAccessException failure) {
            throw fail(ErrorCode.CONFIG_VALIDATION_FAILED, "cannot write " + field, failure);
        }
    }

    private void attachReloader(ConfigModel model, Class<?> type) {
        try {
            Field field = ConfigModel.class.getDeclaredField("reloader");
            field.setAccessible(true);
            field.set(model, (Runnable) () -> bind(model, type));
        } catch (ReflectiveOperationException failure) {
            throw fail(ErrorCode.CONFIG_VALIDATION_FAILED, "cannot attach the reloader", failure);
        }
    }

    private void writeMissing(Path file, List<MissingEntry> missing) {
        List<String> lines = new ArrayList<>();
        if (Files.exists(file)) {
            try {
                lines.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
            } catch (IOException failure) {
                throw fail(ErrorCode.CONFIG_NOT_WRITABLE, "cannot read " + file, failure);
            }
        }
        for (MissingEntry entry : missing) {
            Map<String, LineInfo> paths = index(lines);
            if (paths.containsKey(entry.path())) {
                continue;
            }
            Insertion insertion = locate(lines, entry.path(), paths);
            List<String> block =
                    block(
                            entry.path().split("\\."),
                            entry.value(),
                            entry.comment(),
                            insertion.indent());
            lines.addAll(insertion.position(), block);
        }
        writeAtomically(file, lines);
    }

    private static Insertion locate(List<String> lines, String path, Map<String, LineInfo> paths) {
        String[] parts = path.split("\\.");
        for (int length = parts.length - 1; length >= 1; length--) {
            String ancestor = String.join(".", java.util.Arrays.copyOf(parts, length));
            LineInfo info = paths.get(ancestor);
            if (info != null) {
                int position = info.line() + 1;
                while (position < lines.size()) {
                    String line = lines.get(position);
                    if (line.isBlank()) {
                        position++;
                        continue;
                    }
                    if (indentOf(line) > info.indent()) {
                        position++;
                        continue;
                    }
                    break;
                }
                return new Insertion(position, info.indent() + 2);
            }
        }
        return new Insertion(lines.size(), 0);
    }

    private static Map<String, LineInfo> index(List<String> lines) {
        Map<String, LineInfo> paths = new LinkedHashMap<>();
        Deque<LineInfo> stack = new ArrayDeque<>();
        for (int lineNumber = 0; lineNumber < lines.size(); lineNumber++) {
            String line = stripComment(lines.get(lineNumber));
            if (line.isBlank()) {
                continue;
            }
            Matcher matcher = KEY_LINE.matcher(line);
            if (!matcher.matches()) {
                continue;
            }
            int indent = matcher.group(1).length();
            String key = matcher.group(2);
            String rest = matcher.group(3).trim();
            while (!stack.isEmpty() && stack.peek().indent() >= indent) {
                stack.pop();
            }
            String path = stack.isEmpty() ? key : stack.peek().path() + "." + key;
            LineInfo info = new LineInfo(lineNumber, indent, path);
            paths.put(path, info);
            if (rest.isEmpty()) {
                stack.push(info);
            }
        }
        return paths;
    }

    private static String stripComment(String line) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int index = 0; index < line.length(); index++) {
            char current = line.charAt(index);
            if (current == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (current == '"' && !inSingle) {
                inDouble = !inDouble;
            } else if (current == '#' && !inSingle && !inDouble) {
                return line.substring(0, index);
            }
        }
        return line;
    }

    private static int indentOf(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') {
            indent++;
        }
        return indent;
    }

    private static List<String> block(String[] parts, Object value, String comment, int indent) {
        List<String> block = new ArrayList<>();
        for (int index = 0; index < parts.length - 1; index++) {
            block.add(" ".repeat(indent + index * 2) + parts[index] + ":");
        }
        int leafIndent = indent + Math.max(0, parts.length - 1) * 2;
        if (comment != null && !comment.isBlank()) {
            block.add(" ".repeat(leafIndent) + "# " + comment);
        }
        block.add(" ".repeat(leafIndent) + parts[parts.length - 1] + ": " + yamlValue(value));
        return block;
    }

    private static String yamlValue(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Boolean || value instanceof Number) {
            return value.toString();
        }
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        if (value instanceof Collection<?> collection) {
            List<String> values = new ArrayList<>(collection.size());
            for (Object element : collection) {
                values.add(yamlValue(element));
            }
            return "[" + String.join(", ", values) + "]";
        }
        String text = String.valueOf(value);
        if (text.isEmpty()
                || !text.equals(text.trim())
                || text.matches(".*[:#\\[\\]{}\"'&*!|>%@`].*")) {
            return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
        }
        return text;
    }

    private static void writeAtomically(Path file, List<String> lines) {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temporary =
                    Files.createTempFile(
                            parent == null ? file.toAbsolutePath().getParent() : parent,
                            file.getFileName().toString(),
                            ".tmp");
            try {
                Files.write(temporary, lines, StandardCharsets.UTF_8);
                try {
                    Files.move(
                            temporary,
                            file,
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException failure) {
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException failure) {
            throw fail(ErrorCode.CONFIG_NOT_WRITABLE, "cannot write " + file, failure);
        }
    }

    private static ZeroException fail(ErrorCode code, String message) {
        return new ZeroException(code, message);
    }

    private static ZeroException fail(ErrorCode code, String message, Throwable cause) {
        return new ZeroException(code, message, cause);
    }

    private record FieldBinding(Field field, String path, String comment) {}

    private record MissingEntry(String path, Object value, String comment) {}

    private record LineInfo(int line, int indent, String path) {}

    private record Insertion(int position, int indent) {}
}
