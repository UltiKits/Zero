package com.ultikits.zero.platform.paper.config.internal;

import com.ultikits.zero.kernel.config.spi.ConfigConverter;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Line-level YAML writer shared by the binder and {@code ConfigModel.save()}. It never
 * re-serializes the file: existing comments, key order and unknown keys survive, while missing keys
 * are appended with their declared comment and known keys are rewritten in place.
 */
final class YamlConfigWriter {

    private static final Pattern KEY_LINE = Pattern.compile("^(\\s*)([A-Za-z0-9_.-]+):(.*)$");

    private YamlConfigWriter() {}

    /** Appends the given missing entries, keeping the existing document untouched. */
    static void writeMissing(
            Path file, List<MissingEntry> missing, Map<Class<?>, ConfigConverter<?>> converters) {
        List<String> lines = readLines(file);
        for (MissingEntry entry : missing) {
            Map<String, LineInfo> paths = index(lines);
            if (paths.containsKey(entry.path())) {
                continue;
            }
            Insertion insertion = locate(lines, entry.path(), paths);
            String[] parts = entry.path().split("\\.");
            String[] relative = Arrays.copyOfRange(parts, insertion.depth(), parts.length);
            lines.addAll(
                    insertion.position(),
                    block(
                            relative,
                            entry.value(),
                            entry.comment(),
                            insertion.indent(),
                            converters));
        }
        writeAtomically(file, lines);
    }

    /**
     * Rewrites every given entry in place. A path that is currently a YAML section with children is
     * rejected instead of being flattened into a scalar; a missing path is appended like {@link
     * #writeMissing}.
     */
    static void writeValues(
            Path file,
            Map<String, Object> values,
            Map<String, String> comments,
            Map<Class<?>, ConfigConverter<?>> converters) {
        List<String> lines = readLines(file);
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String path = entry.getKey();
            Object value = entry.getValue();
            Map<String, LineInfo> paths = index(lines);
            LineInfo info = paths.get(path);
            if (info != null) {
                boolean hasChildren =
                        paths.keySet().stream()
                                .anyMatch(candidate -> candidate.startsWith(path + "."));
                if (hasChildren) {
                    throw new ZeroException(
                            ErrorCode.CONFIG_DUPLICATE_KEY,
                            file + ":" + path + " - entry is a YAML section with child keys");
                }
                String original = lines.get(info.line());
                String comment = inlineComment(original);
                String rendered = ConfigValues.yamlValue(value, converters);
                lines.set(
                        info.line(),
                        " ".repeat(info.indent()) + leafKey(path) + ": " + rendered + comment);
                continue;
            }
            Insertion insertion = locate(lines, path, paths);
            String[] parts = path.split("\\.");
            String[] relative = Arrays.copyOfRange(parts, insertion.depth(), parts.length);
            lines.addAll(
                    insertion.position(),
                    block(relative, value, comments.get(path), insertion.indent(), converters));
        }
        writeAtomically(file, lines);
    }

    private static List<String> readLines(Path file) {
        if (!Files.exists(file)) {
            return new ArrayList<>();
        }
        try {
            return new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new ZeroException(ErrorCode.CONFIG_NOT_WRITABLE, "cannot read " + file, failure);
        }
    }

    private static Insertion locate(List<String> lines, String path, Map<String, LineInfo> paths) {
        String[] parts = path.split("\\.");
        for (int length = parts.length - 1; length >= 1; length--) {
            String ancestor = String.join(".", Arrays.copyOf(parts, length));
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
                return new Insertion(position, info.indent() + 2, length);
            }
        }
        return new Insertion(lines.size(), 0, 0);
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
        int index = inlineCommentStart(line);
        return index < 0 ? line : line.substring(0, index);
    }

    /** Returns the inline comment including its leading space, or an empty string. */
    private static String inlineComment(String line) {
        int index = inlineCommentStart(line);
        return index < 0 ? "" : " " + line.substring(index);
    }

    private static int inlineCommentStart(String line) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int index = 0; index < line.length(); index++) {
            char current = line.charAt(index);
            if (current == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (current == '"' && !inSingle) {
                inDouble = !inDouble;
            } else if (current == '#' && !inSingle && !inDouble) {
                return index;
            }
        }
        return -1;
    }

    private static int indentOf(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') {
            indent++;
        }
        return indent;
    }

    private static String leafKey(String path) {
        int separator = path.lastIndexOf('.');
        return separator < 0 ? path : path.substring(separator + 1);
    }

    private static List<String> block(
            String[] parts,
            Object value,
            String comment,
            int indent,
            Map<Class<?>, ConfigConverter<?>> converters) {
        List<String> block = new ArrayList<>();
        for (int index = 0; index < parts.length - 1; index++) {
            block.add(" ".repeat(indent + index * 2) + parts[index] + ":");
        }
        int leafIndent = indent + Math.max(0, parts.length - 1) * 2;
        if (comment != null && !comment.isBlank()) {
            block.add(" ".repeat(leafIndent) + "# " + comment);
        }
        block.add(
                " ".repeat(leafIndent)
                        + parts[parts.length - 1]
                        + ": "
                        + ConfigValues.yamlValue(value, converters));
        return block;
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
            throw new ZeroException(ErrorCode.CONFIG_NOT_WRITABLE, "cannot write " + file, failure);
        }
    }

    record MissingEntry(String path, Object value, String comment) {}

    private record LineInfo(int line, int indent, String path) {}

    private record Insertion(int position, int indent, int depth) {}
}
