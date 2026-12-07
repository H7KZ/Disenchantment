package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
import static com.jankominek.disenchantment.e2e.Fixture.POST_SHATTER;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.CellTest;
import io.github.h7kz.proofstone.api.Click;
import io.github.h7kz.proofstone.api.Client;
import io.github.h7kz.proofstone.api.DualAssert;
import io.github.h7kz.proofstone.api.EventProbe;
import io.github.h7kz.proofstone.api.Item;
import io.github.h7kz.proofstone.api.ItemView;
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * World denylists with the player's world listed, the global {@code enabled} switch and maintenance mode. Every "no
 * result" has its control in the same test: the same layout offers the plugin's book with the default config.
 *
 * <p>The player's world is {@code world}, the default world of a Proofstone fixture (Agent.blockType Javadoc); the
 * world tests assert that the anvil is in that world through {@code Agent.blockType}.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class WorldsAndSwitchesE2E {

    private static final Map<String, Integer> SWORD = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
    private static final int START_LEVEL = 30;
    private static final String WORLD = "world";

    private static PlayerHandle sword(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        return player;
    }

    private static PlayerHandle book(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL)
                .give(Item.of("enchanted_book").storedEnchant("sharpness", 5).storedEnchant("unbreaking", 3))
                .give(Item.of("book"));
        return player;
    }

    /** Loads the two items into a fresh anvil; with {@code expectResult} awaits the plugin's book, else asserts none. */
    private static void load(Client client, String source, boolean expectResult, String why) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is(source), 0);
            // Window actions are server-confirmed in order, so the result of this layout has been decided here.
            anvil.moveFromInventory(item -> item.is("book"), 1);
            if (expectResult) {
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
            } else {
                assertThat(anvil.slot(2).isEmpty()).as(why).isTrue();
            }
        }
    }

    @CellTest
    void aDenylistedWorldGivesTheVanillaResult(Agent agent, Client client) {
        PlayerHandle player = sword(agent, client);
        assertThat(agent.blockType(WORLD, ANVIL)).as("the anvil is in the world named " + WORLD)
                .isEqualTo("minecraft:anvil");
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            load(client, "diamond_sword", true, null);
            try (Cfg ignored = Cfg.with(agent, Map.of("disenchantment.worlds.mode", "DENYLIST",
                    "disenchantment.worlds.list", List.of(WORLD)))) {
                load(client, "diamond_sword", false, "DENYLIST: the listed world is off (CONFIG Feature Toggle)");
            }
            assertThat(post.events()).isEmpty();
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(SWORD);
            DualAssert.level(player, client).isEqualTo(START_LEVEL);
        }
    }

    /** The shatter world list is its own: the disenchant list does not block shatter, the shatter list does. */
    @CellTest
    void aDenylistedShatterWorldBlocksOnlyShatter(Agent agent, Client client) {
        PlayerHandle player = book(agent, client);
        assertThat(agent.blockType(WORLD, ANVIL)).isEqualTo("minecraft:anvil");
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            try (Cfg ignored = Cfg.with(agent, Map.of("disenchantment.worlds.mode", "DENYLIST",
                    "disenchantment.worlds.list", List.of(WORLD)))) {
                load(client, "enchanted_book", true, null);
            }
            try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.worlds.mode", "DENYLIST",
                    "shatterment.worlds.list", List.of(WORLD)))) {
                load(client, "enchanted_book", false, "the shatter DENYLIST lists this world");
            }
            assertThat(post.events()).isEmpty();
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SWORD);
        }
    }

    /** {@code shatterment.materials} is checked against the enchanted book being shattered (CONFIG Shatterment). */
    @CellTest
    void aDenylistedShatterMaterialBlocksShatter(Agent agent, Client client) {
        PlayerHandle player = book(agent, client);
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            load(client, "enchanted_book", true, null);
            try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.materials.mode", "DENYLIST",
                    "shatterment.materials.list", List.of("ENCHANTED_BOOK")))) {
                load(client, "enchanted_book", false, "the shatter material DENYLIST lists the enchanted book");
            }
            assertThat(post.events()).isEmpty();
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SWORD);
        }
    }

    /**
     * Top-level {@code enabled: false} turns the whole plugin off (CONFIG General): no disenchant result, while a vanilla
     * combine in the same anvil still works and costs what vanilla charges.
     */
    @CellTest
    void thePluginSwitchedOffGivesVanillaResults(Agent agent, Client client) {
        PlayerHandle player = sword(agent, client);
        player.give(Item.of("iron_sword")).give(Item.of("enchanted_book").storedEnchant("sharpness", 1));
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            load(client, "diamond_sword", true, null);
            try (Cfg ignored = Cfg.with(agent, Map.of("enabled", false))) {
                load(client, "diamond_sword", false, "the plugin is off");

                try (Window anvil = client.openBlock(ANVIL)) {
                    anvil.moveFromInventory(item -> item.is("iron_sword"), 0);
                    anvil.moveFromInventory(item -> item.is("enchanted_book"), 1);
                    anvil.awaitSlot(2, item -> item.is("iron_sword")
                            && item.enchants().equals(Map.of("minecraft:sharpness", 1)));
                    anvil.click(2, Click.LEFT);
                    anvil.awaitCursor(item -> item.is("iron_sword"));
                    anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
                }
            }
            assertThat(post.events()).isEmpty();
            // Vanilla: book multiplier 1 for Sharpness times level 1, no prior work on either input = 1 level.
            DualAssert.level(player, client).isEqualTo(START_LEVEL - 1);
            DualAssert.item(player, client).inInventory(item -> item.is("iron_sword"))
                    .enchants(Map.of("minecraft:sharpness", 1));
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(SWORD);
        }
    }

    /**
     * {@code /disenchantment maintenance on} blocks operations when the result is clicked and tells the player so (FAQ
     * point 4), while a vanilla rename keeps working. Control: after {@code maintenance off} the same layout completes.
     * Command replies are best effort, so only effects are asserted; maintenance is switched off in a {@code finally}.
     */
    @CellTest
    void maintenanceBlocksOperationsButNotVanillaRenaming(Agent agent, Client client) {
        PlayerHandle player = sword(agent, client);
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            agent.command("disenchantment maintenance on");
            try {
                try (Window anvil = client.openBlock(ANVIL)) {
                    anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                    anvil.moveFromInventory(item -> item.is("book"), 1);
                    // Whether the result shows in maintenance is not documented; the refused click is.
                    Fixture.refusedClick(anvil, 2, Click.LEFT);
                    assertThat(player.state().cursor().isEmpty()).isTrue();
                    anvil.awaitCursor(ItemView::isEmpty);
                    assertThat(player.state().level()).isEqualTo(START_LEVEL);
                    assertThat(post.events()).as("no operation in maintenance").isEmpty();
                    // en.yml messages.maintenance-active.
                    client.awaitMessage(Pattern.compile("Disenchantment is currently under maintenance"));
                }
                DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(SWORD);

                try (Window anvil = client.openBlock(ANVIL)) {
                    anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                    anvil.rename("Kept");
                    anvil.awaitSlot(2, item -> item.is("diamond_sword") && "Kept".equals(item.name()));
                    anvil.click(2, Click.LEFT);
                    anvil.awaitCursor(item -> item.is("diamond_sword") && "Kept".equals(item.name()));
                    anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
                }
                // Vanilla: a rename costs 1 level plus the item's prior work penalty, which is 0 for a new item.
                DualAssert.level(player, client).isEqualTo(START_LEVEL - 1);
            } finally {
                agent.command("disenchantment maintenance off");
            }

            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                anvil.click(2, Click.LEFT);
                anvil.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            int xpCost = post.awaitOne().getInt("xpCost");
            assertThat(post.events()).hasSize(1);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - 1 - xpCost);
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).storedEnchants(SWORD);
        }
    }
}
