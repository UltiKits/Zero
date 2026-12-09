package com.ultikits.zero.bukkit.text.internal;

import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.MessageKey;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * MiniMessage renderer and YAML catalog loader. Catalogs are per-locale flat maps; loading is
 * atomic (a malformed file keeps the previous catalog) and missing keys fall back through the
 * locale chain, then to the key itself.
 */
public final class AdventureTextBackend implements TextBackend {

    private static final String PREFIX = "[UltiKits Zero] ";
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private final Logger logger;
    private final Set<String> warnedMissing = new HashSet<>();
    private Map<String, Map<String, String>> catalogs = Map.of();
    private Locale fallback = Locale.US;

    public AdventureTextBackend(Logger logger) {
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    @Override
    public void load(Path catalogDirectory, Locale fallback) {
        this.fallback = Objects.requireNonNull(fallback, "fallback");
        if (catalogDirectory == null || !Files.isDirectory(catalogDirectory)) {
            logger.warning(
                    PREFIX + "ZERO-5004 message catalog directory is missing: " + catalogDirectory);
            catalogs = Map.of();
            return;
        }

        Map<String, Map<String, String>> loaded = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(catalogDirectory)) {
            List<Path> yamlFiles =
                    files.filter(Files::isRegularFile)
                            .filter(
                                    path -> {
                                        String name = path.getFileName().toString();
                                        return name.endsWith(".yml") || name.endsWith(".yaml");
                                    })
                            .sorted()
                            .toList();
            for (Path file : yamlFiles) {
                String localeTag = localeTagOf(file);
                if (localeTag == null) {
                    continue;
                }
                Map<String, String> entries = readCatalog(file);
                if (entries == null) {
                    return;
                }
                loaded.put(localeTag, entries);
            }
        } catch (IOException failure) {
            logger.warning(PREFIX + "ZERO-5004 cannot list the message catalog: " + failure);
            return;
        }

        catalogs = Map.copyOf(loaded);
        warnedMissing.clear();
        if (catalogs.isEmpty()) {
            logger.warning(
                    PREFIX + "ZERO-5004 no message catalogs were loaded from " + catalogDirectory);
        }
    }

    @Override
    public int messageCount() {
        return catalogs.values().stream().mapToInt(Map::size).sum();
    }

    @Override
    public boolean hasMessage(String path) {
        return catalogs.values().stream().anyMatch(catalog -> catalog.containsKey(path));
    }

    @Override
    public Component render(Text text, List<Arg> args, Locale requested) {
        if (text.isKey()) {
            MessageKey key = text.key().orElseThrow();
            String template = lookup(key.path(), requested);
            if (template == null) {
                warnMissing(key, requested);
                return Component.text(key.toString());
            }
            return parse(template, args, key.toString());
        }
        if (text.isParsed()) {
            return parse(text.value(), args, "literal text");
        }
        return Component.text(text.value());
    }

    private String lookup(String path, Locale requested) {
        for (String tag : localeChain(requested)) {
            Map<String, String> catalog = catalogs.get(tag);
            if (catalog == null) {
                continue;
            }
            String value = catalog.get(path);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private List<String> localeChain(Locale requested) {
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        if (requested != null) {
            tags.add(requested.toLanguageTag().toLowerCase(Locale.ROOT));
            addLanguage(tags, requested);
        }
        tags.add(fallback.toLanguageTag().toLowerCase(Locale.ROOT));
        addLanguage(tags, fallback);
        return new ArrayList<>(tags);
    }

    private static void addLanguage(Set<String> tags, Locale locale) {
        String language = locale.getLanguage();
        if (!language.isEmpty()) {
            tags.add(language.toLowerCase(Locale.ROOT));
        }
    }

    private Component parse(String template, List<Arg> args, String description) {
        TagResolver[] resolvers =
                args.stream()
                        .map(
                                arg ->
                                        arg.parsed()
                                                ? Placeholder.parsed(arg.name(), arg.value())
                                                : Placeholder.unparsed(arg.name(), arg.value()))
                        .toArray(TagResolver[]::new);
        try {
            return MINI_MESSAGE.deserialize(template, resolvers);
        } catch (RuntimeException failure) {
            logger.warning(
                    PREFIX
                            + "ZERO-5004 cannot render "
                            + description
                            + ": "
                            + failure.getMessage());
            return Component.text(template);
        }
    }

    private void warnMissing(MessageKey key, Locale requested) {
        String tag = requested == null ? "default" : requested.toLanguageTag();
        if (warnedMissing.add(key + "@" + tag)) {
            logger.warning(PREFIX + "ZERO-5004 missing message key " + key + " for locale " + tag);
        }
    }

    private String localeTagOf(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String candidate = (dot < 0 ? name : name.substring(0, dot)).replace('_', '-');
        Locale locale = Locale.forLanguageTag(candidate);
        if (locale.getLanguage().isEmpty()) {
            logger.warning(PREFIX + "ZERO-5004 invalid locale file name: " + name);
            return null;
        }
        return locale.toLanguageTag().toLowerCase(Locale.ROOT);
    }

    private Map<String, String> readCatalog(Path file) {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Object root = yaml.load(reader);
            if (root == null) {
                return Map.of();
            }
            if (!(root instanceof Map<?, ?> map)) {
                logger.warning(PREFIX + "ZERO-5004 catalog root must be a mapping: " + file);
                return null;
            }
            Map<String, String> entries = new LinkedHashMap<>();
            flatten("", map, entries);
            return Map.copyOf(entries);
        } catch (IOException | RuntimeException failure) {
            logger.warning(
                    PREFIX + "ZERO-5004 cannot load catalog " + file + ": " + failure.getMessage());
            return null;
        }
    }

    private void flatten(String prefix, Map<?, ?> map, Map<String, String> entries) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                logger.warning(PREFIX + "ZERO-5004 non-string catalog key under " + prefix);
                continue;
            }
            String path = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                flatten(path, nested, entries);
            } else if (value instanceof String text) {
                entries.put(path, text);
            } else {
                logger.warning(PREFIX + "ZERO-5004 non-string message at " + path);
            }
        }
    }
}
