package com.ultikits.zero.platform.paper.command.internal;

import com.ultikits.zero.game.command.CommandContext;
import com.ultikits.zero.kernel.command.annotation.UsageLimit;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** One executable route: its literal segments, argument specs, method and runtime checks. */
final class CompiledRoute {

    private final String path;
    private final String usage;
    private final String permission;
    private final String description;
    private final int cooldownSeconds;
    private final String cooldownKey;
    private final UsageLimit.Scope usageLimit;
    private final boolean requireOp;
    private final boolean async;
    private final Method method;
    private final Object target;
    private final List<Segment> segments;
    private final List<ArgumentSpec> specs;
    private final int senderIndex;
    private final int contextIndex;
    private final Class<?> senderType;
    private final int[] parameterToSpec;
    private final int literalCount;

    CompiledRoute(
            String path,
            String usage,
            String permission,
            String description,
            int cooldownSeconds,
            String cooldownKey,
            UsageLimit.Scope usageLimit,
            boolean requireOp,
            boolean async,
            Method method,
            Object target,
            List<Segment> segments,
            List<ArgumentSpec> specs,
            int senderIndex,
            int contextIndex,
            Class<?> senderType,
            int[] parameterToSpec,
            int literalCount) {
        this.path = path;
        this.usage = usage;
        this.permission = permission;
        this.description = description;
        this.cooldownSeconds = cooldownSeconds;
        this.cooldownKey = cooldownKey;
        this.usageLimit = usageLimit;
        this.requireOp = requireOp;
        this.async = async;
        this.method = method;
        this.target = target;
        this.segments = List.copyOf(segments);
        this.specs = List.copyOf(specs);
        this.senderIndex = senderIndex;
        this.contextIndex = contextIndex;
        this.senderType = Objects.requireNonNull(senderType, "senderType");
        this.parameterToSpec = parameterToSpec.clone();
        this.literalCount = literalCount;
    }

    String path() {
        return path;
    }

    String usage() {
        return usage;
    }

    String permission() {
        return permission;
    }

    String description() {
        return description;
    }

    int cooldownSeconds() {
        return cooldownSeconds;
    }

    String cooldownKey() {
        return cooldownKey;
    }

    UsageLimit.Scope usageLimit() {
        return usageLimit;
    }

    boolean requireOp() {
        return requireOp;
    }

    boolean async() {
        return async;
    }

    List<ArgumentSpec> specs() {
        return specs;
    }

    List<Segment> segments() {
        return segments;
    }

    int literalCount() {
        return literalCount;
    }

    boolean canSee(CommandSender sender) {
        if (requireOp && !sender.isOp()) {
            return false;
        }
        if (!senderType.isInstance(sender)) {
            return false;
        }
        return permission.isEmpty() || sender.hasPermission(permission);
    }

    Match match(List<String> raw) {
        List<List<String>> captured = new ArrayList<>(specs.size());
        for (int index = 0; index < specs.size(); index++) {
            captured.add(new ArrayList<>());
        }
        int rawIndex = 0;
        for (Segment segment : segments) {
            if (segment.literal() != null) {
                if (rawIndex >= raw.size()
                        || !segment.literal().equalsIgnoreCase(raw.get(rawIndex))) {
                    return null;
                }
                rawIndex++;
                continue;
            }
            ArgumentSpec spec = specs.get(segment.specIndex());
            if (spec.greedy()) {
                List<String> rest = raw.subList(rawIndex, raw.size());
                if (!spec.optional() && rest.isEmpty()) {
                    return null;
                }
                captured.get(segment.specIndex()).addAll(rest);
                rawIndex = raw.size();
            } else if (rawIndex < raw.size()) {
                captured.get(segment.specIndex()).add(raw.get(rawIndex++));
            } else if (!spec.optional()) {
                return null;
            }
        }
        if (rawIndex != raw.size()) {
            return null;
        }
        int score = literalCount * 100 + captured.stream().mapToInt(List::size).sum();
        return new Match(this, captured, score);
    }

    Object[] bind(CommandSender sender, String label, List<String> rawArgs, Match match) {
        CommandContext context =
                new CommandContext(
                        sender,
                        sender instanceof Player player ? player : null,
                        label,
                        path,
                        rawArgs);
        Object[] arguments = new Object[parameterToSpec.length];
        for (int index = 0; index < arguments.length; index++) {
            if (index == senderIndex) {
                arguments[index] = bindSender(sender, index);
            } else if (index == contextIndex) {
                arguments[index] = context;
            } else {
                int specIndex = parameterToSpec[index];
                ArgumentSpec spec = specs.get(specIndex);
                try {
                    arguments[index] = spec.parse(match.captured().get(specIndex), sender);
                } catch (IllegalArgumentException failure) {
                    throw new CommandFailure(
                            ErrorCode.INVALID_ARGUMENT,
                            "Invalid <" + spec.name() + ">: " + failure.getMessage());
                }
            }
        }
        return arguments;
    }

    void invoke(Object[] arguments) {
        try {
            method.invoke(target, arguments);
        } catch (InvocationTargetException exception) {
            throw new CommandFailure(
                    ErrorCode.COMMAND_EXECUTION_FAILED,
                    "Command method failed: " + describe(exception.getCause()),
                    exception.getCause());
        } catch (IllegalAccessException exception) {
            throw new CommandFailure(
                    ErrorCode.COMMAND_EXECUTION_FAILED,
                    "Command method is not accessible",
                    exception);
        }
    }

    private Object bindSender(CommandSender sender, int index) {
        Class<?> type = method.getParameterTypes()[index];
        if (!type.isInstance(sender)) {
            String expected = type == Player.class ? "a player" : type.getSimpleName() + " senders";
            throw new CommandFailure(
                    ErrorCode.SENDER_MISMATCH, "This command can only be run by " + expected);
        }
        return type.cast(sender);
    }

    private static String describe(Throwable throwable) {
        String message = throwable.getMessage();
        return throwable.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    /** A segment is either a literal or a reference into the argument-spec list. */
    record Segment(String literal, int specIndex) {

        static Segment literal(String value) {
            return new Segment(value, -1);
        }

        static Segment argument(int specIndex) {
            return new Segment(null, specIndex);
        }
    }

    /** One matched input and its captured raw values per spec. */
    record Match(CompiledRoute route, List<List<String>> captured, int score) {}
}
