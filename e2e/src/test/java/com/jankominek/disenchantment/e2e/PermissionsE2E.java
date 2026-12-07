package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
import static com.jankominek.disenchantment.e2e.Fixture.POST_GRIND_EXTRACT;
import static com.jankominek.disenchantment.e2e.Fixture.POST_SHATTER;
import static com.jankominek.disenchantment.e2e.Fixture.STATION;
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
import java.util.Locale;
import java.util.Map;

/**
 * Permission nodes (PERMISSIONS.md). The hooks plugin gives the player a permission attachment from its
 * {@code perms.<name>} list before every event through which the player reaches the plugin; every test clears it in a
 * {@code finally}.
 *
 * <p>Denied operation nodes ({@code anvil.disenchant}, {@code anvil.shatter}, {@code grindstone.extract}): the layout is
 * first loaded with the node granted (default {@code true}) and shows the result, then the node is set to {@code false}
 * and the result click must take nothing and charge nothing (FAQ "nothing happens when I click", point 3). The paired
 * control is a fresh window with the attachment cleared, which completes once.
 *
 * <p>Bypass nodes ({@code disenchantment.bypass.world} / {@code bypass.material}, CONFIG "Restriction modes"): a world or
 * material restriction gives no result; the same layout with the bypass node granted delivers and completes.
 */
@Proofstone(plugins = {"target/support-jars/*-hooks.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class PermissionsE2E {

    private static final Map<String, Integer> SWORD = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
    private static final int START_LEVEL = 30;
    /** The default world of a Proofstone fixture (Agent.blockType Javadoc); asserted in each world test. */
    private static final String WORLD = "world";

    private static void perms(Agent agent, Client client, List<String> nodes) {
        agent.plugin("DisenchantmentE2eHooks").patchConfig("perms." + client.name().toLowerCase(Locale.ROOT), nodes);
    }

    private static PlayerHandle swordAndBook(PlayerHandle player) {
        return player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
    }

    /** Asserts the server oracle after a refused result click: no cursor item, no level spent, no Post event. */
    private static void assertNothingTaken(PlayerHandle player, Window window, EventProbe post) {
        assertThat(player.state().cursor().isEmpty()).as("server cursor after the refused click").isTrue();
        window.awaitCursor(ItemView::isEmpty);
        assertThat(player.state().level()).as("level after the refused click").isEqualTo(START_LEVEL);
        assertThat(post.events()).as("no Post event for a refused click").isEmpty();
    }

    /** Loads sword and book, takes the enchanted book and stores it in the inventory. */
    private static void disenchantAndTake(Client client) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
            anvil.moveFromInventory(item -> item.is("book"), 1);
            anvil.awaitSlot(2, item -> item.is("enchanted_book"));
            anvil.click(2, Click.LEFT);
            anvil.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
            anvil.awaitCursor(item -> item.is("enchanted_book"));
            anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
        }
    }

    private static void assertDisenchanted(Client client, PlayerHandle player, EventProbe post) {
        int xpCost = post.awaitOne().getInt("xpCost");
        assertThat(post.events()).as("one completed operation").hasSize(1);
        DualAssert.level(player, client).isEqualTo(START_LEVEL - xpCost);
        DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SWORD);
        DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(Map.of());
    }

    @CellTest
    void aDeniedDisenchantNodeRefusesTheTake(Agent agent, Client client) {
        PlayerHandle player = swordAndBook(Fixture.standNextToAnAnvil(agent, client));
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));

                perms(agent, client, List.of("disenchantment.anvil.disenchant=false"));
                Fixture.refusedClick(anvil, 2, Click.LEFT);
                assertNothingTaken(player, anvil, post);
                assertThat(anvil.slot(0).enchants()).as("source keeps its enchantments").isEqualTo(SWORD);
            }
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(SWORD);
            assertThat(player.state().inventory().values()).noneMatch(item -> item.is("enchanted_book"));

            perms(agent, client, List.of());
            disenchantAndTake(client);
            assertDisenchanted(client, player, post);
        } finally {
            perms(agent, client, List.of());
        }
    }

    @CellTest
    void aDeniedShatterNodeRefusesTheTake(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL)
                .give(Item.of("enchanted_book").storedEnchant("sharpness", 5).storedEnchant("unbreaking", 3))
                .give(Item.of("book"));
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));

                perms(agent, client, List.of("disenchantment.anvil.shatter=false"));
                Fixture.refusedClick(anvil, 2, Click.LEFT);
                assertNothingTaken(player, anvil, post);
                assertThat(anvil.slot(0).storedEnchants()).as("the source book keeps both").isEqualTo(SWORD);
            }
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SWORD);

            perms(agent, client, List.of());
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                anvil.click(2, Click.LEFT);
                anvil.awaitSlot(0, item -> item.is("enchanted_book") && item.storedEnchants().size() == 1);
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            int xpCost = post.awaitOne().getInt("xpCost");
            assertThat(post.events()).hasSize(1);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - xpCost);
        } finally {
            perms(agent, client, List.of());
        }
    }

    @CellTest
    void aDeniedGrindstoneExtractNodeRefusesTheTake(Agent agent, Client client) {
        PlayerHandle player = swordAndBook(Fixture.standNextTo(agent, client, "minecraft:grindstone[face=floor]"));
        try (Cfg ignored = Cfg.with(agent, Map.of("grindstone.enabled", true));
             EventProbe post = agent.events().subscribe(POST_GRIND_EXTRACT)) {
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("book"), 1);
                grind.awaitSlot(2, item -> item.is("enchanted_book"));

                perms(agent, client, List.of("disenchantment.grindstone.extract=false"));
                Fixture.refusedClick(grind, 2, Click.LEFT);
                assertNothingTaken(player, grind, post);
                assertThat(grind.slot(0).enchants()).as("source keeps its enchantments").isEqualTo(SWORD);
            }
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(SWORD);
            DualAssert.item(player, client).inInventory(item -> item.is("book")).amount(1);

            perms(agent, client, List.of());
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("book"), 1);
                grind.awaitSlot(2, item -> item.is("enchanted_book"));
                grind.click(2, Click.LEFT);
                grind.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                grind.awaitCursor(item -> item.is("enchanted_book"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            assertDisenchanted(client, player, post);
        } finally {
            perms(agent, client, List.of());
        }
    }

    @CellTest
    void theWorldBypassNodeOverridesAWorldDenylist(Agent agent, Client client) {
        PlayerHandle player = swordAndBook(Fixture.standNextToAnAnvil(agent, client));
        assertThat(agent.blockType(WORLD, ANVIL)).as("the anvil the player uses is in the world named " + WORLD)
                .isEqualTo("minecraft:anvil");
        try (Cfg ignored = Cfg.with(agent, Map.of("disenchantment.worlds.mode", "DENYLIST",
                "disenchantment.worlds.list", List.of(WORLD)));
             EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            assertNoResult(client, "the listed world gives the vanilla result");

            perms(agent, client, List.of("disenchantment.bypass.world=true"));
            disenchantAndTake(client);
            assertDisenchanted(client, player, post);
        } finally {
            perms(agent, client, List.of());
        }
    }

    @CellTest
    void theMaterialBypassNodeOverridesAMaterialDenylist(Agent agent, Client client) {
        PlayerHandle player = swordAndBook(Fixture.standNextToAnAnvil(agent, client));
        try (Cfg ignored = Cfg.with(agent, Map.of("disenchantment.materials.mode", "DENYLIST",
                "disenchantment.materials.list", List.of("DIAMOND_SWORD")));
             EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            assertNoResult(client, "the listed material gives the vanilla result");

            perms(agent, client, List.of("disenchantment.bypass.material=true"));
            disenchantAndTake(client);
            assertDisenchanted(client, player, post);
        } finally {
            perms(agent, client, List.of());
        }
    }

    private static void assertNoResult(Client client, String why) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
            // Window actions are server-confirmed in order, so the result of this layout has been decided here.
            anvil.moveFromInventory(item -> item.is("book"), 1);
            assertThat(anvil.slot(2).isEmpty()).as(why).isTrue();
        }
    }
}
