package com.ultikits.zero.kernel.runtime.internal;

/**
 * The fixed activation sequence; every effect is registered with its inverse before the next step.
 */
public enum LifecyclePhase {
    DISCOVER,
    VALIDATE,
    ACTIVATE,
    RUN,
    CLOSE
}
