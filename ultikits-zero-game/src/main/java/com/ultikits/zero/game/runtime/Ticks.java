package com.ultikits.zero.game.runtime;

import java.time.Duration;
import java.util.Objects;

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

    /**
     * Creates a value from a duration, rounded to the nearest tick.
     *
     * @param duration the duration
     * @return the rounded tick count
     * @since 0.2.0
     */
    public static Ticks of(Duration duration) {
        Objects.requireNonNull(duration, "duration");
        if (duration.isNegative()) {
            throw new IllegalArgumentException("Duration must not be negative: " + duration);
        }
        return new Ticks(Math.round(duration.toMillis() / 50.0));
    }

    /**
     * This value as a duration; one tick is 50 milliseconds.
     *
     * @return the equivalent duration
     * @since 0.2.0
     */
    public Duration toDuration() {
        return Duration.ofMillis(value * 50L);
    }

    /** Zero ticks. */
    public static Ticks zero() {
        return new Ticks(0);
    }
}
