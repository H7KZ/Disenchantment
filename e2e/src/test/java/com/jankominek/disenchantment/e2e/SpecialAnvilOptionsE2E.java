package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.BlockPos;
import io.github.h7kz.proofstone.api.Cell;
import io.github.h7kz.proofstone.api.CellTest;
import io.github.h7kz.proofstone.api.Click;
import io.github.h7kz.proofstone.api.Client;
import io.github.h7kz.proofstone.api.Face;
import io.github.h7kz.proofstone.api.Item;
import io.github.h7kz.proofstone.api.ItemView;
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.PlayerState;
import io.github.h7kz.proofstone.api.PluginHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Assumptions;

/**
 * The special-anvil options that {@link SpecialAnvilE2E} and {@link SpecialAnvilPlacementE2E} cover only at their defaults
 * (docs/user/CONFIG.md "Special Anvils", PERMISSIONS.md): {@code drop-special-item: false}, {@code hint-message: false}, a
 * custom {@code item.name} / {@code item.lore}, custom {@code recipe.ingredients}, and the {@code disenchantment.anvil.special}
 * permission. Each scenario is paired with the same layout at the other setting. Permissions are denied through the e2e
 * hooks plugin ({@code perms.<name>}), the only way a test can take a node from a player.
 */
@Proofstone(plugins = {"target/support-jars/*-hooks.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class SpecialAnvilOptionsE2E {

    private static final String SPECIAL_KEY = "disenchantment:special_anvil";
    private static final Pattern HINT = Pattern.compile("only works at a special anvil");
    /** Plain stone at (0,64,1); the anvil lands on it at (0,65,1), next to the player. */
    private static final BlockPos BASE = new BlockPos(0, 64, 1);
    private static final BlockPos PLACED = new BlockPos(0, 65, 1);

    private static String plain(String text) {
        return text == null ? null : text.replaceAll("§.", "");
    }

    private static boolean isSpecial(ItemView item) {
        return item.is("anvil") && item.pdc() != null && item.pdc().containsKey(SPECIAL_KEY);
    }

    private static ItemView firstAnvil(PlayerState state) {
        return state.inventory().values().stream().filter(item -> item.is("anvil")).findFirst().orElseThrow();
    }

    private static PlayerHandle standByTheBase(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextTo(agent, client, "minecraft:stone");
        agent.command("setblock 0 64 1 minecraft:stone");
        return player;
    }

    /** Empties the inventory and gives one special anvil, which lands in hotbar slot 0, the held item. */
    private static void holdSpecialAnvil(Agent agent, Client client, PlayerHandle player) {
        agent.command("clear " + client.name());
        player.awaitState("empty inventory", state -> state.inventory().isEmpty());
        agent.command("disenchantment give anvil " + client.name() + " 1");
        player.awaitState("a special anvil in the inventory", state -> state.inventory().values().stream()
                .anyMatch(SpecialAnvilOptionsE2E::isSpecial));
    }

    private static void placeHeldAnvil(Agent agent, Client client) {
        client.placeBlock(BASE, Face.UP);
        assertThat(agent.blockType("world", PLACED)).as("the anvil was placed").isEqualTo("minecraft:anvil");
    }

    private static void breakPlaced(Agent agent, Client client) {
        client.breakBlock(PLACED);
        assertThat(agent.blockType("world", PLACED)).as("the anvil was broken").isEqualTo("minecraft:air");
    }

    /** Places the held special anvil, breaks it in survival with a pickaxe and returns the anvil the player picks up. */
    private static ItemView placeBreakAndPickUp(Agent agent, Client client, PlayerHandle player) {
        placeHeldAnvil(agent, client);
        player.give(Item.of("iron_pickaxe")); // the placed anvil freed hotbar slot 0, so the pickaxe is the held item
        breakPlaced(agent, client);
        // On the drop's spot, so the pickup does not depend on the drop's random drift.
        agent.command("tp " + client.name() + " 0.5 65 1.5");
        client.awaitPosition("on the drop's spot", p -> p.y() >= 65.0 && p.y() < 65.5);
        ItemView dropped = firstAnvil(player.awaitState("the dropped anvil is picked up",
                state -> state.inventory().values().stream().anyMatch(item -> item.is("anvil"))));
        agent.command("tp " + client.name() + " 0.5 64 0.5");
        client.awaitPosition("back beside the base", p -> p.y() == 64.0 && p.z() < 1.0);
        return dropped;
    }

    /**
     * {@code drop-special-item: false}: breaking a special anvil drops a plain anvil (CONFIG.md "Special Anvils": the switch
     * swaps the drop "instead of a plain anvil"). Control: the default {@code true} drops the special item, same player and spot.
     * Survival with the block-break-speed attribute, so the gate is the one of {@link SpecialAnvilPlacementE2E}.
     */
    @CellTest
    void dropSpecialItemOffDropsAPlainAnvil(Cell cell, Agent agent, Client client) {
        String breakSpeed = SpecialAnvilPlacementE2E.breakSpeedAttribute(cell);
        Assumptions.assumeTrue(breakSpeed != null, "Minecraft " + cell.version() + " has no block-break-speed attribute (added in 1.20.5), "
                + "so a survival break cannot be made instant; the drop is covered on the cells that have it");
        PlayerHandle player = standByTheBase(agent, client);
        agent.command("gamemode survival " + client.name());
        agent.command("attribute " + client.name() + " " + breakSpeed + " base set 1000000");

        try (Cfg ignored = Cfg.with(agent, Map.of("special-anvils.drop-special-item", false))) {
            holdSpecialAnvil(agent, client, player);
            ItemView plainDrop = placeBreakAndPickUp(agent, client, player);
            assertThat(plainDrop.name()).as("drop-special-item false: the drop has no custom name").isNull();
            assertThat(plainDrop.pdc() == null || !plainDrop.pdc().containsKey(SPECIAL_KEY))
                    .as("drop-special-item false: the drop carries no special marker").isTrue();
        }

        holdSpecialAnvil(agent, client, player);
        ItemView specialDrop = placeBreakAndPickUp(agent, client, player);
        // Default item.name "&dEnchanter's Anvil" (CONFIG.md "Special Anvils"), colour code translated.
        assertThat(plain(specialDrop.name())).as("control, drop-special-item true").isEqualTo("Enchanter's Anvil");
        assertThat(specialDrop.pdc()).containsEntry(SPECIAL_KEY, (byte) 1);
    }

    /**
     * {@code hint-message: false} (the default) says nothing at an anvil that is not special. Absence is read by order: a
     * marker sent to the player after the attempt must be the first of {hint, marker} in the client's chat buffer. Control:
     * {@code hint-message: true} at the same anvil sends the hint (en.yml {@code special-anvil-required}). The off step runs
     * first, so the hint's 5 s rate limit (CONFIG.md) cannot have been started by it.
     */
    @CellTest
    void hintMessageOffSaysNothing(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(30).give(Item.of("diamond_sword").enchant("sharpness", 5)).give(Item.of("book"));
        String marker = "e2e-marker-hint-off";

        try (Cfg ignored = Cfg.with(agent, Map.of("special-anvils.mode", "MARKED", "special-anvils.hint-message", false))) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                assertThat(anvil.slot(2).isEmpty()).as("an unmarked anvil in MARKED mode offers nothing").isTrue();
            }
            agent.command("tellraw " + client.name() + " \"" + marker + "\"");
            assertThat(client.awaitMessage(Pattern.compile(HINT.pattern() + "|" + marker)))
                    .as("no hint arrived before the marker").contains(marker);
        }

        try (Cfg ignored = Cfg.with(agent, Map.of("special-anvils.mode", "MARKED", "special-anvils.hint-message", true))) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                assertThat(client.awaitMessage(HINT)).as("control, hint-message true").contains("special anvil");
            }
        }
        assertThat(player.state().level()).isEqualTo(30);
    }

    /**
     * Without {@code disenchantment.anvil.special} the special item is placed as a normal anvil with no mark (PERMISSIONS.md),
     * so in MARKED mode it offers no book and, with the hint on, the player is told why (the hint proves the gate refused, not
     * the layout). Control: with the permission, the same item at the same spot offers the book. Creative: the break is instant.
     */
    @CellTest
    void withoutTheSpecialPermissionTheItemPlacesAPlainAnvil(Agent agent, Client client) {
        PlayerHandle player = standByTheBase(agent, client);
        agent.command("gamemode creative " + client.name());
        player.awaitState("creative", state -> "creative".equalsIgnoreCase(state.gamemode()));
        player.level(30);
        PluginHandle hooks = agent.plugin("DisenchantmentE2eHooks");
        String perms = "perms." + client.name().toLowerCase(Locale.ROOT);
        try (Cfg ignored = Cfg.with(agent, Map.of("special-anvils.mode", "MARKED", "special-anvils.hint-message", true))) {
            hooks.patchConfig(perms, List.of("disenchantment.anvil.special=false"));
            holdSpecialAnvil(agent, client, player);
            player.give(Item.of("diamond_sword").enchant("sharpness", 5)).give(Item.of("book"));
            placeHeldAnvil(agent, client);
            try (Window anvil = client.openBlock(PLACED)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                assertThat(anvil.slot(2).isEmpty()).as("special item placed without the permission").isTrue();
                assertThat(client.awaitMessage(HINT)).contains("special anvil");
            }
            breakPlaced(agent, client);

            hooks.patchConfig(perms, List.of());
            holdSpecialAnvil(agent, client, player);
            player.give(Item.of("diamond_sword").enchant("sharpness", 5)).give(Item.of("book"));
            placeHeldAnvil(agent, client);
            try (Window anvil = client.openBlock(PLACED)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                ItemView book = anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                assertThat(book.storedEnchants()).as("control, with the permission").isEqualTo(Map.of("minecraft:sharpness", 5));
            }
            breakPlaced(agent, client);
        } finally {
            hooks.patchConfig(perms, List.of());
        }
    }

    /**
     * A custom {@code item.name} and {@code item.lore} reach the item {@code /disenchantment give anvil} hands out, with the
     * {@code &} codes translated (CONFIG.md "Special Anvils"; ItemView exposes plain text, so the text is compared without
     * colour). Control: the default config gives the default name and lore (config.yml comments).
     */
    @CellTest
    void theGivenItemCarriesTheConfiguredNameAndLore(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        holdSpecialAnvil(agent, client, player);
        ItemView standard = firstAnvil(player.state());
        assertThat(plain(standard.name())).as("default item.name").isEqualTo("Enchanter's Anvil");
        assertThat(standard.lore()).extracting(SpecialAnvilOptionsE2E::plain).as("default item.lore")
                .containsExactly("Place to create a disenchanting anvil");

        try (Cfg ignored = Cfg.with(agent, Map.of("special-anvils.item.name", "&bRune Forge",
                "special-anvils.item.lore", List.of("&eFirst line", "&aSecond line")))) {
            holdSpecialAnvil(agent, client, player);
            ItemView custom = firstAnvil(player.state());
            assertThat(custom.name()).as("the & code was translated").doesNotContain("&");
            assertThat(plain(custom.name())).isEqualTo("Rune Forge");
            assertThat(custom.lore()).as("the & codes were translated").noneMatch(line -> line.contains("&"));
            assertThat(custom.lore()).extracting(SpecialAnvilOptionsE2E::plain).containsExactly("First line", "Second line");
            assertThat(custom.pdc()).containsEntry(SPECIAL_KEY, (byte) 1);
        }
    }

    /**
     * Custom {@code recipe.ingredients} (E: DIAMOND) craft the special anvil from a diamond over an anvil, and the default
     * ingredient (an emerald) in the same grid crafts nothing (CONFIG.md "Special Anvils": "Material for each shape character").
     */
    @CellTest
    void customRecipeIngredientsReplaceTheDefaultOne(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextTo(agent, client, "minecraft:crafting_table");
        player.give(Item.of("emerald")).give(Item.of("diamond")).give(Item.of("anvil"));
        try (Cfg ignored = Cfg.with(agent, Map.of("special-anvils.recipe.enabled", true,
                "special-anvils.recipe.shape", List.of("E", "A"),
                "special-anvils.recipe.ingredients", Map.of("E", "DIAMOND", "A", "ANVIL")))) {
            try (Window table = client.openBlock(ANVIL)) {
                assertThat(table.type()).isEqualTo("minecraft:crafting");
                table.moveFromInventory(item -> item.is("emerald"), 1);
                table.moveFromInventory(item -> item.is("anvil"), 4);
                assertThat(table.slot(0).isEmpty()).as("the default ingredient no longer crafts").isTrue();
            }

            try (Window table = client.openBlock(ANVIL)) {
                // The first window returned its items to the inventory when it closed.
                table.moveFromInventory(item -> item.is("diamond"), 1);
                table.moveFromInventory(item -> item.is("anvil"), 4);
                ItemView crafted = table.awaitSlot(0, item -> item.is("anvil"));
                assertThat(plain(crafted.name())).isEqualTo("Enchanter's Anvil");
                table.click(0, Click.LEFT);
                table.awaitCursor(item -> item.is("anvil"));
                table.click(Fixture.firstFreePlayerSlot(table), Click.LEFT);
            }
            PlayerState after = player.awaitState("the crafted special anvil",
                    state -> state.inventory().values().stream().anyMatch(SpecialAnvilOptionsE2E::isSpecial));
            assertThat(after.inventory().values()).as("the diamond was consumed").noneMatch(item -> item.is("diamond"));
            assertThat(after.inventory().values()).as("the emerald was not").anyMatch(item -> item.is("emerald"));
            assertThat(after.inventory().values().stream().filter(item -> item.is("anvil")).count())
                    .as("the plain anvil was consumed by the recipe").isEqualTo(1);
        }
    }
}
