package com.ultikits.zero.game.runtime;

/**
 * A duration measured in Minecraft ticks (20 per second).
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public record Ticks(long value) {

    public Ticks {
        if (value < 0) {
            throw new IllegalArgumentException("Ticks must not be negative: " + value);
        }
    }

    /** Creates a value from a tick count. */
    public static Ticks of(long ticks) {
        return new Ticks(ticks);
    }

    /** Creates a value from seconds, rounded to the nearest tick. */
    public static Ticks ofSeconds(double seconds) {
        if (seconds < 0) {
            throw new IllegalArgumentException("Seconds must not be negative: " + seconds);
        }
        return new Ticks(Math.round(seconds * 20.0));
    }

    /** Zero ticks. */
    public static Ticks zero() {
        return new Ticks(0);
    }
}
