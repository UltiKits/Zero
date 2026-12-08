package com.ultikits.zero.platform.paper.command.internal;

import com.ultikits.zero.kernel.runtime.ErrorCode;

/** A command-runtime failure with a stable code, reported to the sender and the log. */
final class CommandFailure extends RuntimeException {

    private final ErrorCode code;

    CommandFailure(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    CommandFailure(ErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    ErrorCode code() {
        return code;
    }
}
