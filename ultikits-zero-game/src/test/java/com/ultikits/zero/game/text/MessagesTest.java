package com.ultikits.zero.game.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class MessagesTest {

    @Test
    void resolvesKeysAndFallsBackToText() {
        FakeBackend backend = new FakeBackend();
        Messages messages = new Messages("demo", backend, Locale.US, Path.of("messages"));
        assertThat(messages.namespace()).isEqualTo("demo");
        assertThat(messages.fallback()).isEqualTo(Locale.US);
        assertThat(messages.key("hello").toString()).isEqualTo("demo:hello");
        assertThat(messages.render(Text.plain("<red>x")).toString()).contains("<red>x");
        assertThat(
                        messages.renderOrDefault(
                                        null,
                                        messages.key("missing"),
                                        Text.plain("fallback"),
                                        Arg.string("x", "y"))
                                .toString())
                .contains("fallback");
    }

    @Test
    void embeddedArgumentsAreMergedAndExplicitArgumentsWin() {
        FakeBackend backend = new FakeBackend();
        Messages messages = new Messages("demo", backend, Locale.US, Path.of("messages"));
        Text text =
                Text.of(messages.key("hello"), Arg.string("name", "Ada"), Arg.number("count", 1));

        messages.render(text, Arg.string("name", "Grace"));

        assertThat(backend.lastArgs).extracting(Arg::name).containsExactly("name", "count");
        assertThat(backend.lastArgs).extracting(Arg::value).containsExactly("Grace", "1");
    }

    @Test
    void rendersInAnExplicitLocale() {
        FakeBackend backend = new FakeBackend();
        Messages messages = new Messages("demo", backend, Locale.US, Path.of("messages"));

        messages.render(Text.plain("x"), Locale.GERMANY, Arg.string("name", "Ada"));

        assertThat(backend.lastLocale).isEqualTo(Locale.GERMANY);
        assertThat(backend.lastArgs).extracting(Arg::name).containsExactly("name");
    }

    @Test
    void reloadCountsEntries() {
        FakeBackend backend = new FakeBackend();
        Messages messages = new Messages("demo", backend, Locale.US, Path.of("messages"));
        assertThat(messages.reload()).isEqualTo(1);
        assertThat(backend.loaded).isTrue();
    }

    @AfterEach
    void tearDown() {
        if (MockBukkit.isMocked()) {
            MockBukkit.unmock();
        }
    }

    @Test
    void sendsInEachRecipientsLocale() {
        ServerMock server = MockBukkit.mock();
        PlayerMock ann = server.addPlayer("Ann");
        PlayerMock ben = server.addPlayer("Ben");
        LocaleResolver resolver =
                audience ->
                        audience instanceof Player player && player.getName().equals("Ben")
                                ? Locale.GERMANY
                                : Locale.US;
        Messages messages =
                new Messages("demo", new LocaleBackend(), Locale.US, resolver, Path.of("messages"));

        messages.send(Audience.audience(List.of(ann, ben)), Text.plain("hi"));

        assertThat(plain(ann.nextComponentMessage())).isEqualTo("hi/en");
        assertThat(plain(ben.nextComponentMessage())).isEqualTo("hi/de");
    }

    @Test
    void actionBarUsesTheSamePerRecipientPath() {
        ServerMock server = MockBukkit.mock();
        PlayerMock ann = server.addPlayer("Ann");
        Messages messages =
                new Messages(
                        "demo",
                        new LocaleBackend(),
                        Locale.US,
                        LocaleResolver.playerLocale(Locale.US),
                        Path.of("messages"));

        messages.sendActionBar(ann, Text.plain("hint"));

        assertThat(plain(ann.nextActionBar())).isEqualTo("hint/en");
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    @Test
    void sendsTitleAndSubtitlePerRecipientInTheirLocale() {
        TitleRecorder ann = new TitleRecorder();
        TitleRecorder ben = new TitleRecorder();
        LocaleResolver resolver = audience -> audience == ben ? Locale.GERMANY : Locale.US;
        Messages messages =
                new Messages("demo", new LocaleBackend(), Locale.US, resolver, Path.of("messages"));

        messages.sendTitle(
                Audience.audience(List.of(ann, ben)), Text.plain("title"), Text.plain("sub"));

        assertThat(ann.titles).hasSize(1);
        Title first = ann.titles.get(0);
        assertThat(plain(first.title())).isEqualTo("title/en");
        assertThat(plain(first.subtitle())).isEqualTo("sub/en");
        assertThat(first.times().fadeIn()).isEqualTo(java.time.Duration.ofMillis(500));
        assertThat(first.times().stay()).isEqualTo(java.time.Duration.ofSeconds(3));
        assertThat(first.times().fadeOut()).isEqualTo(java.time.Duration.ofSeconds(1));

        assertThat(ben.titles).hasSize(1);
        assertThat(plain(ben.titles.get(0).title())).isEqualTo("title/de");
        assertThat(plain(ben.titles.get(0).subtitle())).isEqualTo("sub/de");
    }

    @Test
    void titleTimesAreAppliedAndValidated() {
        TitleRecorder viewer = new TitleRecorder();
        Messages messages =
                new Messages(
                        "demo",
                        new LocaleBackend(),
                        Locale.US,
                        LocaleResolver.playerLocale(Locale.US),
                        Path.of("messages"));

        messages.sendTitle(
                viewer,
                Text.plain("t"),
                Text.plain("s"),
                java.time.Duration.ofSeconds(1),
                java.time.Duration.ofSeconds(2),
                java.time.Duration.ofSeconds(3));

        Title title = viewer.titles.get(0);
        assertThat(title.times().fadeIn()).isEqualTo(java.time.Duration.ofSeconds(1));
        assertThat(title.times().stay()).isEqualTo(java.time.Duration.ofSeconds(2));
        assertThat(title.times().fadeOut()).isEqualTo(java.time.Duration.ofSeconds(3));

        assertThatThrownBy(
                        () ->
                                messages.sendTitle(
                                        viewer,
                                        Text.plain("t"),
                                        Text.plain("s"),
                                        java.time.Duration.ofSeconds(-1),
                                        java.time.Duration.ofSeconds(2),
                                        java.time.Duration.ofSeconds(3)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fadeIn");
    }

    @Test
    void hasReportsCatalogPaths() {
        Messages messages =
                new Messages(
                        "demo",
                        new KnownPathBackend(),
                        Locale.US,
                        LocaleResolver.playerLocale(Locale.US),
                        Path.of("messages"));

        assertThat(messages.has("known.path")).isTrue();
        assertThat(messages.has(messages.key("missing.path"))).isFalse();
    }

    /** Records {@link Title}s instead of sending them. */
    private static final class TitleRecorder implements Audience {

        private final List<Title> titles = new java.util.ArrayList<>();

        @Override
        public void showTitle(Title title) {
            titles.add(title);
        }
    }

    private static final class KnownPathBackend implements TextBackend {

        @Override
        public void load(Path catalogDirectory, Locale fallback) {}

        @Override
        public int messageCount() {
            return 1;
        }

        @Override
        public boolean hasMessage(String path) {
            return "known.path".equals(path);
        }

        @Override
        public Component render(Text text, List<Arg> args, Locale requested) {
            return Component.text(text.value());
        }
    }

    private static final class LocaleBackend implements TextBackend {

        @Override
        public void load(Path catalogDirectory, Locale fallback) {}

        @Override
        public int messageCount() {
            return 0;
        }

        @Override
        public Component render(Text text, List<Arg> args, Locale requested) {
            return Component.text(text.value() + "/" + requested.getLanguage());
        }
    }

    private static final class FakeBackend implements TextBackend {

        private boolean loaded;
        private String lastText;
        private List<Arg> lastArgs = List.of();
        private Locale lastLocale;

        @Override
        public void load(Path catalogDirectory, Locale fallback) {
            loaded = true;
        }

        @Override
        public int messageCount() {
            return 1;
        }

        @Override
        public boolean hasMessage(String path) {
            return false;
        }

        @Override
        public Component render(Text text, List<Arg> args, Locale requested) {
            lastText = text.value();
            lastArgs = List.copyOf(args);
            lastLocale = requested;
            return Component.text(text.isKey() ? text.key().orElseThrow().path() : text.value());
        }
    }
}
