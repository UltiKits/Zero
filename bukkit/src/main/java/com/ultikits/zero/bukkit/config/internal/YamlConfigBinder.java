package com.ultikits.zero.bukkit.config.internal;

import com.ultikits.zero.api.config.spi.ConfigBinder;
import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.NotEmpty;
import com.ultikits.zero.kernel.config.Range;
import com.ultikits.zero.kernel.config.Size;
import com.ultikits.zero.kernel.config.spi.ConfigConverter;
import com.ultikits.zero.kernel.runtime.Diagnostic;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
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
 * untouched. {@link ConfigModel#save()} writes the current field values through the same
 * line-preserving document writer.
 */
public final class YamlConfigBinder implements ConfigBinder {

    private final JavaPlugin plugin;
    private final Map<Class<?>, ConfigConverter<?>> converters;

    public YamlConfigBinder(JavaPlugin plugin) {
        this(plugin, Map.of());
    }

    public YamlConfigBinder(JavaPlugin plugin, Map<Class<?>, ConfigConverter<?>> converters) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.converters = Objects.requireNonNull(converters, "converters");
    }

    @Override
    public void bind(ConfigModel model, Class<?> type) {
        ConfigFile configFile = type.getAnnotation(ConfigFile.class);
        if (configFile == null) {
            throw fail(
                    ErrorCode.CONFIG_VALIDATION_FAILED, "missing @ConfigFile on " + type.getName());
        }
        Path file = resolveFile(configFile.value());
        Map<String, Object> root = read(file);
        List<Diagnostic> errors = new ArrayList<>();
        List<FieldBinding> bindings = bindings(type, file, errors);

        Map<Field, Object> staged = new LinkedHashMap<>();
        List<YamlConfigWriter.MissingEntry> missing = new ArrayList<>();
        for (FieldBinding binding : bindings) {
            Object raw = valueAt(root, binding.path());
            Object value;
            if (raw == null) {
                value = readField(binding.field(), model);
                missing.add(
                        new YamlConfigWriter.MissingEntry(
                                binding.path(), value, binding.comment()));
            } else {
                try {
                    value = ConfigValues.convert(raw, binding.type(), converters);
                } catch (IllegalArgumentException failure) {
                    errors.add(configDiagnostic(file, binding.path(), failure.getMessage()));
                    continue;
                }
            }
            String violation = validate(binding, value);
            if (violation != null) {
                errors.add(configDiagnostic(file, binding.path(), violation));
                continue;
            }
            staged.put(binding.field(), value);
        }

        if (!errors.isEmpty()) {
            throw new ZeroException(errors);
        }
        if (!missing.isEmpty()) {
            YamlConfigWriter.writeMissing(file, missing, converters);
        }
        for (Map.Entry<Field, Object> entry : staged.entrySet()) {
            writeField(entry.getKey(), model, entry.getValue());
        }
        attachActions(model, type);
        model.completeBinding();
    }

    private List<FieldBinding> bindings(Class<?> type, Path file, List<Diagnostic> errors) {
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
                    errors.add(
                            configDiagnostic(
                                    file,
                                    field.getName(),
                                    "configuration fields must not be static"));
                    continue;
                }
                String path = entry.path().isBlank() ? field.getName() : entry.path().trim();
                if (!validPath(path)) {
                    errors.add(configDiagnostic(file, path, "invalid entry path"));
                    continue;
                }
                if (byPath.putIfAbsent(
                                path,
                                new FieldBinding(
                                        field, path, entry.comment(), field.getGenericType()))
                        != null) {
                    errors.add(
                            new Diagnostic(
                                    ErrorCode.CONFIG_DUPLICATE_KEY,
                                    file + ":" + path,
                                    "entry declared twice"));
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
            Map<String, Object> flat = new LinkedHashMap<>();
            flatten("", map, flat);
            return flat;
        } catch (IOException | YAMLException failure) {
            throw fail(
                    ErrorCode.CONFIG_VALIDATION_FAILED,
                    "cannot read " + file + ": " + failure.getMessage(),
                    failure);
        }
    }

    private static void flatten(String prefix, Map<?, ?> map, Map<String, Object> flat) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw fail(
                        ErrorCode.CONFIG_VALIDATION_FAILED, "configuration keys must be strings");
            }
            String path = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                flatten(path, nested, flat);
                continue;
            }
            if (flat.containsKey(path)) {
                throw fail(
                        ErrorCode.CONFIG_DUPLICATE_KEY,
                        "configuration path is declared both nested and flat: " + path);
            }
            flat.put(path, ConfigValues.normalizeValue(value));
        }
    }

    private static Object valueAt(Map<String, Object> root, String path) {
        return root.get(path);
    }

    private static String validate(FieldBinding binding, Object value) {
        Range range = binding.field().getAnnotation(Range.class);
        if (range != null) {
            if (!(value instanceof Number number)) {
                return "@Range needs a number";
            }
            boolean decimal =
                    binding.field().getType() == double.class
                            || binding.field().getType() == Double.class
                            || binding.field().getType() == float.class
                            || binding.field().getType() == Float.class;
            double asDouble = number.doubleValue();
            if (!Double.isFinite(asDouble) || asDouble < range.min() || asDouble > range.max()) {
                return "expected "
                        + range.min()
                        + ".."
                        + range.max()
                        + ", got "
                        + (decimal ? asDouble : number.longValue());
            }
        }
        com.ultikits.zero.kernel.config.Pattern pattern =
                binding.field().getAnnotation(com.ultikits.zero.kernel.config.Pattern.class);
        if (pattern != null) {
            if (!(value instanceof String text)) {
                return "@Pattern needs a string";
            }
            try {
                if (!Pattern.compile(pattern.value()).matcher(text).matches()) {
                    return "value does not match " + pattern.value();
                }
            } catch (PatternSyntaxException failure) {
                return "invalid @Pattern expression";
            }
        }
        Size size = binding.field().getAnnotation(Size.class);
        if (size != null) {
            Integer length = length(value);
            if (length == null) {
                return "@Size needs a string or collection";
            }
            if (length < size.min() || length > size.max()) {
                return "expected length " + size.min() + ".." + size.max() + ", got " + length;
            }
        }
        if (binding.field().isAnnotationPresent(NotEmpty.class)) {
            Integer length = length(value);
            if (length == null) {
                return "@NotEmpty needs a string or collection";
            }
            if (length == 0) {
                return "must not be empty";
            }
        }
        return null;
    }

    private static Integer length(Object value) {
        if (value instanceof String text) {
            return text.length();
        }
        if (value instanceof Collection<?> collection) {
            return collection.size();
        }
        return null;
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

    private void attachActions(ConfigModel model, Class<?> type) {
        try {
            Field reloader = ConfigModel.class.getDeclaredField("reloader");
            Field saver = ConfigModel.class.getDeclaredField("saver");
            reloader.setAccessible(true);
            saver.setAccessible(true);
            reloader.set(model, (Runnable) () -> bind(model, type));
            saver.set(model, (Runnable) () -> saveValues(model, type));
        } catch (ReflectiveOperationException failure) {
            throw fail(
                    ErrorCode.CONFIG_VALIDATION_FAILED, "cannot attach the save action", failure);
        }
    }

    private void saveValues(ConfigModel model, Class<?> type) {
        ConfigFile configFile = type.getAnnotation(ConfigFile.class);
        if (configFile == null) {
            throw fail(
                    ErrorCode.CONFIG_VALIDATION_FAILED, "missing @ConfigFile on " + type.getName());
        }
        Path file = resolveFile(configFile.value());
        List<Diagnostic> errors = new ArrayList<>();
        List<FieldBinding> bindings = bindings(type, file, errors);
        Map<String, Object> values = new LinkedHashMap<>();
        Map<String, String> comments = new LinkedHashMap<>();
        for (FieldBinding binding : bindings) {
            Object value = readField(binding.field(), model);
            String violation = validate(binding, value);
            if (violation != null) {
                errors.add(configDiagnostic(file, binding.path(), violation));
                continue;
            }
            values.put(binding.path(), value);
            comments.put(binding.path(), binding.comment());
        }
        if (!errors.isEmpty()) {
            throw new ZeroException(errors);
        }
        YamlConfigWriter.writeValues(file, values, comments, converters);
    }

    private static ZeroException fail(ErrorCode code, String message) {
        return new ZeroException(code, message);
    }

    private static ZeroException fail(ErrorCode code, String message, Throwable cause) {
        return new ZeroException(code, message, cause);
    }

    private static Diagnostic configDiagnostic(Path file, String path, String message) {
        return new Diagnostic(ErrorCode.CONFIG_VALIDATION_FAILED, file + ":" + path, message);
    }

    private record FieldBinding(Field field, String path, String comment, Type type) {}
}
