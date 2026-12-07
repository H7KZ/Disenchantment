package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
import static com.jankominek.disenchantment.e2e.Fixture.POST_GRIND_EXTRACT;
import static com.jankominek.disenchantment.e2e.Fixture.STATION;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.CellTest;
import io.github.h7kz.proofstone.api.Click;
import io.github.h7kz.proofstone.api.Client;
import io.github.h7kz.proofstone.api.DualAssert;
import io.github.h7kz.proofstone.api.EventProbe;
import io.github.h7kz.proofstone.api.Item;
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.PluginHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cost discounts: without LuckPerms, a {@code disenchantment.discount.N} permission lowers the XP cost by N percent
 * (config.yml comment on {@code cost-multiplier}; PERMISSIONS.md says discounts apply to the grindstone too). The node is
 * granted through the hooks plugin's permission switch. The cost is a flat 20 levels (base 20, multiply 0) so that
 * discount 50 gives exactly 10 whatever the rounding. Each discount test has a paired control without the node.
 */
@Proofstone(plugins = {"target/support-jars/*-hooks.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class DiscountE2E {

    private static final int START_LEVEL = 30;
    // CONFIG.md Repair Cost calculator: base N, multiply 0 is a flat N levels whatever the enchantments.
    private static final int FLAT_COST = 20;
    // config.yml cost-multiplier comment: discount.50 is 50 percent off, 20 * 0.5 = 10 (no rounding involved).
    private static final int DISCOUNTED_COST = 10;
    private static final String NODE = "disenchantment.discount.50";
    private static final String GRINDSTONE = "minecraft:grindstone[face=floor]";

    private static String permsPath(Client client) {
        return "perms." + client.name().toLowerCase(Locale.ROOT);
    }

    /** Disenchants a two-enchantment sword and returns the levels paid, read from the server and the client. */
    private static int anvilCost(Agent agent, Client client, boolean discounted) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        PluginHandle hooks = agent.plugin("DisenchantmentE2eHooks");
        hooks.patchConfig(permsPath(client), discounted ? List.of(NODE + "=true") : List.of());
        try (Cfg ignored = Cfg.with(agent, Map.of("disenchantment.anvil.repair.base", FLAT_COST,
                "disenchantment.anvil.repair.multiply", 0.0));
             EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            int eventCost = post.awaitOne().getInt("xpCost");
            int paid = START_LEVEL - player.awaitState("the disenchant paid", state -> state.level() < START_LEVEL).level();
            DualAssert.level(player, client).isEqualTo(START_LEVEL - paid);
            assertThat(eventCost).as("PostDisenchantEvent xpCost agrees with the levels paid").isEqualTo(paid);
            return paid;
        } finally {
            hooks.patchConfig(permsPath(client), List.of());
        }
    }

    @CellTest
    void discountNodeHalvesTheAnvilCost(Agent agent, Client client) {
        assertThat(anvilCost(agent, client, true)).as("levels paid with " + NODE).isEqualTo(DISCOUNTED_COST);
    }

    /** Paired control: without the node the same disenchant pays the full flat cost. */
    @CellTest
    void withoutADiscountNodeTheAnvilCostIsFull(Agent agent, Client client) {
        assertThat(anvilCost(agent, client, false)).as("levels paid without a discount node").isEqualTo(FLAT_COST);
    }

    /** Grindstone extract of a two-enchantment sword; returns the levels paid. */
    private static int grindstoneCost(Agent agent, Client client, boolean discounted) {
        PlayerHandle player = Fixture.standNextTo(agent, client, GRINDSTONE);
        player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        PluginHandle hooks = agent.plugin("DisenchantmentE2eHooks");
        hooks.patchConfig(permsPath(client), discounted ? List.of(NODE + "=true") : List.of());
        try (Cfg ignored = Cfg.with(agent, Map.of("grindstone.enabled", true, "grindstone.repair.base", FLAT_COST,
                "grindstone.repair.multiply", 0.0));
             EventProbe post = agent.events().subscribe(POST_GRIND_EXTRACT)) {
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("book"), 1);
                grind.awaitSlot(2, item -> item.is("enchanted_book"));
                grind.click(2, Click.LEFT);
                grind.awaitCursor(item -> item.is("enchanted_book"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            int eventCost = post.awaitOne().getInt("xpCost");
            int paid = START_LEVEL - player.awaitState("the extract paid", state -> state.level() < START_LEVEL).level();
            DualAssert.level(player, client).isEqualTo(START_LEVEL - paid);
            assertThat(eventCost).as("PostGrindstoneExtractEvent xpCost agrees with the levels paid").isEqualTo(paid);
            return paid;
        } finally {
            hooks.patchConfig(permsPath(client), List.of());
        }
    }

    /** PERMISSIONS.md Grindstone: "cost discounts apply to these operations too". */
    @CellTest
    void discountNodeHalvesTheGrindstoneCost(Agent agent, Client client) {
        assertThat(grindstoneCost(agent, client, true)).as("levels paid with " + NODE).isEqualTo(DISCOUNTED_COST);
    }

    /** Paired control: without the node the same extract pays the full flat cost. */
    @CellTest
    void withoutADiscountNodeTheGrindstoneCostIsFull(Agent agent, Client client) {
        assertThat(grindstoneCost(agent, client, false)).as("levels paid without a discount node").isEqualTo(FLAT_COST);
    }
}
