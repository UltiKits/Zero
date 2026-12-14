package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Enforces the closed platform-type allowlist in game/kernel public signatures (ADR-0003). */
class PlatformTypeAllowlistTest {

    private static final Set<String> ALLOWED =
            Set.of(
                    "org.bukkit.entity.Player",
                    "org.bukkit.command.CommandSender",
                    "org.bukkit.inventory.ItemStack",
                    "org.bukkit.Location",
                    "org.bukkit.World",
                    "org.bukkit.entity.Entity",
                    "org.bukkit.Material",
                    "org.bukkit.NamespacedKey",
                    "org.bukkit.plugin.Plugin",
                    "io.papermc.paper.datacomponent.DataComponentType",
                    "net.kyori.adventure.text.Component",
                    "net.kyori.adventure.audience.Audience",
                    "org.bukkit.entity.EntityType",
                    "org.bukkit.Chunk",
                    "org.bukkit.event.Event",
                    "org.bukkit.event.EventPriority");

    @Test
    void onlyAllowlistedPlatformTypesAppearInGameAndKernelSignatures() {
        var classes = new ClassFileImporter().importPackages("com.ultikits.zero");
        for (JavaClass type : classes) {
            String name = type.getName();
            if (!name.startsWith("com.ultikits.zero.api.")
                    && !name.startsWith("com.ultikits.zero.kernel.")) {
                continue;
            }
            for (JavaMethod method : type.getMethods()) {
                if (!method.getModifiers()
                        .contains(com.tngtech.archunit.core.domain.JavaModifier.PUBLIC)) {
                    continue;
                }
                assertAllowed(method.getRawReturnType());
                for (JavaClass parameter : method.getRawParameterTypes()) {
                    assertAllowed(parameter);
                }
            }
            for (JavaConstructor constructor : type.getConstructors()) {
                if (!constructor
                        .getModifiers()
                        .contains(com.tngtech.archunit.core.domain.JavaModifier.PUBLIC)) {
                    continue;
                }
                for (JavaClass parameter : constructor.getRawParameterTypes()) {
                    assertAllowed(parameter);
                }
            }
        }
    }

    @Test
    void allowlistIsClosed() {
        assertThat(ALLOWED).isNotEmpty();
        assertThat(List.copyOf(ALLOWED)).doesNotContain("org.bukkit.inventory.meta.ItemMeta");
        assertThat(List.copyOf(ALLOWED)).doesNotContain("org.bukkit.inventory.Inventory");
    }

    private static void assertAllowed(JavaClass type) {
        String name = type.getName();
        int nested = name.indexOf('$');
        if (nested > 0) {
            name = name.substring(0, nested);
        }
        if (name.startsWith("org.bukkit.")
                || name.startsWith("io.papermc.")
                || name.startsWith("net.kyori.adventure.")) {
            assertThat(ALLOWED).as("platform type in a public signature: " + name).contains(name);
        }
    }
}
