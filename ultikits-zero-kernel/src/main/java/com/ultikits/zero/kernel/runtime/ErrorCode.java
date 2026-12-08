package com.ultikits.zero.kernel.runtime;

/**
 * A stable diagnostic code. Codes are part of the operator-facing contract: every code has a
 * catalog entry, a trigger and at least one test once the feature that emits it is active.
 *
 * <p>The constants below cover the declared code segments. A code is only used by a slice when that
 * slice actually emits it; the catalog in {@code docs/error-codes/README.md} is the documentation
 * source of truth.
 *
 * @since 0.1.0
 */
public final class ErrorCode {

    public static final ErrorCode DECLARATION_FAILED =
            new ErrorCode("ZERO-1100", "Declaration validation failed");

    public static final ErrorCode DUPLICATE_ROUTE =
            new ErrorCode("ZERO-1101", "Duplicate command route");
    public static final ErrorCode NON_PUBLIC_SUBCOMMAND =
            new ErrorCode("ZERO-1102", "Non-public subcommand");
    public static final ErrorCode INVALID_ARGUMENT =
            new ErrorCode("ZERO-1103", "Argument cannot be parsed");
    public static final ErrorCode SENDER_MISMATCH =
            new ErrorCode("ZERO-1104", "Sender or target mismatch");
    public static final ErrorCode PERMISSION_DENIED =
            new ErrorCode("ZERO-1105", "Permission denied");
    public static final ErrorCode COMMAND_EXECUTION_FAILED =
            new ErrorCode("ZERO-1106", "Command execution failed");
    public static final ErrorCode LATE_COMMAND_REGISTRATION =
            new ErrorCode("ZERO-1201", "Command registered after activation");

    public static final ErrorCode CONFIG_DUPLICATE_KEY =
            new ErrorCode("ZERO-2101", "Duplicate configuration key");
    public static final ErrorCode CONFIG_VALIDATION_FAILED =
            new ErrorCode("ZERO-2102", "Configuration validation failed");
    public static final ErrorCode CONFIG_NOT_WRITABLE =
            new ErrorCode("ZERO-2103", "Configuration file not writable");

    public static final ErrorCode DATA_INVALID_TABLE =
            new ErrorCode("ZERO-3101", "Illegal table name");
    public static final ErrorCode DATA_CORRUPT = new ErrorCode("ZERO-3102", "Data file is corrupt");
    public static final ErrorCode DATA_INVALID_ENTITY =
            new ErrorCode("ZERO-3105", "Entity declaration is invalid");
    public static final ErrorCode DATA_WRITE_FAILED =
            new ErrorCode("ZERO-3103", "Atomic write failed");
    public static final ErrorCode DATA_TRANSACTION_TIMEOUT =
            new ErrorCode("ZERO-3104", "Data write timed out");
    public static final ErrorCode DATA_LOCKED =
            new ErrorCode("ZERO-3106", "Data store is already in use");

    public static final ErrorCode CONTAINER_CIRCULAR_DEPENDENCY =
            new ErrorCode("ZERO-4101", "Circular dependency");
    public static final ErrorCode CONTAINER_AMBIGUOUS_IMPLEMENTATION =
            new ErrorCode("ZERO-4102", "Ambiguous implementation");
    public static final ErrorCode CONTAINER_INVALID_COMPONENT =
            new ErrorCode("ZERO-4103", "Inaccessible or invalid component constructor");
    public static final ErrorCode CONTAINER_INVALID_PLAYER_CACHE =
            new ErrorCode("ZERO-4104", "Invalid player cache field");

    public static final ErrorCode LIFECYCLE_OFF_THREAD =
            new ErrorCode("ZERO-5001", "Lifecycle operation called off the main thread");
    public static final ErrorCode LIFECYCLE_CLOSED =
            new ErrorCode("ZERO-5002", "Service used after close");
    public static final ErrorCode UNSUPPORTED_SERVER =
            new ErrorCode("ZERO-5003", "Unsupported Paper version");
    public static final ErrorCode MISSING_CATALOG =
            new ErrorCode("ZERO-5004", "Message catalog missing");

    private final String code;
    private final String summary;

    private ErrorCode(String code, String summary) {
        this.code = code;
        this.summary = summary;
    }

    /** The stable {@code ZERO-NNNN} code. */
    public String code() {
        return code;
    }

    /** A one-line human-readable summary. */
    public String summary() {
        return summary;
    }

    /** The code in log-tag form, for example {@code [ZERO-4101]}. */
    public String tag() {
        return "[" + code + "]";
    }

    @Override
    public String toString() {
        return code;
    }
}
