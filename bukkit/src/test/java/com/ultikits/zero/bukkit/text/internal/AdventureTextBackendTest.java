package com.ultikits.zero.bukkit.text.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.MessageKey;
import com.ultikits.zero.kernel.text.Text;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AdventureTextBackendTest {

    private static final PlainTextComponentSerializer PLAIN =
            PlainTextComponentSerializer.plainText();

    private final AdventureTextBackend backend = new AdventureTextBackend(Logger.getLogger("test"));

    @Test
    void rendersCatalogTemplatesWithUnparsedArguments(@TempDir Path directory) throws IOException {
        write(
                directory,
                "en.yml",
                """
                shop:
                  bought: "<green>Bought <item> for <price>."
                  escaped: "<item>"
                """);

        backend.load(directory, Locale.US);

        assertThat(backend.messageCount()).isEqualTo(2);
        assertThat(
                        PLAIN.serialize(
                                backend.render(
                                        Text.key(MessageKey.of("demo:shop.bought")),
                                        List.of(
                                                Arg.string("item", "Diamond"),
                                                Arg.number("price", 3)),
                                        Locale.US)))
                .isEqualTo("Bought Diamond for 3.");
        assertThat(
                        PLAIN.serialize(
                                backend.render(
                                        Text.key(MessageKey.of("demo:shop.escaped")),
                                        List.of(Arg.string("item", "<red>injected")),
                                        Locale.US)))
                .isEqualTo("<red>injected");
    }

    @Test
    void plainTextIsNeverParsed(@TempDir Path directory) throws IOException {
        write(directory, "en.yml", "hello: \"<green>hi\"\n");
        backend.load(directory, Locale.US);

        assertThat(
                        PLAIN.serialize(
                                backend.render(Text.plain("<green>literal"), List.of(), Locale.US)))
                .isEqualTo("<green>literal");
        assertThat(
                        PLAIN.serialize(
                                backend.render(Text.parsed("<green>parsed"), List.of(), Locale.US)))
                .isEqualTo("parsed");
    }

    @Test
    void missingKeysFallBackToTheKey(@TempDir Path directory) throws IOException {
        write(directory, "en.yml", "hello: \"hi\"\n");
        backend.load(directory, Locale.US);

        assertThat(
                        PLAIN.serialize(
                                backend.render(
                                        Text.key(MessageKey.of("demo:missing")),
                                        List.of(),
                                        Locale.US)))
                .isEqualTo("demo:missing");
    }

    @Test
    void localeChainUsesLanguageThenFallback(@TempDir Path directory) throws IOException {
        write(directory, "en.yml", "hello: \"Hello <name>\"\n");
        write(directory, "de.yml", "hello: \"Hallo <name>\"\n");
        backend.load(directory, Locale.US);

        assertThat(
                        PLAIN.serialize(
                                backend.render(
                                        Text.key(MessageKey.of("demo:hello")),
                                        List.of(Arg.string("name", "Ada")),
                                        Locale.GERMAN)))
                .isEqualTo("Hallo Ada");
        assertThat(
                        PLAIN.serialize(
                                backend.render(
                                        Text.key(MessageKey.of("demo:hello")),
                                        List.of(Arg.string("name", "Ada")),
                                        Locale.FRENCH)))
                .isEqualTo("Hello Ada");
    }

    @Test
    void malformedCatalogKeepsThePreviousSnapshot(@TempDir Path directory) throws IOException {
        write(directory, "en.yml", "hello: \"hi\"\n");
        backend.load(directory, Locale.US);
        assertThat(backend.messageCount()).isEqualTo(1);

        write(directory, "broken.yml", "hello: [unclosed\n");
        backend.load(directory, Locale.US);

        assertThat(backend.messageCount()).isEqualTo(1);
    }

    @Test
    void missingDirectoryIsAnEmptyCatalog(@TempDir Path directory) {
        backend.load(directory.resolve("absent"), Locale.US);
        assertThat(backend.messageCount()).isZero();
    }

    private static void write(Path directory, String name, String content) throws IOException {
        Files.writeString(directory.resolve(name), content, StandardCharsets.UTF_8);
    }
}
