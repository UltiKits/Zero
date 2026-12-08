package com.example.zerodemo;

import com.ultikits.zero.Zero;
import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.game.ui.Menu;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.data.Query;
import com.ultikits.zero.kernel.text.Text;
import java.util.List;
import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

@Command(name = "home", aliases = {"h"}, description = "Manage your homes")
public final class HomeCommand {

    private static final int MAX_HOMES = 10;

    private final Zero zero;
    private final Messages messages;

    public HomeCommand(Zero zero, Messages messages) {
        this.zero = zero;
        this.messages = messages;
    }

    @Subcommand("set <name>")
    public void set(@Sender Player player, @Arg("name") String name) {
        String owner = player.getUniqueId().toString();
        long existing = zero.data(Home.class).count(Query.where("owner", owner).and("name", name));
        long total = zero.data(Home.class).count(Query.where("owner", owner));
        if (existing == 0 && total >= MAX_HOMES) {
            messages.send(player, messages.key("home.limit"), number("max", MAX_HOMES));
            return;
        }
        zero.data(Home.class).deleteAll(Query.where("owner", owner).and("name", name));
        zero.data(Home.class).save(new Home(owner, name, player.getLocation()));
        messages.send(player, messages.key("home.saved"), arg("name", name));
    }

    @Subcommand("tp <name>")
    public void tp(@Sender Player player, @Arg(value = "name", suggest = "homes") String name) {
        String owner = player.getUniqueId().toString();
        Optional<Home> home =
                zero.data(Home.class)
                        .findFirst(Query.where("owner", owner).and("name", name));
        if (home.isEmpty()) {
            messages.send(player, messages.key("home.missing"), arg("name", name));
            return;
        }
        World world = player.getServer().getWorld(home.get().world());
        if (world == null) {
            messages.send(player, messages.key("home.world-missing"), arg("name", name));
            return;
        }
        player.teleport(home.get().location(world));
        messages.send(player, messages.key("home.teleported"), arg("name", name));
    }

    @Subcommand("list")
    public void list(@Sender Player player) {
        String owner = player.getUniqueId().toString();
        List<Home> homes =
                zero.data(Home.class).query(Query.where("owner", owner).orderBy("name"));
        messages.send(
                player,
                messages.key("home.list-header"),
                number("count", homes.size()));
        for (Home home : homes) {
            messages.send(
                    player, messages.key("home.list-line"), arg("name", home.name()));
        }
    }

    /** A small menu built with row/column placement and a filled border. */
    @Subcommand("menu")
    public void menu(@Sender Player player) {
        String owner = player.getUniqueId().toString();
        List<Home> homes =
                zero.data(Home.class).query(Query.where("owner", owner).orderBy("name"));
        Menu.Builder builder =
                Menu.builder(Text.parsed("<dark_gray>Your homes"), 3)
                        .fillBorder(
                                Items.builder(Material.GRAY_STAINED_GLASS_PANE)
                                        .name(Text.plain(" "))
                                        .build());
        int shown = Math.min(homes.size(), 7);
        for (int index = 0; index < shown; index++) {
            Home home = homes.get(index);
            builder.button(
                    1,
                    index + 1,
                    Items.builder(Material.RED_BED).name(Text.plain(home.name())).build(),
                    viewer -> messages.send(viewer, messages.key("home.selected"), arg("name", home.name())));
        }
        zero.ui().open(player, builder.build());
    }

    @Subcommand("delete <name>")
    public void delete(@Sender Player player, @Arg("name") String name) {
        String owner = player.getUniqueId().toString();
        int removed =
                zero.data(Home.class).deleteAll(Query.where("owner", owner).and("name", name));
        messages.send(
                player,
                removed > 0 ? messages.key("home.deleted") : messages.key("home.missing"),
                arg("name", name));
    }

    // The command annotation and the text placeholder share the simple name Arg, so the demo keeps
    // the annotation import and builds placeholders through these two helpers.
    private static com.ultikits.zero.kernel.text.Arg arg(String name, String value) {
        return com.ultikits.zero.kernel.text.Arg.string(name, value);
    }

    private static com.ultikits.zero.kernel.text.Arg number(String name, Number value) {
        return com.ultikits.zero.kernel.text.Arg.number(name, value);
    }
}
