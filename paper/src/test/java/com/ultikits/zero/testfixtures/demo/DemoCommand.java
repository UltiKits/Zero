package com.ultikits.zero.testfixtures.demo;

import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Async;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Cooldown;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

@Command(
        name = "demo",
        aliases = {"d"},
        description = "Demo command")
public final class DemoCommand {

    public static final AtomicInteger GREET = new AtomicInteger();
    public static final AtomicInteger SECRET = new AtomicInteger();
    public static final AtomicInteger WAIT = new AtomicInteger();
    public static final AtomicInteger POINT = new AtomicInteger();
    public static final AtomicInteger PLAYER_ONLY = new AtomicInteger();
    public static final AtomicInteger ASYNC = new AtomicInteger();
    public static final AtomicInteger FAIL = new AtomicInteger();
    public static final AtomicInteger COUNT = new AtomicInteger();
    public static final AtomicInteger ADMIN = new AtomicInteger();
    public static volatile String lastPlayer;
    public static volatile int lastAmount;
    public static volatile int lastPointX;
    public static volatile int lastPointY;
    public static volatile boolean lastFlag;
    public static volatile int lastRest;

    @Subcommand("greet <player> [amount]")
    public void greet(
            @Sender CommandSender sender,
            @Arg(value = "player") String player,
            @Arg(value = "amount", defaultValue = "1") int amount) {
        lastPlayer = player;
        lastAmount = amount;
        GREET.incrementAndGet();
    }

    @Subcommand(value = "secret", permission = "demo.secret")
    public void secret(@Sender CommandSender sender) {
        SECRET.incrementAndGet();
    }

    @Subcommand("wait")
    @Cooldown(10)
    public void wait(@Sender CommandSender sender) {
        WAIT.incrementAndGet();
    }

    @Subcommand("point <point>")
    public void point(@Sender CommandSender sender, @Arg(value = "point") Point point) {
        lastPointX = point.x();
        lastPointY = point.y();
        POINT.incrementAndGet();
    }

    @Subcommand("player-only")
    public void playerOnly(@Sender Player player) {
        PLAYER_ONLY.incrementAndGet();
    }

    @Subcommand("args <flag> [rest...]")
    public void args(
            @Sender CommandSender sender,
            @Arg(value = "flag", suggest = "booleans") boolean flag,
            @Arg(value = "rest") String[] rest) {
        lastFlag = flag;
        lastRest = rest.length;
    }

    @Subcommand("fail")
    public void fail(@Sender CommandSender sender) {
        FAIL.incrementAndGet();
        throw new IllegalStateException("boom");
    }

    @Subcommand("async")
    @Async
    public void async(@Sender CommandSender sender) {
        ASYNC.incrementAndGet();
    }

    @Subcommand("count <amount>")
    @Cooldown(10)
    public void count(@Sender CommandSender sender, @Arg("amount") int amount) {
        COUNT.incrementAndGet();
    }

    @Subcommand(value = "admin", requireOp = true)
    public void admin(@Sender CommandSender sender) {
        ADMIN.incrementAndGet();
    }
}
