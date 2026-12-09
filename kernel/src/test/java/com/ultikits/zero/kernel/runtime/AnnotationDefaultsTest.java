package com.ultikits.zero.kernel.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Cooldown;
import com.ultikits.zero.kernel.command.annotation.UsageLimit;
import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.Range;
import com.ultikits.zero.kernel.data.Column;
import org.junit.jupiter.api.Test;

class AnnotationDefaultsTest {

    @Test
    void scheduledDefaultsAreLiteralAndSynchronous() throws NoSuchMethodException {
        Scheduled scheduled = Sample.class.getDeclaredMethod("tick").getAnnotation(Scheduled.class);
        assertThat(scheduled.delay()).isZero();
        assertThat(scheduled.period()).isEqualTo(20);
        assertThat(scheduled.async()).isFalse();
    }

    @Test
    void commandAndConfigDefaultsAreUsable() throws NoSuchMethodException {
        Command command = Sample.class.getAnnotation(Command.class);
        assertThat(command.name()).isEqualTo("sample");
        assertThat(command.aliases()).isEmpty();
        assertThat(command.requireOp()).isFalse();

        Arg arg =
                Sample.class
                        .getDeclaredMethod("run", String.class)
                        .getParameters()[0]
                        .getAnnotation(Arg.class);
        assertThat(arg.value()).isEmpty();
        assertThat(arg.defaultValue()).isEmpty();

        Cooldown cooldown =
                Sample.class.getDeclaredMethod("run", String.class).getAnnotation(Cooldown.class);
        assertThat(cooldown.value()).isEqualTo(2);
        assertThat(cooldown.key()).isEmpty();

        UsageLimit usageLimit =
                Sample.class.getDeclaredMethod("limited").getAnnotation(UsageLimit.class);
        assertThat(usageLimit.value()).isEqualTo(UsageLimit.Scope.SENDER);
    }

    @Test
    void beanAnnotationsExposeTheirValues() {
        Name name = Sample.class.getAnnotation(Name.class);
        Priority priority = Sample.class.getAnnotation(Priority.class);
        assertThat(name.value()).isEqualTo("sampleBean");
        assertThat(priority.value()).isEqualTo(5);
    }

    @Test
    void configAndDataAnnotationsExposeTheirValues() throws NoSuchFieldException {
        ConfigFile configFile = Sample.class.getAnnotation(ConfigFile.class);
        assertThat(configFile.value()).isEqualTo("config.yml");
        Entry entry = Sample.class.getDeclaredField("name").getAnnotation(Entry.class);
        assertThat(entry.path()).isEqualTo("sample.name");
        Range range = Sample.class.getDeclaredField("name").getAnnotation(Range.class);
        assertThat(range.min()).isZero();
        assertThat(range.max()).isEqualTo(10);
        Column column = Sample.class.getDeclaredField("name").getAnnotation(Column.class);
        assertThat(column.unique()).isTrue();
        assertThat(Sample.class.getDeclaredField("sessions").getAnnotation(PlayerCache.class))
                .isNotNull();
    }

    @Command(name = "sample")
    @ConfigFile("config.yml")
    @Name("sampleBean")
    @Priority(5)
    static final class Sample {

        @Entry(path = "sample.name")
        @Range(min = 0, max = 10)
        @Column(value = "name", unique = true)
        private String name;

        @Scheduled(period = 20)
        void tick() {}

        @Cooldown(2)
        void run(@Arg String value) {}

        @UsageLimit
        void limited() {}

        @PlayerCache
        private final java.util.Map<java.util.UUID, String> sessions = new java.util.HashMap<>();
    }
}
