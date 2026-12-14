package com.ultikits.zero.testfixtures.progressive;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.text.Text;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.command.CommandSender;

/** A command declared explicitly and constructed by the container. */
@Command(name = "greet", description = "Greet someone")
public final class GreetCommand {

    public static final AtomicInteger RUNS = new AtomicInteger();
    public static volatile boolean CONSTRUCTED;

    private final Messages messages;

    public GreetCommand(Messages messages, Zero zero) {
        this.messages = messages;
        CONSTRUCTED = messages != null && zero != null;
    }

    @Subcommand("<name>")
    public void greet(@Sender CommandSender sender, @Arg("name") String name) {
        RUNS.incrementAndGet();
        messages.send(sender, Text.plain("Hello " + name));
    }
}
