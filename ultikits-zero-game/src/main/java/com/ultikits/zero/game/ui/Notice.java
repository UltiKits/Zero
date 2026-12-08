package com.ultikits.zero.game.ui;

import com.ultikits.zero.kernel.text.Text;
import java.util.Objects;

/**
 * A one-line notice shown as a Paper dialog. Notices never open an inventory and are safe to send
 * from a command callback; chat text is sent through {@link com.ultikits.zero.game.text.Messages}.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @param text the message
 * @since 0.1.0
 */
public record Notice(Text text) {

    public Notice {
        Objects.requireNonNull(text, "text");
    }

    /** A plain-text notice. */
    public static Notice plain(String text) {
        return new Notice(Text.plain(text));
    }
}
