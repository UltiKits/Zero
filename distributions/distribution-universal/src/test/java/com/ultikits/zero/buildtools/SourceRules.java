package com.ultikits.zero.buildtools;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Text-level rules that ArchUnit cannot express (string literals, resource paths, forbidden APIs).
 * The same engine scans production sources and the fixture tree that proves every rule fires.
 */
public final class SourceRules {

    public static final int DEFAULT_MAX_FILE_LINES = 600;

    public static final String MISSING_PACKAGE = "MISSING_PACKAGE";
    public static final String PACKAGE_OUTSIDE_NAMESPACE = "PACKAGE_OUTSIDE_NAMESPACE";
    public static final String BANNED_PACKAGE = "BANNED_PACKAGE";
    public static final String FILE_TOO_LONG = "FILE_TOO_LONG";
    public static final String STATIC_MUTABLE_FIELD = "STATIC_MUTABLE_FIELD";
    public static final String PACKAGE_NAME_LITERAL = "PACKAGE_NAME_LITERAL";
    public static final String RELATIVE_RESOURCE = "RELATIVE_RESOURCE";
    public static final String SERVICE_LOADER = "SERVICE_LOADER";
    public static final String SERVICES_RESOURCE = "SERVICES_RESOURCE";
    public static final String THREAD_LOCAL = "THREAD_LOCAL";
    public static final String SYSTEM_OUT_ERR = "SYSTEM_OUT_ERR";
    public static final String PRINT_STACK_TRACE = "PRINT_STACK_TRACE";
    public static final String THREAD_CREATION = "THREAD_CREATION";
    public static final String SET_ACCESSIBLE = "SET_ACCESSIBLE";
    public static final String PROCESS_OR_NETWORK = "PROCESS_OR_NETWORK";
    public static final String BUKKIT_STATIC_OUTSIDE_PLATFORM = "BUKKIT_STATIC_OUTSIDE_PLATFORM";

    public static final List<String> BANNED_PACKAGE_SEGMENTS =
            List.of(
                    "utils",
                    "util",
                    "impl",
                    "common",
                    "shared",
                    "manager",
                    "abstracts",
                    "interfaces",
                    "helper");

    private static final String ZERO = "com.ultikits.zero";
    private static final int MAX_REPORTED_PER_RULE = 5;

    private static final Pattern PACKAGE_DECLARATION =
            Pattern.compile("(?m)^\\s*package\\s+([a-zA-Z_][\\w.]*)\\s*;");
    private static final Pattern PACKAGE_NAME_LITERAL_PATTERN =
            Pattern.compile("\"[^\"\\n]*" + Pattern.quote(ZERO));
    private static final Pattern RELATIVE_RESOURCE_PATTERN =
            Pattern.compile("\\b(?:getResource|getResourceAsStream)\\s*\\(\\s*\"(?!/)");
    private static final Pattern STATIC_MUTABLE_FIELD_PATTERN =
            Pattern.compile(
                    "^\\s*(?:(?:public|protected|private|transient|volatile)\\s+)*static\\s+(?!final\\b)[^;]+;\\s*$");
    private static final Pattern THREAD_LOCAL_PATTERN = Pattern.compile("\\bThreadLocal\\b");
    private static final Pattern SERVICE_LOADER_PATTERN = Pattern.compile("\\bServiceLoader\\b");
    private static final Pattern SYSTEM_OUT_ERR_PATTERN =
            Pattern.compile("\\bSystem\\s*\\.\\s*(?:out|err)\\b");
    private static final Pattern PRINT_STACK_TRACE_PATTERN =
            Pattern.compile("\\.printStackTrace\\s*\\(");
    private static final Pattern THREAD_CREATION_PATTERN =
            Pattern.compile(
                    "\\bnew\\s+(?:Thread|Timer)\\s*\\(|\\b(?:Executors|ForkJoinPool)\\s*\\.");
    private static final Pattern SET_ACCESSIBLE_PATTERN =
            Pattern.compile("\\.setAccessible\\s*\\(");
    private static final Pattern PROCESS_OR_NETWORK_PATTERN =
            Pattern.compile(
                    "\\bSystem\\s*\\.\\s*exit\\s*\\(|Runtime\\s*\\.\\s*getRuntime\\s*\\(\\s*\\)\\s*\\.\\s*exec"
                            + "|\\.openStream\\s*\\(|\\bnew\\s+Socket\\s*\\(|\\bHttpClient\\b");
    private static final Pattern BUKKIT_STATIC_PATTERN = Pattern.compile("\\bBukkit\\s*\\.");

    private final Path reportRoot;
    private final List<Path> sourceRoots;
    private final int maxFileLines;
    private final boolean checkResources;

    private SourceRules(
            Path reportRoot, List<Path> sourceRoots, int maxFileLines, boolean checkResources) {
        this.reportRoot = reportRoot;
        this.sourceRoots = List.copyOf(sourceRoots);
        this.maxFileLines = maxFileLines;
        this.checkResources = checkResources;
    }

    public static SourceRules repository() {
        return new SourceRules(
                RepoLayout.root(), RepoLayout.mainJavaDirs(), DEFAULT_MAX_FILE_LINES, true);
    }

    public static SourceRules fixtureTree(Path fixturesRoot, int maxFileLines) {
        return new SourceRules(fixturesRoot, List.of(fixturesRoot), maxFileLines, false);
    }

    public Scan scan() {
        List<SourceFile> files = new ArrayList<>();
        List<Violation> violations = new ArrayList<>();
        List<Path> javaFiles = new ArrayList<>();
        for (Path sourceRoot : sourceRoots) {
            if (!Files.isDirectory(sourceRoot)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(sourceRoot)) {
                walk.filter(path -> path.toString().endsWith(".java")).forEach(javaFiles::add);
            } catch (IOException exception) {
                throw new UncheckedIOException("Cannot walk " + sourceRoot, exception);
            }
        }
        javaFiles.sort(Comparator.comparing(Path::toString));
        for (Path javaFile : javaFiles) {
            SourceFile file = read(javaFile);
            files.add(file);
            check(file, violations);
        }
        checkServiceDescriptors(violations);
        return new Scan(List.copyOf(files), List.copyOf(violations));
    }

    private SourceFile read(Path javaFile) {
        final String text;
        try {
            text = Files.readString(javaFile, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("Cannot read " + javaFile, exception);
        }
        String stripped = CommentStripper.strip(text);
        return new SourceFile(
                moduleOf(javaFile),
                relative(javaFile),
                packageOf(stripped),
                text.lines().toList(),
                stripped);
    }

    private void check(SourceFile file, List<Violation> violations) {
        String packageName = file.packageName();
        if (packageName.isEmpty()) {
            violations.add(
                    new Violation(
                            MISSING_PACKAGE, file.relativePath(), 1, "no package declaration"));
        } else {
            if (!packageName.equals(ZERO) && !packageName.startsWith(ZERO + ".")) {
                violations.add(
                        new Violation(
                                PACKAGE_OUTSIDE_NAMESPACE,
                                file.relativePath(),
                                1,
                                "package is outside " + ZERO + ": " + packageName));
            }
            for (String segment : packageName.split("\\.")) {
                if (BANNED_PACKAGE_SEGMENTS.contains(segment)) {
                    violations.add(
                            new Violation(
                                    BANNED_PACKAGE,
                                    file.relativePath(),
                                    1,
                                    "banned package segment '" + segment + "' in " + packageName));
                }
            }
        }

        if (file.lineCount() > maxFileLines) {
            violations.add(
                    new Violation(
                            FILE_TOO_LONG,
                            file.relativePath(),
                            maxFileLines + 1,
                            "file has " + file.lineCount() + " lines; budget is " + maxFileLines));
        }

        String code = file.strippedText();
        List<String> codeLines = code.lines().toList();
        for (int index = 0; index < codeLines.size(); index++) {
            String line = codeLines.get(index);
            if (STATIC_MUTABLE_FIELD_PATTERN.matcher(line).matches()) {
                violations.add(
                        new Violation(
                                STATIC_MUTABLE_FIELD,
                                file.relativePath(),
                                index + 1,
                                "mutable static field: " + line.strip()));
            }
        }

        find(
                PACKAGE_NAME_LITERAL_PATTERN,
                PACKAGE_NAME_LITERAL,
                file,
                code,
                "package name string literal",
                violations);
        find(
                RELATIVE_RESOURCE_PATTERN,
                RELATIVE_RESOURCE,
                file,
                code,
                "relative resource path",
                violations);
        find(
                SERVICE_LOADER_PATTERN,
                SERVICE_LOADER,
                file,
                code,
                "ServiceLoader is not allowed",
                violations);
        find(
                THREAD_LOCAL_PATTERN,
                THREAD_LOCAL,
                file,
                code,
                "ThreadLocal is not allowed",
                violations);
        find(
                SYSTEM_OUT_ERR_PATTERN,
                SYSTEM_OUT_ERR,
                file,
                code,
                "System.out/err is not allowed",
                violations);
        find(
                PRINT_STACK_TRACE_PATTERN,
                PRINT_STACK_TRACE,
                file,
                code,
                "printStackTrace is not allowed",
                violations);
        find(
                THREAD_CREATION_PATTERN,
                THREAD_CREATION,
                file,
                code,
                "bare threads or executors are not allowed",
                violations);
        if (!isReflectionAllowed(packageName)) {
            find(
                    SET_ACCESSIBLE_PATTERN,
                    SET_ACCESSIBLE,
                    file,
                    code,
                    "setAccessible is only allowed in the container and platform adapters",
                    violations);
        }
        find(
                PROCESS_OR_NETWORK_PATTERN,
                PROCESS_OR_NETWORK,
                file,
                code,
                "process or network access is not allowed",
                violations);
        if (!isPlatformOrBootstrap(packageName)) {
            find(
                    BUKKIT_STATIC_PATTERN,
                    BUKKIT_STATIC_OUTSIDE_PLATFORM,
                    file,
                    code,
                    "Bukkit.* is only allowed in platform and bootstrap",
                    violations);
        }
    }

    private static void find(
            Pattern pattern,
            String rule,
            SourceFile file,
            String code,
            String detail,
            List<Violation> violations) {
        Matcher matcher = pattern.matcher(code);
        int reported = 0;
        while (matcher.find() && reported < MAX_REPORTED_PER_RULE) {
            violations.add(
                    new Violation(
                            rule, file.relativePath(), lineOf(code, matcher.start()), detail));
            reported++;
        }
    }

    private void checkServiceDescriptors(List<Violation> violations) {
        if (!checkResources) {
            return;
        }
        for (String module : RepoLayout.MODULE_DIRS) {
            Path services =
                    RepoLayout.moduleDir(module).resolve("src/main/resources/META-INF/services");
            if (!Files.isDirectory(services)) {
                continue;
            }
            try (Stream<Path> entries = Files.list(services)) {
                entries.filter(Files::isRegularFile)
                        .sorted()
                        .forEach(
                                path ->
                                        violations.add(
                                                new Violation(
                                                        SERVICES_RESOURCE,
                                                        RepoLayout.relative(path),
                                                        1,
                                                        "META-INF/services is not allowed")));
            } catch (IOException exception) {
                throw new UncheckedIOException("Cannot list " + services, exception);
            }
        }
    }

    private String moduleOf(Path javaFile) {
        String relative = relative(javaFile);
        String matched = "fixtures";
        int matchedLength = -1;
        for (String module : RepoLayout.MODULE_DIRS) {
            if ((relative.equals(module) || relative.startsWith(module + "/"))
                    && module.length() > matchedLength) {
                matched = module;
                matchedLength = module.length();
            }
        }
        return matched;
    }

    private String relative(Path javaFile) {
        Path absolute = javaFile.toAbsolutePath().normalize();
        Path root = reportRoot.toAbsolutePath().normalize();
        return absolute.startsWith(root)
                ? root.relativize(absolute).toString().replace('\\', '/')
                : absolute.getFileName().toString();
    }

    private static String packageOf(String strippedSource) {
        Matcher matcher = PACKAGE_DECLARATION.matcher(strippedSource);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static boolean isReflectionAllowed(String packageName) {
        return packageName.equals(ZERO + ".kernel.runtime.internal")
                || packageName.startsWith(ZERO + ".kernel.runtime.internal.")
                || packageName.equals(ZERO + ".data")
                || packageName.startsWith(ZERO + ".data.")
                || packageName.equals(ZERO + ".platform")
                || packageName.startsWith(ZERO + ".platform.")
                || packageName.equals(ZERO + ".bukkit")
                || packageName.startsWith(ZERO + ".bukkit.");
    }

    private static boolean isPlatformOrBootstrap(String packageName) {
        return packageName.equals(ZERO + ".platform")
                || packageName.startsWith(ZERO + ".platform.")
                || packageName.equals(ZERO + ".bukkit")
                || packageName.startsWith(ZERO + ".bukkit.")
                || packageName.equals(ZERO + ".bootstrap")
                || packageName.startsWith(ZERO + ".bootstrap.");
    }

    private static int lineOf(String text, int index) {
        int line = 1;
        for (int position = 0; position < index && position < text.length(); position++) {
            if (text.charAt(position) == '\n') {
                line++;
            }
        }
        return line;
    }

    /** Result of one source scan. */
    public record Scan(List<SourceFile> files, List<Violation> violations) {

        public boolean isClean() {
            return violations.isEmpty();
        }

        public List<String> messages() {
            return violations.stream().map(Violation::toString).toList();
        }
    }
}
