/**
 * Composition root: merges the declarations, orders ACTIVATE and reverses it at CLOSE. Services
 * outside the declared object graph are created on first use by {@code ZeroServices}.
 *
 * <p>Implementation package. It is not part of the public contract and must not be imported by
 * another slice; only the composition root may instantiate it.
 */
package com.ultikits.zero.bootstrap.internal;
