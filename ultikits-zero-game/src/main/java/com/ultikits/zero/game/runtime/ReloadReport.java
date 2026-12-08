package com.ultikits.zero.game.runtime;

import com.ultikits.zero.kernel.runtime.Diagnostic;
import java.util.List;

/**
 * The outcome of {@code Zero.reload()}: how many configuration models and catalog entries were
 * reloaded, and every configuration failure in one list. A reload is best effort across models —
 * one failed model keeps its previous snapshot and does not stop the others.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} (the report is
 * created on the server thread by {@code Zero.reload()}).
 *
 * @param configs the number of configuration models reloaded successfully
 * @param messageEntries the number of catalog entries loaded
 * @param failures the configuration failures, in model order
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

    /** Whether every configuration model reloaded. */
    public boolean successful() {
        return failures.isEmpty();
    }
}
