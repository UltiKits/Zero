package com.ultikits.zero.api.runtime.signal.internal;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;

/** Creates the {@link ZeroException} instances raised by the signal graph. */
final class SignalErrors {

    private SignalErrors() {}

    static ZeroException offThread(String operation) {
        return new ZeroException(
                ErrorCode.SIGNAL_OFF_THREAD, operation + " requires the server global thread");
    }

    static ZeroException disposed(String what) {
        return new ZeroException(ErrorCode.SIGNAL_DISPOSED, what + " has been disposed");
    }

    static ZeroException closed() {
        return new ZeroException(ErrorCode.SIGNAL_DISPOSED, "the signal scope is closed");
    }

    static ZeroException invalidDependency(String message) {
        return new ZeroException(ErrorCode.SIGNAL_INVALID_DEPENDENCY, message);
    }

    static ZeroException illegalOperation(String message) {
        return new ZeroException(ErrorCode.SIGNAL_ILLEGAL_OPERATION, message);
    }

    static ZeroException effectFailed(String location, Throwable cause) {
        return new ZeroException(
                ErrorCode.SIGNAL_EFFECT_FAILED,
                "effect or cleanup at " + location + " failed",
                cause);
    }

    static ZeroException didNotSettle(int rounds) {
        return new ZeroException(
                ErrorCode.SIGNAL_UPDATE_DID_NOT_SETTLE,
                "effect dispatch did not settle after " + rounds + " rounds");
    }

    static ZeroException disposeFailed(String location, Throwable cause) {
        return new ZeroException(
                ErrorCode.SIGNAL_DISPOSE_FAILED, "cleanup failed for " + location, cause);
    }
}
