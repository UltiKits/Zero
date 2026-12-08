package com.ultikits.zero.platform.paper.command.internal;

import com.ultikits.zero.game.command.CommandContext;
import com.ultikits.zero.game.command.SuggestionProvider;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Async;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Cooldown;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.command.annotation.UsageLimit;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.command.CommandSender;

/**
 * Compiles annotated command classes into routes. It validates the whole declaration and aggregates
 * problems in the supplied diagnostics; it never registers anything with the server.
 */
final class CommandCompiler {

    private static final Pattern ROOT_NAME = Pattern.compile("[a-z0-9_-]+");
    private static final Pattern LITERAL = Pattern.compile("[A-Za-z0-9_-]+");
    private static final Pattern REQUIRED_ARGUMENT =
            Pattern.compile("<([A-Za-z0-9_-]+)(\\.\\.\\.)?>");
    private static final Pattern OPTIONAL_ARGUMENT =
            Pattern.compile("\\[([A-Za-z0-9_-]+)(\\.\\.\\.)?\\]");
    private static final Set<String> BUILT_IN_SUGGESTIONS =
            Set.of("players", "worlds", "materials", "booleans");

    private final Map<Class<?>, ArgumentType<?>> customTypes;
    private final Map<String, SuggestionProvider> suggestions;
    private final Set<String> cooldownKeys;

    CommandCompiler(
            Map<Class<?>, ArgumentType<?>> customTypes,
            Map<String, SuggestionProvider> suggestions,
            Set<String> cooldownKeys) {
        this.customTypes = customTypes;
        this.suggestions = suggestions;
        this.cooldownKeys = Set.copyOf(cooldownKeys);
    }

    CompiledCommand compile(
            Object target, Class<?> type, Diagnostics diagnostics, Set<String> usedRootNames) {
        Command root = type.getAnnotation(Command.class);
        String location = type.getName();
        if (root == null) {
            diagnostics.add(ErrorCode.DECLARATION_FAILED, location, "missing @Command annotation");
            return new CompiledCommand("", List.of(), "", "", false, List.of());
        }

        String name = root.name().trim().toLowerCase(Locale.ROOT);
        if (!ROOT_NAME.matcher(name).matches()) {
            diagnostics.add(
                    ErrorCode.DECLARATION_FAILED, location, "invalid command name: " + root.name());
        }
        List<String> aliases = new ArrayList<>();
        for (String alias : root.aliases()) {
            String normalized = alias.trim().toLowerCase(Locale.ROOT);
            if (!ROOT_NAME.matcher(normalized).matches()) {
                diagnostics.add(ErrorCode.DECLARATION_FAILED, location, "invalid alias: " + alias);
                continue;
            }
            if (normalized.equals(name) || aliases.contains(normalized)) {
                diagnostics.add(ErrorCode.DUPLICATE_ROUTE, location, "duplicate alias: " + alias);
                continue;
            }
            aliases.add(normalized);
        }
        List<String> roots = new ArrayList<>();
        roots.add(name);
        roots.addAll(aliases);
        for (String candidate : roots) {
            if (!usedRootNames.add(candidate)) {
                diagnostics.add(
                        ErrorCode.DUPLICATE_ROUTE,
                        location,
                        "command root or alias is already registered: " + candidate);
            }
        }

        List<CompiledRoute> routes = new ArrayList<>();
        Set<String> routePaths = new HashSet<>();
        for (Method method : annotatedMethods(type)) {
            CompiledRoute route = compileRoute(target, type, root, method, diagnostics);
            if (route == null) {
                continue;
            }
            if (!routePaths.add(route.path())) {
                diagnostics.add(
                        ErrorCode.DUPLICATE_ROUTE,
                        type.getName() + "#" + method.getName(),
                        "duplicate route: " + (route.path().isEmpty() ? "<root>" : route.path()));
                continue;
            }
            routes.add(route);
        }
        if (routes.isEmpty()) {
            diagnostics.add(
                    ErrorCode.DECLARATION_FAILED,
                    location,
                    "a command needs at least one valid route");
        }
        return new CompiledCommand(
                name,
                List.copyOf(aliases),
                root.permission().trim(),
                root.description(),
                root.requireOp(),
                List.copyOf(routes));
    }

    private CompiledRoute compileRoute(
            Object target, Class<?> type, Command root, Method method, Diagnostics diagnostics) {
        String location = type.getName() + "#" + method.getName();
        Subcommand subcommand = method.getAnnotation(Subcommand.class);
        if (!Modifier.isPublic(method.getModifiers())) {
            diagnostics.add(
                    ErrorCode.NON_PUBLIC_SUBCOMMAND,
                    location,
                    "@Subcommand methods must be public");
            return null;
        }
        if (Modifier.isStatic(method.getModifiers())) {
            diagnostics.add(
                    ErrorCode.DECLARATION_FAILED,
                    location,
                    "@Subcommand methods must not be static");
            return null;
        }
        if (method.getReturnType() != void.class) {
            diagnostics.add(
                    ErrorCode.DECLARATION_FAILED, location, "@Subcommand methods must return void");
            return null;
        }

        List<Token> tokens = parseFormat(subcommand.value(), location, diagnostics);
        if (tokens == null) {
            return null;
        }

        Parameter[] parameters = method.getParameters();
        int[] parameterToSpec = new int[parameters.length];
        java.util.Arrays.fill(parameterToSpec, -1);
        int senderIndex = -1;
        int contextIndex = -1;
        Map<String, Integer> argumentParameters = new LinkedHashMap<>();
        for (int index = 0; index < parameters.length; index++) {
            Parameter parameter = parameters[index];
            Class<?> parameterType = parameter.getType();
            if (parameter.isAnnotationPresent(Sender.class)) {
                if (senderIndex >= 0) {
                    diagnostics.add(
                            ErrorCode.DECLARATION_FAILED,
                            location,
                            "more than one sender parameter");
                }
                if (!CommandSender.class.isAssignableFrom(parameterType)) {
                    diagnostics.add(
                            ErrorCode.DECLARATION_FAILED,
                            location,
                            "@Sender must be a CommandSender subtype, got "
                                    + parameterType.getSimpleName());
                }
                senderIndex = index;
            } else if (parameterType == CommandContext.class) {
                if (contextIndex >= 0) {
                    diagnostics.add(
                            ErrorCode.DECLARATION_FAILED,
                            location,
                            "more than one context parameter");
                }
                contextIndex = index;
            } else {
                Arg arg = parameter.getAnnotation(Arg.class);
                if (arg == null && CommandSender.class.isAssignableFrom(parameterType)) {
                    if (senderIndex >= 0) {
                        diagnostics.add(
                                ErrorCode.DECLARATION_FAILED,
                                location,
                                "more than one sender parameter");
                    }
                    senderIndex = index;
                    continue;
                }
                if (arg == null) {
                    diagnostics.add(
                            ErrorCode.DECLARATION_FAILED,
                            location,
                            "parameter "
                                    + parameter.getName()
                                    + " needs @Arg, @Sender or a CommandSender type");
                    continue;
                }
                String argumentName =
                        arg.value().isBlank() ? parameter.getName() : arg.value().trim();
                argumentParameters.put(argumentName, index);
            }
        }

        List<ArgumentSpec> specs = new ArrayList<>();
        List<CompiledRoute.Segment> segments = new ArrayList<>();
        Set<Integer> usedParameters = new HashSet<>();
        int literalCount = 0;
        for (Token token : tokens) {
            if (token.literal() != null) {
                segments.add(CompiledRoute.Segment.literal(token.literal()));
                literalCount++;
                continue;
            }
            Integer parameterIndex = argumentParameters.get(token.name());
            if (parameterIndex == null) {
                diagnostics.add(
                        ErrorCode.INVALID_ARGUMENT,
                        location,
                        "route argument <" + token.name() + "> has no matching @Arg parameter");
                continue;
            }
            if (!usedParameters.add(parameterIndex)) {
                diagnostics.add(
                        ErrorCode.INVALID_ARGUMENT,
                        location,
                        "parameter " + parameters[parameterIndex].getName() + " is bound twice");
                continue;
            }
            ArgumentSpec spec =
                    createSpec(parameters[parameterIndex], token, location, diagnostics);
            if (spec == null) {
                continue;
            }
            int specIndex = specs.size();
            specs.add(spec);
            parameterToSpec[parameterIndex] = specIndex;
            segments.add(CompiledRoute.Segment.argument(specIndex));
        }
        for (Map.Entry<String, Integer> entry : argumentParameters.entrySet()) {
            if (!usedParameters.contains(entry.getValue())) {
                diagnostics.add(
                        ErrorCode.INVALID_ARGUMENT,
                        location,
                        "@Arg '" + entry.getKey() + "' does not appear in the route format");
            }
        }
        if (specs.size()
                != segments.stream().filter(segment -> segment.literal() == null).count()) {
            return null;
        }

        String path =
                tokens.stream()
                        .filter(token -> token.literal() != null)
                        .map(Token::literal)
                        .reduce((left, right) -> left + " " + right)
                        .orElse("");
        String usage = subcommand.value().trim();
        String permission =
                subcommand.permission().trim().isEmpty()
                        ? root.permission().trim()
                        : subcommand.permission().trim();
        int cooldown = 0;
        String cooldownKey = "";
        Cooldown cooldownAnnotation = method.getAnnotation(Cooldown.class);
        if (cooldownAnnotation != null) {
            cooldown = cooldownAnnotation.value();
            cooldownKey = cooldownAnnotation.key().trim();
            if (!cooldownKey.isEmpty() && cooldown > 0) {
                diagnostics.add(
                        ErrorCode.DECLARATION_FAILED,
                        location,
                        "@Cooldown takes either value or key, not both");
            } else if (cooldownKey.isEmpty() && cooldown <= 0) {
                diagnostics.add(
                        ErrorCode.DECLARATION_FAILED,
                        location,
                        "@Cooldown needs a positive value or a key");
            } else if (cooldown < 0) {
                diagnostics.add(
                        ErrorCode.DECLARATION_FAILED, location, "@Cooldown must be positive");
            } else if (!cooldownKey.isEmpty() && !cooldownKeys.contains(cooldownKey)) {
                diagnostics.add(
                        ErrorCode.DECLARATION_FAILED,
                        location,
                        "unknown cooldown key '" + cooldownKey + "'");
            }
        }
        UsageLimit usageLimit = method.getAnnotation(UsageLimit.class);
        boolean async = method.isAnnotationPresent(Async.class);
        method.setAccessible(true);
        return new CompiledRoute(
                path,
                usage,
                permission,
                subcommand.description(),
                cooldown,
                cooldownKey,
                usageLimit == null ? null : usageLimit.value(),
                subcommand.requireOp(),
                async,
                method,
                target,
                List.copyOf(segments),
                List.copyOf(specs),
                senderIndex,
                contextIndex,
                senderIndex >= 0 ? parameters[senderIndex].getType() : CommandSender.class,
                parameterToSpec,
                literalCount);
    }

    private ArgumentSpec createSpec(
            Parameter parameter, Token token, String location, Diagnostics diagnostics) {
        Class<?> type = parameter.getType();
        Arg arg = parameter.getAnnotation(Arg.class);
        String argumentName = arg.value().isBlank() ? parameter.getName() : arg.value().trim();
        ArgumentType<?> custom = customTypes.get(type);
        if (custom == null && !ArgumentParsers.supports(type) && !ArgumentParsers.isGreedy(type)) {
            diagnostics.add(
                    ErrorCode.INVALID_ARGUMENT,
                    location,
                    "unknown argument type "
                            + type.getSimpleName()
                            + " for <"
                            + argumentName
                            + ">");
            return null;
        }
        if (token.greedy() && !ArgumentParsers.isGreedy(type)) {
            diagnostics.add(
                    ErrorCode.INVALID_ARGUMENT,
                    location,
                    "greedy argument <" + argumentName + "> needs String[], List<String> or Text");
            return null;
        }
        if (!token.greedy() && ArgumentParsers.isGreedy(type)) {
            diagnostics.add(
                    ErrorCode.INVALID_ARGUMENT,
                    location,
                    "argument <" + argumentName + "> needs the greedy ... suffix");
            return null;
        }
        String defaultValue = arg.defaultValue();
        if (token.optional() && !token.greedy() && defaultValue.isEmpty()) {
            diagnostics.add(
                    ErrorCode.INVALID_ARGUMENT,
                    location,
                    "optional argument <" + argumentName + "> needs a defaultValue");
            return null;
        }
        String suggest = arg.suggest().trim();
        if (!suggest.isEmpty()
                && !BUILT_IN_SUGGESTIONS.contains(suggest)
                && !suggestions.containsKey(suggest)) {
            diagnostics.add(
                    ErrorCode.INVALID_ARGUMENT,
                    location,
                    "unknown suggestion key '" + suggest + "' for <" + argumentName + ">");
            return null;
        }
        return new ArgumentSpec(
                argumentName,
                type,
                token.optional(),
                token.greedy(),
                defaultValue,
                suggest,
                custom);
    }

    private static List<Token> parseFormat(
            String format, String location, Diagnostics diagnostics) {
        String trimmed = format.trim();
        if (trimmed.isEmpty()) {
            return List.of();
        }
        List<Token> tokens = new ArrayList<>();
        Set<String> names = new HashSet<>();
        boolean seenArgument = false;
        boolean seenOptional = false;
        boolean seenGreedy = false;
        for (String raw : trimmed.split("\\s+")) {
            Matcher required = REQUIRED_ARGUMENT.matcher(raw);
            Matcher optional = OPTIONAL_ARGUMENT.matcher(raw);
            Token token;
            if (required.matches()) {
                token = new Token(null, required.group(1), false, required.group(2) != null);
            } else if (optional.matches()) {
                token = new Token(null, optional.group(1), true, optional.group(2) != null);
            } else if (LITERAL.matcher(raw).matches()) {
                token = new Token(raw.toLowerCase(Locale.ROOT), null, false, false);
            } else {
                diagnostics.add(
                        ErrorCode.INVALID_ARGUMENT, location, "invalid route token: " + raw);
                return null;
            }
            if (token.literal() != null) {
                if (seenArgument) {
                    diagnostics.add(
                            ErrorCode.INVALID_ARGUMENT,
                            location,
                            "literal '" + raw + "' cannot follow an argument");
                    return null;
                }
            } else {
                if (seenGreedy) {
                    diagnostics.add(
                            ErrorCode.INVALID_ARGUMENT,
                            location,
                            "the greedy argument must be last");
                    return null;
                }
                if (!token.optional() && seenOptional) {
                    diagnostics.add(
                            ErrorCode.INVALID_ARGUMENT,
                            location,
                            "required argument '" + raw + "' cannot follow an optional argument");
                    return null;
                }
                if (!names.add(token.name())) {
                    diagnostics.add(
                            ErrorCode.INVALID_ARGUMENT,
                            location,
                            "duplicate argument name: " + token.name());
                    return null;
                }
                seenArgument = true;
                seenOptional |= token.optional();
                seenGreedy |= token.greedy();
            }
            tokens.add(token);
        }
        return List.copyOf(tokens);
    }

    private static List<Method> annotatedMethods(Class<?> type) {
        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> current = type;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            hierarchy.add(0, current);
        }
        List<Method> methods = new ArrayList<>();
        for (Class<?> current : hierarchy) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.isAnnotationPresent(Subcommand.class) && !method.isSynthetic()) {
                    methods.add(method);
                }
            }
        }
        return methods;
    }

    private record Token(String literal, String name, boolean optional, boolean greedy) {}
}
