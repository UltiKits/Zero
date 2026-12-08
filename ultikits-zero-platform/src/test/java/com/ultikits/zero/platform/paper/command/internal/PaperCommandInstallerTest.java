package com.ultikits.zero.platform.paper.command.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.game.runtime.Scheduler;
import com.ultikits.zero.game.runtime.Ticks;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Async;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Cooldown;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.command.annotation.UsageLimit;
import com.ultikits.zero.platform.paper.text.internal.PaperTextBackend;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

class PaperCommandInstallerTest {

    private ServerMock server;
    private PluginMock plugin;
    private PaperCommandInstaller installer;
    private DemoCommand command;
    private Messages messages;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("CommandTest");
        messages =
                new Messages(
                        "command-test",
                        new PaperTextBackend(Logger.getLogger("command-test")),
                        Locale.US,
                        Path.of("missing"));
        installer =
                new PaperCommandInstaller(
                        plugin, new DirectScheduler(), messages, Map.of(), Map.of(), Map.of());
        command = new DemoCommand();
        installer.install(List.of(command));
    }

    @AfterEach
    void tearDown() {
        installer.uninstallAll();
        MockBukkit.unmock();
    }

    @Test
    void executesRoutesCooldownsAndCompletion() {
        CommandSender console = server.getConsoleSender();
        org.bukkit.command.Command root = server.getCommandMap().getCommand("demo");
        assertThat(root).isNotNull();
        assertThat(root.execute(console, "demo", new String[] {"greet", "Ada", "2"})).isTrue();
        assertThat(command.greet).hasValue(1);
        assertThat(command.name).isEqualTo("Ada");
        assertThat(command.count).isEqualTo(2);

        assertThat(root.execute(console, "demo", new String[] {"wait"})).isTrue();
        assertThat(root.execute(console, "demo", new String[] {"wait"})).isTrue();
        assertThat(command.waitCount).hasValue(1);

        assertThat(root.execute(console, "demo", new String[] {})).isTrue();
        assertThat(root.execute(console, "demo", new String[] {"help"})).isTrue();
        assertThat(root.tabComplete(console, "demo", new String[] {"gre"})).contains("greet");
        assertThat(root.tabComplete(console, "demo", new String[] {"args", "t"})).contains("true");
    }

    @Test
    void installingTwiceIsRejected() {
        assertThatThrownBy(() -> installer.install(List.of(new DemoCommand())))
                .isInstanceOf(com.ultikits.zero.kernel.runtime.ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(
                                                ((com.ultikits.zero.kernel.runtime.ZeroException)
                                                                exception)
                                                        .code())
                                        .isEqualTo(
                                                com.ultikits.zero.kernel.runtime.ErrorCode
                                                        .LATE_COMMAND_REGISTRATION));
    }

    @Test
    void enforcesPermissionsAndPlayerOnlySenders() {
        PlayerMock player = server.addPlayer("Grace");
        org.bukkit.command.Command root = server.getCommandMap().getCommand("demo");
        root.execute(player, "demo", new String[] {"secret"});
        assertThat(command.secret).hasValue(0);
        player.addAttachment(plugin, "demo.secret", true);
        root.execute(player, "demo", new String[] {"secret"});
        assertThat(command.secret).hasValue(1);

        server.getConsoleSender().isOp();
        root.execute(server.getConsoleSender(), "demo", new String[] {"player-only"});
        assertThat(command.playerOnly).hasValue(0);
        root.execute(player, "demo", new String[] {"player-only"});
        assertThat(command.playerOnly).hasValue(1);
    }

    @Test
    void infersPlayerAndConsoleSenders() {
        PlayerMock player = server.addPlayer("Ada");
        org.bukkit.command.Command root = server.getCommandMap().getCommand("demo");

        root.execute(server.getConsoleSender(), "demo", new String[] {"implicit-player"});
        assertThat(command.implicitPlayer).hasValue(0);
        root.execute(player, "demo", new String[] {"implicit-player"});
        assertThat(command.implicitPlayer).hasValue(1);

        root.execute(player, "demo", new String[] {"console-only"});
        assertThat(command.consoleOnly).hasValue(0);
        root.execute(server.getConsoleSender(), "demo", new String[] {"console-only"});
        assertThat(command.consoleOnly).hasValue(1);
    }

    @Test
    void helpAndCompletionHideRoutesTheSenderCannotUse() {
        PlayerMock player = server.addPlayer("Grace");
        org.bukkit.command.Command root = server.getCommandMap().getCommand("demo");

        assertThat(root.tabComplete(player, "demo", new String[] {"sec"})).doesNotContain("secret");
        assertThat(root.tabComplete(player, "demo", new String[] {"adm"})).doesNotContain("admin");
        player.setOp(true);
        assertThat(player.isOp()).isTrue();
        assertThat(root.tabComplete(player, "demo", new String[] {"adm"})).contains("admin");
    }

    @Test
    void synchronousFailuresLogAndReachTheSender() {
        PlayerMock player = server.addPlayer("Linus");
        org.bukkit.command.Command root = server.getCommandMap().getCommand("demo");

        root.execute(player, "demo", new String[] {"fail"});

        assertThat(command.fail).hasValue(1);
        assertThat(
                        PlainTextComponentSerializer.plainText()
                                .serialize(player.nextComponentMessage()))
                .contains("ZERO-1106");
    }

    @Test
    void explicitHelpRouteIsNotSwallowedByGeneratedHelp() {
        installer.uninstallAll();
        installer =
                new PaperCommandInstaller(
                        plugin, new DirectScheduler(), messages, Map.of(), Map.of(), Map.of());
        HelpCommand help = new HelpCommand();
        installer.install(List.of(help));
        org.bukkit.command.Command root = server.getCommandMap().getCommand("helper");

        assertThat(root.execute(server.getConsoleSender(), "helper", new String[] {"help"}))
                .isTrue();
        assertThat(help.helpRoute).hasValue(1);
    }

    @Test
    void asyncRoutesRunAndReportFailures() {
        org.bukkit.command.Command root = server.getCommandMap().getCommand("demo");
        root.execute(server.getConsoleSender(), "demo", new String[] {"async"});
        assertThat(command.async.get()).isEqualTo(1);

        root.execute(server.getConsoleSender(), "demo", new String[] {"fail"});
        assertThat(command.fail.get()).isEqualTo(1);
    }

    @Test
    void usageLimitRefusesConcurrentInvocations() {
        PolicyCommand policy = new PolicyCommand();
        PaperCommandInstaller policyInstaller =
                new PaperCommandInstaller(
                        plugin,
                        new DirectScheduler(),
                        messages,
                        Map.of(),
                        Map.of(),
                        Map.of("dynamic", () -> 0));
        try {
            policyInstaller.install(List.of(policy));
            org.bukkit.command.Command root = server.getCommandMap().getCommand("policy");
            CommandSender console = server.getConsoleSender();
            PlayerMock ada = server.addPlayer("Ada");
            PlayerMock grace = server.addPlayer("Grace");

            policy.reenter = () -> root.execute(console, "policy", new String[] {"shared"});
            assertThat(root.execute(console, "policy", new String[] {"shared"})).isTrue();
            assertThat(policy.shared.get()).isEqualTo(1);

            policy.reenter = () -> root.execute(grace, "policy", new String[] {"shared"});
            assertThat(root.execute(ada, "policy", new String[] {"shared"})).isTrue();
            assertThat(policy.shared.get()).isEqualTo(2);

            policy.reenter = () -> root.execute(grace, "policy", new String[] {"personal"});
            assertThat(root.execute(ada, "policy", new String[] {"personal"})).isTrue();
            assertThat(policy.personal.get()).isEqualTo(2);

            policy.reenter = null;
            assertThat(root.execute(ada, "policy", new String[] {"personal"})).isTrue();
            assertThat(policy.personal.get()).isEqualTo(3);
        } finally {
            policyInstaller.uninstallAll();
        }
    }

    @Test
    void cooldownProviderIsReadOnEveryInvocation() {
        java.util.concurrent.atomic.AtomicInteger seconds =
                new java.util.concurrent.atomic.AtomicInteger();
        PolicyCommand policy = new PolicyCommand();
        PaperCommandInstaller policyInstaller =
                new PaperCommandInstaller(
                        plugin,
                        new DirectScheduler(),
                        messages,
                        Map.of(),
                        Map.of(),
                        Map.of("dynamic", seconds::get));
        try {
            policyInstaller.install(List.of(policy));
            org.bukkit.command.Command root = server.getCommandMap().getCommand("policy");
            CommandSender console = server.getConsoleSender();

            assertThat(root.execute(console, "policy", new String[] {"dynamic"})).isTrue();
            assertThat(root.execute(console, "policy", new String[] {"dynamic"})).isTrue();
            assertThat(policy.dynamic.get()).isEqualTo(2);

            seconds.set(60);
            assertThat(root.execute(console, "policy", new String[] {"dynamic"})).isTrue();
            assertThat(root.execute(console, "policy", new String[] {"dynamic"})).isTrue();
            assertThat(policy.dynamic.get()).isEqualTo(3);
        } finally {
            policyInstaller.uninstallAll();
        }
    }

    @Test
    void aFailingCooldownProviderRejectsTheInvocation() {
        PolicyCommand policy = new PolicyCommand();
        PaperCommandInstaller policyInstaller =
                new PaperCommandInstaller(
                        plugin,
                        new DirectScheduler(),
                        messages,
                        Map.of(),
                        Map.of(),
                        Map.of(
                                "dynamic",
                                () -> {
                                    throw new IllegalStateException("no config");
                                }));
        try {
            policyInstaller.install(List.of(policy));
            org.bukkit.command.Command root = server.getCommandMap().getCommand("policy");
            assertThat(root.execute(server.getConsoleSender(), "policy", new String[] {"dynamic"}))
                    .isTrue();
            assertThat(policy.dynamic.get()).isZero();
        } finally {
            policyInstaller.uninstallAll();
        }
    }

    private static final class DirectScheduler implements Scheduler {

        @Override
        public com.ultikits.zero.kernel.runtime.spi.TaskHandle runLater(
                Ticks delay, Runnable action) {
            action.run();
            return new Handle();
        }

        @Override
        public com.ultikits.zero.kernel.runtime.spi.TaskHandle runRepeating(
                Ticks delay,
                Ticks period,
                java.util.function.Consumer<com.ultikits.zero.kernel.runtime.spi.TaskHandle>
                        action) {
            return new Handle();
        }

        @Override
        public com.ultikits.zero.kernel.runtime.spi.TaskHandle runAsync(Runnable action) {
            action.run();
            return new Handle();
        }

        @Override
        public com.ultikits.zero.kernel.runtime.spi.TaskHandle runAsyncRepeating(
                Ticks delay,
                Ticks period,
                java.util.function.Consumer<com.ultikits.zero.kernel.runtime.spi.TaskHandle>
                        action) {
            return new Handle();
        }

        @Override
        public com.ultikits.zero.kernel.runtime.spi.TaskHandle sync(Runnable action) {
            action.run();
            return new Handle();
        }

        private static final class Handle
                implements com.ultikits.zero.kernel.runtime.spi.TaskHandle {
            @Override
            public void cancel() {}

            @Override
            public boolean isCancelled() {
                return false;
            }
        }
    }

    @Command(
            name = "demo",
            aliases = {"d"},
            description = "Demo")
    public static final class DemoCommand {

        private final AtomicInteger greet = new AtomicInteger();
        private final AtomicInteger waitCount = new AtomicInteger();
        private final AtomicInteger secret = new AtomicInteger();
        private final AtomicInteger playerOnly = new AtomicInteger();
        private final AtomicInteger async = new AtomicInteger();
        private final AtomicInteger fail = new AtomicInteger();
        private final AtomicInteger implicitPlayer = new AtomicInteger();
        private final AtomicInteger consoleOnly = new AtomicInteger();
        private final AtomicInteger admin = new AtomicInteger();
        private volatile String name;
        private volatile int count;

        @Subcommand("greet <name> [count]")
        public void greet(
                @Sender CommandSender sender,
                @Arg("name") String name,
                @Arg(value = "count", defaultValue = "1") int count) {
            this.name = name;
            this.count = count;
            greet.incrementAndGet();
        }

        @Subcommand("wait")
        @Cooldown(10)
        public void waitRoute(@Sender CommandSender sender) {
            waitCount.incrementAndGet();
        }

        @Subcommand(value = "secret", permission = "demo.secret")
        public void secret(@Sender CommandSender sender) {
            secret.incrementAndGet();
        }

        @Subcommand("player-only")
        public void playerOnly(@Sender org.bukkit.entity.Player sender) {
            playerOnly.incrementAndGet();
        }

        @Subcommand("args <flag> [rest...]")
        public void args(
                @Sender CommandSender sender,
                @Arg(value = "flag", suggest = "booleans") boolean flag,
                @Arg("rest") String[] rest) {
            this.count = rest.length;
        }

        @Subcommand("async")
        @Async
        public void async(@Sender CommandSender sender) {
            async.incrementAndGet();
        }

        @Subcommand("fail")
        public void fail(@Sender CommandSender sender) {
            fail.incrementAndGet();
            throw new IllegalStateException("boom");
        }

        @Subcommand("implicit-player")
        public void implicitPlayer(Player player) {
            implicitPlayer.incrementAndGet();
        }

        @Subcommand("console-only")
        public void consoleOnly(ConsoleCommandSender sender) {
            consoleOnly.incrementAndGet();
        }

        @Subcommand("count <amount>")
        @Cooldown(10)
        public void count(@Sender CommandSender sender, @Arg("amount") int amount) {
            count = amount;
        }

        @Subcommand(value = "admin", requireOp = true)
        public void admin(@Sender CommandSender sender) {
            admin.incrementAndGet();
        }
    }

    @Command(name = "policy")
    public static final class PolicyCommand {

        private final AtomicInteger shared = new AtomicInteger();
        private final AtomicInteger personal = new AtomicInteger();
        private final AtomicInteger dynamic = new AtomicInteger();
        private volatile Runnable reenter;

        @Subcommand("shared")
        @UsageLimit(UsageLimit.Scope.ALL)
        public void shared(@Sender CommandSender sender) {
            shared.incrementAndGet();
            runReenter();
        }

        @Subcommand("personal")
        @UsageLimit(UsageLimit.Scope.SENDER)
        public void personal(@Sender CommandSender sender) {
            personal.incrementAndGet();
            runReenter();
        }

        @Subcommand("dynamic")
        @Cooldown(key = "dynamic")
        public void dynamic(@Sender CommandSender sender) {
            dynamic.incrementAndGet();
        }

        private void runReenter() {
            Runnable action = reenter;
            if (action != null) {
                action.run();
            }
        }
    }

    @Command(name = "helper")
    public static final class HelpCommand {

        private final AtomicInteger helpRoute = new AtomicInteger();

        @Subcommand("help")
        public void help(@Sender CommandSender sender) {
            helpRoute.incrementAndGet();
        }
    }
}
