package com.ultikits.zero.game.text;

import java.util.Locale;
import java.util.Objects;
import net.kyori.adventure.audience.Audience;
import org.bukkit.entity.Player;

/**
 * Resolves the locale of one message recipient. The default implementation reads {@link
 * Player#locale()} and falls back to the configured locale for non-players, players without a
 * locale and servers that reject the call.
 *
 * <p>A plugin that stores a language preference per player installs its own resolver through the
 * {@code ZeroBuilder.localeResolver(...)} method; the library then calls it once per recipient on
 * the sending thread.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.2.0
 */
@FunctionalInterface
public interface LocaleResolver {

    /**
     * Returns the locale for this recipient. Returning {@code null} is treated as the configured
     * fallback.
     *
     * @param audience the recipient, or {@code null} when no audience is available
     * @return the locale to render in
     */
    Locale resolve(Audience audience);

    /**
     * The default resolver: the player's client locale, then the fallback.
     *
     * @param fallback the locale used when the client locale is unavailable
     * @return the default resolver
     */
    static LocaleResolver playerLocale(Locale fallback) {
        Objects.requireNonNull(fallback, "fallback");
        return audience -> {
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
        };
    }
}
