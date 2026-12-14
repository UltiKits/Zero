package com.ultikits.zero.api.runtime.signal.internal;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Base class of every node in the dependency graph. A node knows its scope, the nodes it depends on
 * and the nodes that depend on it.
 */
abstract class GraphNode {

    final SignalScopeImpl scope;
    private final long id;
    private final Set<GraphNode> dependencies = new LinkedHashSet<>();
    private final Set<GraphNode> dependents = new LinkedHashSet<>();
    private volatile boolean disposed;

    GraphNode(SignalScopeImpl scope, long id) {
        this.scope = scope;
        this.id = id;
    }

    final long id() {
        return id;
    }

    public final boolean isDisposed() {
        return disposed;
    }

    final void markDisposed() {
        disposed = true;
    }

    /** Marks the node as stale. Only computed values carry state; the default is a no-op. */
    void invalidate() {}

    final List<GraphNode> dependents() {
        return List.copyOf(dependents);
    }

    final void addDependent(GraphNode dependent) {
        if (!disposed) {
            dependents.add(dependent);
        }
    }

    final void removeDependent(GraphNode dependent) {
        dependents.remove(dependent);
    }

    /**
     * Replaces the dependency set after one evaluation. Edges that no longer exist are removed from
     * both ends so a long-lived graph does not accumulate stale references.
     */
    final void replaceDependencies(Set<GraphNode> next) {
        for (GraphNode previous : List.copyOf(dependencies)) {
            if (!next.contains(previous)) {
                previous.removeDependent(this);
            }
        }
        for (GraphNode added : next) {
            if (!dependencies.contains(added)) {
                added.addDependent(this);
            }
        }
        dependencies.clear();
        dependencies.addAll(next);
    }

    /** Removes every edge. Dependents are not notified: disposal closes the scope or the node. */
    final void detach() {
        for (GraphNode dependency : new ArrayList<>(dependencies)) {
            dependency.removeDependent(this);
        }
        dependencies.clear();
        dependents.clear();
    }

    /** A short description used in cleanup failures and error messages. */
    abstract String describe();

    /** Releases the node. Failures are reported to the sink and do not stop the remaining work. */
    abstract void disposeNode(Consumer<Throwable> failureSink);
}
