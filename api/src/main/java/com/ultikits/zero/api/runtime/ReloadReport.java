package com.ultikits.zero.api.runtime;

import com.ultikits.zero.kernel.runtime.Diagnostic;
import java.util.List;

/**
 * The outcome of {@code Zero.reload()}. Each bound model reloads independently. Validation failures
 * preserve previous values. A failed reload hook leaves the new values installed and counts as a
 * failure. After the models reload, tasks with a delay or period key resolve their timings again. A
 * provider failure preserves the previous schedule.
 *
 * <p>The built-in catalog backend logs warnings separately. The entry count can reflect the
 * previous catalogs when a file fails to parse.
 *
 * <p>Thread affinity: created on the global thread. The immutable report may be read on any thread.
 *
 * @param configs the number of models that reloaded successfully, including their hooks
 * @param messageEntries the number of entries across the currently loaded catalogs
 * @param failures model diagnostics followed by schedule diagnostics
 * @since 0.4.0
 */
public record ReloadReport(int configs, int messageEntries, List<Diagnostic> failures) {

    public ReloadReport {
        if (configs < 0) {
            throw new IllegalArgumentException("configs must not be negative");
        }
        if (messageEntries < 0) {
            throw new IllegalArgumentException("message entries must not be negative");
        }
        failures = List.copyOf(failures);
    }

    /**
     * Whether the model and schedule diagnostics are both empty. Catalog warnings are logged
     * separately.
     */
    public boolean successful() {
        return failures.isEmpty();
    }
}
