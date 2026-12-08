package com.ultikits.zero.kernel.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class TextContractTest {

    @Test
    void textValuesKeepTheirMode() {
        assertThat(Text.plain("<red>x").isParsed()).isFalse();
        assertThat(Text.parsed("<red>x").isParsed()).isTrue();
        assertThat(Text.key(MessageKey.of("demo:hello")).isKey()).isTrue();
        assertThat(Text.plain("x").toString()).isEqualTo("x");
    }

    @Test
    void textCanCarryNamedArguments() {
        Text text =
                Text.of(
                        MessageKey.of("demo:hello"),
                        Arg.string("name", "Ada"),
                        Arg.number("count", 2));

        assertThat(text.isKey()).isTrue();
        assertThat(text.arguments()).extracting(Arg::name).containsExactly("name", "count");
        assertThat(text.arguments()).extracting(Arg::value).containsExactly("Ada", "2");
        assertThatThrownBy(
                        () ->
                                Text.of(
                                        MessageKey.of("demo:hello"),
                                        Arg.string("name", "Ada"),
                                        Arg.string("name", "Grace")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate");
        assertThat(Text.parsed("<x>", Arg.string("x", "y")).arguments()).hasSize(1);
    }

    @Test
    void argumentsCarryParsingTrust() {
        assertThat(Arg.string("name", "<red>").parsed()).isFalse();
        assertThat(Arg.number("n", 3).value()).isEqualTo("3");
        assertThat(Arg.parsed("trusted", "<red>").parsed()).isTrue();
        assertThatThrownBy(() -> Arg.string("bad name", "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void messageKeysAreNamespacedPaths() {
        MessageKey key = MessageKey.of("demo:shop.bought");
        assertThat(key.namespace()).isEqualTo("demo");
        assertThat(key.path()).isEqualTo("shop.bought");
        assertThat(key.toString()).isEqualTo("demo:shop.bought");
        assertThatThrownBy(() -> MessageKey.of("missing-colon"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MessageKey("BAD", "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
