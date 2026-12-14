package com.ultikits.zero.testfixtures.progressive.scan;

import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.command.CommandSender;

/** Found by the package scan and also declared explicitly in the dedupe test. */
@Command(name = "scanned", description = "Dedupe fixture")
public final class ScannedCommand {

    public static final AtomicInteger RUNS = new AtomicInteger();

    @Subcommand("")
    public void run(@Sender CommandSender sender) {
        RUNS.incrementAndGet();
    }
}
