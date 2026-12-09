package com.ultikits.zero.kernel.runtime.spi;

/**
 * The execution context a public method requires.
 *
 * @since 0.1.0
 */
public enum Affinity {

    /** The server main thread; required for anything that touches live server state. */
    GLOBAL,

    /** An asynchronous I/O thread; never touches live server state. */
    ASYNC,

    /** The calling thread; pure values and immutable construction only. */
    CALLER
}
