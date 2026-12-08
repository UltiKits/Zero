package com.ultikits.zero.game.text;

import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.MessageKey;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/**
 * The plugin's message facade, bound to one namespace and one catalog directory. Messages are
 * rendered per audience locale and fall back through the plugin fallback locale; a missing key
 * renders as the key and logs one warning, never an exception.
 *
 * <p>Lifecycle: created by the composition root, reloaded explicitly; the backend is loaded during
 * activation.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} for rendering;
 * {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for sending to an audience; {@link
 * com.ultikits.zero.kernel.runtime.spi.Affinity#ASYNC} for {@link #reload()}.
 *
 * @since 0.1.0
 */
public final class Messages {

    private static final String NAMESPACE_PATTERN = "[a-z0-9_-]+";

    private final String namespace;
    private final TextBackend backend;
    private final Locale fallback;
    private final Path catalogDirectory;

    public Messages(String namespace, TextBackend backend, Locale fallback, Path catalogDirectory) {
        Objects.requireNonNull(namespace, "namespace");
        if (!namespace.matches(NAMESPACE_PATTERN)) {
            throw new IllegalArgumentException("Invalid message namespace: " + namespace);
        }
        this.namespace = namespace;
        this.backend = Objects.requireNonNull(backend, "backend");
        this.fallback = Objects.requireNonNull(fallback, "fallback");
        this.catalogDirectory = Objects.requireNonNull(catalogDirectory, "catalogDirectory");
    }

    /** Creates a key in this plugin's namespace. */
    public MessageKey key(String path) {
        return new MessageKey(namespace, path);
    }

    /** Reloads the catalog and returns the number of loaded entries. */
    public int reload() {
        backend.load(catalogDirectory, fallback);
        return backend.messageCount();
    }

    /** Renders a text value with the fallback locale. */
    public Component render(Text text, Arg... args) {
        return backend.render(text, List.of(args), fallback);
    }

    /** Renders a catalog key with the fallback locale. */
    public Component render(MessageKey key, Arg... args) {
        return render(Text.key(key), args);
    }

    /** Renders a text value for the audience's locale. */
    public Component render(Audience audience, Text text, Arg... args) {
        return backend.render(text, List.of(args), localeOf(audience));
    }

    /** Renders a catalog key for the audience's locale. */
    public Component render(Audience audience, MessageKey key, Arg... args) {
        return render(audience, Text.key(key), args);
    }

    /** Sends a text value to an audience. */
    public void send(Audience audience, Text text, Arg... args) {
        audience.sendMessage(render(audience, text, args));
    }

    /** Sends a catalog key to an audience. */
    public void send(Audience audience, MessageKey key, Arg... args) {
        send(audience, Text.key(key), args);
    }

    /** The namespace bound to this facade. */
    public String namespace() {
        return namespace;
    }

    /** The fallback locale used when the audience has no locale. */
    public Locale fallback() {
        return fallback;
    }

    private Locale localeOf(Audience audience) {
        if (audience instanceof Player player) {
            try {
                Locale locale = player.locale();
                if (locale != null) {
                    return locale;
                }
            } catch (RuntimeException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
