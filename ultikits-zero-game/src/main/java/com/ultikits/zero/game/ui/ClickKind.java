package com.ultikits.zero.game.ui;

/**
 * The mouse action that triggered a menu button. The kind is a small, platform-neutral subset of
 * the server click types: a click that has no dedicated constant is reported as {@link #OTHER}, and
 * a plugin that does not care about the kind uses {@code Button.of(icon, player -> ...)}.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.2.0
 */
public enum ClickKind {

    /** Left click. */
    LEFT,

    /** Right click. */
    RIGHT,

    /** Shift + left click. */
    SHIFT_LEFT,

    /** Shift + right click. */
    SHIFT_RIGHT,

    /** Middle click. */
    MIDDLE,

    /** Double click. */
    DOUBLE_CLICK,

    /** Any other click (number key, drop, swap, creative, window border, unknown). */
    OTHER
}
