package com.ultikits.zero.bukkit.command.internal;

import com.ultikits.zero.api.command.SuggestionProvider;
import com.ultikits.zero.api.command.spi.CommandInstaller;
import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.command.annotation.UsageLimit;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.Text;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Compiles command classes, validates the whole declaration, registers the roots with the server
 * command map and removes them again on close. It is created once per {@code Zero} instance.
 */
public final class BukkitCommandInstaller implements CommandInstaller {

    private static final String PREFIX = "[UltiKits Zero] ";
    private static final int MAX_SUGGESTIONS = 50;

    private final JavaPlugin plugin;
    private final Scheduler scheduler;
    private final Messages messages;
    private final CommandCompiler compiler;
    private final Map<String, SuggestionProvider> suggestions;
    private final Map<String, IntSupplier> cooldownProviders;
    private final List<ZeroCommand> installed = new ArrayList<>();
    private final Map<String, Long> cooldownStamps = new ConcurrentHashMap<>();
    private final Set<String> activeRoutes = ConcurrentHashMap.newKeySet();
    private final Set<TaskHandle> asyncTasks = ConcurrentHashMap.newKeySet();
    private boolean installedOnce;

    public BukkitCommandInstaller(
            JavaPlugin plugin,
            Scheduler scheduler,
            Messages messages,
            Map<Class<?>, ArgumentType<?>> customTypes,
            Map<String, SuggestionProvider> suggestions,
            Map<String, IntSupplier> cooldownProviders) {
        this.plugin = plugin;
        this.scheduler = scheduler;
        this.messages = messages;
        this.compiler = new CommandCompiler(customTypes, suggestions, cooldownProviders.keySet());
        this.suggestions = Map.copyOf(suggestions);
        this.cooldownProviders = Map.copyOf(cooldownProviders);
    }

    /** Compiles and registers every command; returns the number of routes. */
    @Override
    public int install(List<Object> commandInstances) {
        if (installedOnce) {
            throw new ZeroException(
                    ErrorCode.LATE_COMMAND_REGISTRATION,
                    "commands must be installed exactly once during activation");
        }
        installedOnce = true;

        Diagnostics diagnostics = new Diagnostics();
        Set<String> rootNames = new LinkedHashSet<>();
        List<CompiledCommand> compiled = new ArrayList<>();
        for (Object instance : commandInstances) {
            compiled.add(compiler.compile(instance, instance.getClass(), diagnostics, rootNames));
        }

        CommandMap commandMap = plugin.getServer().getCommandMap();
        Map<String, org.bukkit.command.Command> known = commandMap.getKnownCommands();
        String fallback = plugin.getName().toLowerCase(Locale.ROOT);
        for (CompiledCommand command : compiled) {
            for (String root : command.rootNames()) {
                if (root.isEmpty()) {
                    continue;
                }
                if (known.containsKey(root) || known.containsKey(fallback + ":" + root)) {
                    diagnostics.add(
                            ErrorCode.DUPLICATE_ROUTE,
                            command.name(),
                            "a command or alias is already registered: " + root);
                }
            }
        }
        diagnostics.throwIfAny();

        int routes = 0;
        try {
            for (CompiledCommand command : compiled) {
                ZeroCommand zeroCommand = new ZeroCommand(command, this);
                zeroCommand.setDescription(command.description());
                zeroCommand.setAliases(command.aliases());
                if (!commandMap.register(fallback, zeroCommand)) {
                    throw new ZeroException(
                            ErrorCode.DUPLICATE_ROUTE,
                            "the command map rejected the root '" + command.name() + "'");
                }
                installed.add(zeroCommand);
                routes += command.routeCount();
            }
        } catch (RuntimeException failure) {
            for (ZeroCommand command : installed) {
                command.disable();
                command.unregister(commandMap);
            }
            installed.clear();
            throw failure;
        }
        return routes;
    }

    /** Removes every command and cancels command-owned asynchronous tasks. Idempotent. */
    @Override
    public void uninstallAll() {
        CommandMap commandMap = plugin.getServer().getCommandMap();
        for (ZeroCommand command : installed) {
            command.disable();
            command.unregister(commandMap);
        }
        installed.clear();
        cooldownStamps.clear();
        activeRoutes.clear();
        for (TaskHandle task : asyncTasks) {
            task.cancel();
        }
        asyncTasks.clear();
    }

    boolean execute(CompiledCommand command, CommandSender sender, String label, String[] args) {
        List<String> raw = List.of(args);
        boolean hasRootRoute = command.routes().stream().anyMatch(route -> route.path().isEmpty());
        boolean hasExplicitHelp =
                command.routes().stream()
                        .anyMatch(
                                route ->
                                        route.path().equals("help")
                                                || route.path().startsWith("help "));
        if (raw.isEmpty() && !hasRootRoute) {
            sendHelp(command, sender);
            return true;
        }
        if (!hasExplicitHelp && raw.size() == 1 && raw.get(0).equalsIgnoreCase("help")) {
            sendHelp(command, sender);
            return true;
        }

        CompiledRoute.Match best = null;
        for (CompiledRoute route : command.routes()) {
            CompiledRoute.Match match = route.match(raw);
            if (match != null && (best == null || match.score() > best.score())) {
                best = match;
            }
        }
        if (best == null) {
            sendHelp(command, sender);
            return true;
        }

        CompiledRoute route = best.route();
        if (!checkAccess(command, route, sender)) {
            return true;
        }

        Object[] arguments;
        try {
            arguments =
                    route.bind(sender, label, raw.subList(route.literalCount(), raw.size()), best);
        } catch (CommandFailure failure) {
            feedback(sender, failure);
            return true;
        }
        String usageKey = acquireUsage(command, route, sender);
        if (usageKey == null) {
            busy(command, route, sender);
            return true;
        }
        try {
            // The cooldown is stamped only after the arguments bind, so a malformed invocation
            // never locks the sender out of the route. A busy rejection happens before this point
            // and therefore never consumes the cooldown.
            if (!checkCooldown(command, route, sender)) {
                releaseUsage(usageKey);
                return true;
            }

            Runnable action =
                    () -> {
                        try {
                            route.invoke(arguments);
                        } catch (RuntimeException failure) {
                            CommandFailure reported =
                                    failure instanceof CommandFailure commandFailure
                                            ? commandFailure
                                            : new CommandFailure(
                                                    ErrorCode.COMMAND_EXECUTION_FAILED,
                                                    "Command method failed: "
                                                            + failure.getClass().getSimpleName(),
                                                    failure);
                            logFailure(reported);
                            if (route.async()) {
                                scheduler.sync(() -> feedback(sender, reported));
                            } else {
                                feedback(sender, reported);
                            }
                        } finally {
                            releaseUsage(usageKey);
                        }
                    };

            if (route.async()) {
                messages.sendOrDefault(
                        sender, messages.key("command.processing"), Text.plain("Processing..."));
                AtomicReference<TaskHandle> reference = new AtomicReference<>();
                TaskHandle handle =
                        scheduler.runAsync(
                                () -> {
                                    try {
                                        action.run();
                                    } finally {
                                        TaskHandle current = reference.get();
                                        if (current != null) {
                                            asyncTasks.remove(current);
                                        }
                                    }
                                });
                reference.set(handle);
                asyncTasks.add(handle);
            } else {
                action.run();
            }
            return true;
        } catch (RuntimeException schedulingFailure) {
            releaseUsage(usageKey);
            throw schedulingFailure;
        }
    }

    private String acquireUsage(
            CompiledCommand command, CompiledRoute route, CommandSender sender) {
        UsageLimit.Scope scope = route.usageLimit();
        if (scope == null) {
            return "";
        }
        String key =
                scope == UsageLimit.Scope.ALL
                        ? command.name() + "|" + route.path()
                        : senderKey(sender) + "|" + command.name() + "|" + route.path();
        return activeRoutes.add(key) ? key : null;
    }

    private void releaseUsage(String key) {
        if (!key.isEmpty()) {
            activeRoutes.remove(key);
        }
    }

    private void busy(CompiledCommand command, CompiledRoute route, CommandSender sender) {
        messages.sendOrDefault(
                sender,
                messages.key("command.busy"),
                Text.plain("This command is already running."),
                Arg.string("command", command.name()),
                Arg.string("route", route.path()));
    }

    List<String> complete(CompiledCommand command, CommandSender sender, String[] args) {
        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        int current = args.length - 1;

        for (CompiledRoute route : command.routes()) {
            if (!command.canSee(route, sender)) {
                continue;
            }
            List<CompiledRoute.Segment> segments = route.segments();
            if (args.length == 0) {
                if (!segments.isEmpty() && segments.get(0).literal() != null) {
                    candidates.add(segments.get(0).literal());
                }
                continue;
            }
            int segmentIndex = 0;
            boolean matched = true;
            for (int index = 0; index < current; index++) {
                if (segmentIndex >= segments.size()) {
                    matched = false;
                    break;
                }
                CompiledRoute.Segment segment = segments.get(segmentIndex);
                if (segment.literal() != null) {
                    if (!segment.literal().equalsIgnoreCase(args[index])) {
                        matched = false;
                        break;
                    }
                    segmentIndex++;
                } else if (route.specs().get(segment.specIndex()).greedy()) {
                    matched = false;
                    break;
                } else {
                    segmentIndex++;
                }
            }
            if (!matched || segmentIndex >= segments.size()) {
                continue;
            }
            CompiledRoute.Segment currentSegment = segments.get(segmentIndex);
            if (currentSegment.literal() != null) {
                addCandidate(candidates, currentSegment.literal(), prefix);
            } else {
                ArgumentSpec spec = route.specs().get(currentSegment.specIndex());
                for (String suggestion : suggestions(spec, sender, args[current])) {
                    addCandidate(candidates, suggestion, prefix);
                }
            }
        }

        List<String> result = new ArrayList<>();
        for (String candidate : candidates) {
            if (result.size() >= MAX_SUGGESTIONS) {
                break;
            }
            result.add(candidate);
        }
        return result;
    }

    private List<String> suggestions(ArgumentSpec spec, CommandSender sender, String prefix) {
        if (!spec.suggest().isEmpty()) {
            return switch (spec.suggest()) {
                case "players" -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
                case "worlds" -> Bukkit.getWorlds().stream().map(World::getName).toList();
                case "materials" ->
                        Arrays.stream(Material.values())
                                .filter(Material::isItem)
                                .map(material -> material.name().toLowerCase(Locale.ROOT))
                                .toList();
                case "booleans" -> List.of("true", "false");
                default -> {
                    SuggestionProvider provider = suggestions.get(spec.suggest());
                    yield provider == null ? List.of() : provider.suggest(sender, prefix);
                }
            };
        }
        if (spec.type().isEnum()) {
            return Arrays.stream(spec.type().getEnumConstants())
                    .map(constant -> constant.toString().toLowerCase(Locale.ROOT))
                    .toList();
        }
        return List.of();
    }

    private static void addCandidate(Set<String> candidates, String value, String prefix) {
        if (value.toLowerCase(Locale.ROOT).startsWith(prefix)) {
            candidates.add(value);
        }
    }

    private boolean checkAccess(
            CompiledCommand command, CompiledRoute route, CommandSender sender) {
        if ((command.requireOp() || route.requireOp()) && !sender.isOp()) {
            feedback(
                    sender,
                    new CommandFailure(ErrorCode.PERMISSION_DENIED, "You must be an operator"));
            return false;
        }
        String permission = route.permission();
        if (!permission.isEmpty() && !sender.hasPermission(permission)) {
            feedback(
                    sender,
                    new CommandFailure(
                            ErrorCode.PERMISSION_DENIED,
                            "You do not have permission: " + permission));
            return false;
        }
        return true;
    }

    private boolean checkCooldown(
            CompiledCommand command, CompiledRoute route, CommandSender sender) {
        int seconds = route.cooldownSeconds();
        if (!route.cooldownKey().isEmpty()) {
            IntSupplier provider = cooldownProviders.get(route.cooldownKey());
            try {
                seconds = provider == null ? 0 : provider.getAsInt();
            } catch (RuntimeException failure) {
                CommandFailure reported =
                        new CommandFailure(
                                ErrorCode.COMMAND_EXECUTION_FAILED,
                                "Cannot resolve cooldown '" + route.cooldownKey() + "'",
                                failure);
                logFailure(reported);
                feedback(sender, reported);
                return false;
            }
        }
        if (seconds <= 0) {
            return true;
        }
        String key = senderKey(sender) + "|" + command.name() + "|" + route.path();
        long now = System.currentTimeMillis();
        Long last = cooldownStamps.get(key);
        if (last != null) {
            long remaining = seconds * 1000L - (now - last);
            if (remaining > 0) {
                long wait = (remaining + 999) / 1000;
                messages.sendOrDefault(
                        sender,
                        messages.key("command.cooldown"),
                        Text.plain("Wait " + wait + "s before using this again."),
                        Arg.number("seconds", wait));
                return false;
            }
        }
        cooldownStamps.put(key, now);
        return true;
    }

    private void sendHelp(CompiledCommand command, CommandSender sender) {
        String root =
                command.description().isBlank()
                        ? "/" + command.name()
                        : "/" + command.name() + " - " + command.description();
        messages.sendOrDefault(
                sender,
                messages.key("command.help.header"),
                Text.plain(root),
                Arg.string("command", command.name()),
                Arg.string("description", command.description()));
        int visible = 0;
        for (CompiledRoute route : command.routes()) {
            if (!command.canSee(route, sender)) {
                continue;
            }
            visible++;
            String usage = route.usage().isBlank() ? "" : " " + route.usage();
            String description = route.description().isBlank() ? "" : " - " + route.description();
            messages.sendOrDefault(
                    sender,
                    messages.key("command.help.line"),
                    Text.plain("  /" + command.name() + usage + description),
                    Arg.string("command", command.name()),
                    Arg.string("usage", route.usage()),
                    Arg.string("description", route.description()));
        }
        if (visible == 0) {
            messages.sendOrDefault(
                    sender,
                    messages.key("command.help.none"),
                    Text.plain("  No accessible subcommands."));
        }
    }

    private void feedback(CommandSender sender, CommandFailure failure) {
        messages.sendOrDefault(
                sender,
                messages.key("command.error"),
                Text.plain(failure.code().tag() + " " + failure.getMessage()),
                Arg.string("code", failure.code().code()),
                Arg.string("message", failure.getMessage()));
    }

    private void logFailure(CommandFailure failure) {
        if (failure.getCause() == null) {
            plugin.getLogger().warning(PREFIX + failure.code() + " " + failure.getMessage());
        } else {
            plugin.getLogger()
                    .log(
                            Level.WARNING,
                            PREFIX + failure.code() + " " + failure.getMessage(),
                            failure.getCause());
        }
    }

    private static String senderKey(CommandSender sender) {
        return sender instanceof Player player ? player.getUniqueId().toString() : sender.getName();
    }
}
