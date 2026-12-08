package com.ultikits.zero.kernel.config.spi;

/**
 * Converts one configuration value between its YAML representation and a field type that the
 * built-in table does not cover. Register an implementation on the builder with {@code
 * ZeroBuilder.converter(Class, ConfigConverter)}; the registration applies to scalar fields and to
 * the elements of {@code List<T>}/{@code Set<T>} fields.
 *
 * <p>{@link #read(Object)} receives the value decoded by SnakeYAML: a {@code String}, {@code
 * Boolean}, {@code Number}, {@code List} or {@code Map}. It must throw {@link
 * IllegalArgumentException} with a short reason for invalid input; the binder reports that reason
 * with the file and path location and aborts activation. Returning {@code null} is a conversion
 * error, not an absent value: an absent key is handled by the binder before the converter runs.
 *
 * <p>{@link #write(Object)} receives a non-null field value and must return a {@code String},
 * {@code Boolean}, {@code Number} or {@code List} suitable for a YAML scalar or sequence. It is
 * used by {@code ConfigModel.save()}; a converter that cannot write its type should throw {@link
 * IllegalArgumentException}.
 *
 * <p>Lifecycle: registered on the builder before activation, invoked on every bind, reload and
 * save. Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for save and
 * the first bind; reload follows the documented configuration thread contract.
 *
 * @param <T> the field type
 * @since 0.4.0
 */
public interface ConfigConverter<T> {

    /**
     * Converts a decoded YAML value to the field type.
     *
     * @param raw the decoded YAML value, never {@code null}
     * @return the converted value, never {@code null}
     * @throws IllegalArgumentException when the value is invalid for this type
     */
    T read(Object raw);

    /**
     * Converts a field value to a YAML-serializable value.
     *
     * @param value the field value, never {@code null}
     * @return a {@code String}, {@code Boolean}, {@code Number} or {@code List}
     * @throws IllegalArgumentException when the value cannot be written
     */
    Object write(T value);
}
