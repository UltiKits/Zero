package com.ultikits.zero.platform.paper.command.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.game.command.CommandContext;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Cooldown;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.command.annotation.UsageLimit;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class CommandCompilerTest {

    private final CommandCompiler compiler =
            new CommandCompiler(java.util.Map.of(), java.util.Map.of(), java.util.Set.of());
    private final Set<String> roots = new LinkedHashSet<>();

    @Test
    void validCommandCompilesEveryRoute() {
        Diagnostics diagnostics = new Diagnostics();
        CompiledCommand command =
                compiler.compile(new ValidCommand(), ValidCommand.class, diagnostics, roots);

        assertThat(diagnostics.all()).isEmpty();
        assertThat(command.name()).isEqualTo("valid");
        assertThat(command.aliases()).containsExactly("v");
        assertThat(command.routes()).hasSize(2);
        CompiledRoute buy =
                command.routes().stream()
                        .filter(route -> route.path().equals("buy"))
                        .findFirst()
                        .orElseThrow();
        assertThat(buy.specs()).hasSize(2);
        assertThat(command.routes()).anyMatch(route -> route.path().isEmpty());
    }

    @Test
    void unannotatedSenderTypesAreInferred() {
        Diagnostics diagnostics = new Diagnostics();
        CompiledCommand command =
                compiler.compile(
                        new InferredSenderCommand(),
                        InferredSenderCommand.class,
                        diagnostics,
                        roots);

        assertThat(diagnostics.all()).isEmpty();
        assertThat(command.routes()).hasSize(3);
        assertThat(command.routes())
                .filteredOn(route -> route.path().equals("target"))
                .singleElement()
                .satisfies(route -> assertThat(route.specs()).hasSize(1));
    }

    @Test
    void moreThanOneSenderIsRejected() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(
                new DuplicateSenderCommand(), DuplicateSenderCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.DECLARATION_FAILED);
    }

    @Test
    void duplicateRoutesAreRejected() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(
                new DuplicateRouteCommand(), DuplicateRouteCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.DUPLICATE_ROUTE);
    }

    @Test
    void nonPublicSubcommandsAreRejected() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(new NonPublicCommand(), NonPublicCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.NON_PUBLIC_SUBCOMMAND);
    }

    @Test
    void unknownArgumentTypeIsRejected() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(new UnknownTypeCommand(), UnknownTypeCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.INVALID_ARGUMENT);
    }

    @Test
    void greedyArgumentMustBeLast() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(
                new GreedyNotLastCommand(), GreedyNotLastCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.INVALID_ARGUMENT);
    }

    @Test
    void optionalArgumentNeedsADefault() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(
                new MissingDefaultCommand(), MissingDefaultCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.INVALID_ARGUMENT);
    }

    @Test
    void missingArgAnnotationIsRejected() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(new MissingArgCommand(), MissingArgCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.DECLARATION_FAILED);
    }

    @Test
    void unknownSuggestionKeyIsRejected() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(
                new UnknownSuggestionCommand(), UnknownSuggestionCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.INVALID_ARGUMENT);
    }

    @Test
    void usageLimitAndCooldownKeyAreCompiled() {
        CommandCompiler keyed =
                new CommandCompiler(java.util.Map.of(), java.util.Map.of(), Set.of("dynamic"));
        Diagnostics diagnostics = new Diagnostics();
        CompiledCommand command =
                keyed.compile(new PolicyCommand(), PolicyCommand.class, diagnostics, roots);

        assertThat(diagnostics.all()).isEmpty();
        CompiledRoute guarded =
                command.routes().stream()
                        .filter(route -> route.path().equals("guarded"))
                        .findFirst()
                        .orElseThrow();
        assertThat(guarded.usageLimit()).isEqualTo(UsageLimit.Scope.ALL);
        assertThat(guarded.cooldownKey()).isEqualTo("dynamic");
        assertThat(guarded.cooldownSeconds()).isZero();
    }

    @Test
    void cooldownNeedsExactlyOneFormAndAKnownKey() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(new BadCooldownCommand(), BadCooldownCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.DECLARATION_FAILED);
        assertThat(diagnostics.all()).hasSize(2);
    }

    @Test
    void duplicateRootAcrossCommandsIsRejected() {
        Diagnostics diagnostics = new Diagnostics();
        compiler.compile(new FirstRootCommand(), FirstRootCommand.class, diagnostics, roots);
        compiler.compile(new SecondRootCommand(), SecondRootCommand.class, diagnostics, roots);

        assertThat(codes(diagnostics)).contains(ErrorCode.DUPLICATE_ROUTE);
    }

    private static List<ErrorCode> codes(Diagnostics diagnostics) {
        return diagnostics.all().stream().map(diagnostic -> diagnostic.code()).toList();
    }

    @Command(name = "policy")
    static final class PolicyCommand {

        @Subcommand("guarded")
        @UsageLimit(UsageLimit.Scope.ALL)
        @Cooldown(key = "dynamic")
        public void guarded(@Sender CommandSender sender) {}
    }

    @Command(name = "bad-cooldown")
    static final class BadCooldownCommand {

        @Subcommand("missing")
        @Cooldown
        public void missing(@Sender CommandSender sender) {}

        @Subcommand("unknown")
        @Cooldown(key = "unknown")
        public void unknown(@Sender CommandSender sender) {}
    }

    @Command(name = "valid", aliases = "v", description = "Valid")
    static final class ValidCommand {

        @Subcommand("buy <item> [amount]")
        public void buy(
                @Sender CommandSender sender,
                @Arg(value = "item") String item,
                @Arg(value = "amount", defaultValue = "1") int amount) {}

        @Subcommand("")
        public void root(@Sender CommandSender sender, CommandContext context) {}
    }

    @Command(name = "inferred")
    static final class InferredSenderCommand {

        @Subcommand("player")
        public void player(Player player) {}

        @Subcommand("console")
        public void console(ConsoleCommandSender sender) {}

        @Subcommand("target <target>")
        public void target(CommandSender sender, @Arg("target") Player target) {}
    }

    @Command(name = "duplicate-sender")
    static final class DuplicateSenderCommand {

        @Subcommand("value")
        public void value(@Sender CommandSender sender, Player player) {}
    }

    @Command(name = "duplicate")
    static final class DuplicateRouteCommand {

        @Subcommand("buy <item>")
        public void first(@Sender CommandSender sender, @Arg(value = "item") String item) {}

        @Subcommand("buy <item>")
        public void second(@Sender CommandSender sender, @Arg(value = "item") String item) {}
    }

    @Command(name = "nonpublic")
    static final class NonPublicCommand {

        @Subcommand("hidden")
        void hidden(@Sender CommandSender sender) {}
    }

    @Command(name = "unknown")
    static final class UnknownTypeCommand {

        @Subcommand("value <object>")
        public void value(@Sender CommandSender sender, @Arg(value = "object") Object value) {}
    }

    @Command(name = "greedy")
    static final class GreedyNotLastCommand {

        @Subcommand("give <items...> <target>")
        public void give(
                @Sender CommandSender sender,
                @Arg(value = "items") String[] items,
                @Arg(value = "target") Player target) {}
    }

    @Command(name = "optional")
    static final class MissingDefaultCommand {

        @Subcommand("value [amount]")
        public void value(@Sender CommandSender sender, @Arg(value = "amount") int amount) {}
    }

    @Command(name = "missing")
    static final class MissingArgCommand {

        @Subcommand("value <amount>")
        public void value(@Sender CommandSender sender, int amount) {}
    }

    @Command(name = "suggestion")
    static final class UnknownSuggestionCommand {

        @Subcommand("value <name>")
        public void value(
                @Sender CommandSender sender,
                @Arg(value = "name", suggest = "unknown-key") String name) {}
    }

    @Command(name = "first")
    static final class FirstRootCommand {

        @Subcommand("value")
        public void value(@Sender CommandSender sender) {}
    }

    @Command(name = "second", aliases = "first")
    static final class SecondRootCommand {

        @Subcommand("value")
        public void value(@Sender CommandSender sender) {}
    }
}
