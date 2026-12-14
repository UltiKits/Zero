package com.ultikits.zero.api.runtime.signal.internal;

/** A public signal facade that points at one node of the graph. */
interface TrackedSignal {

    /** The node that a tracked read has to depend on. */
    GraphNode node();
}
