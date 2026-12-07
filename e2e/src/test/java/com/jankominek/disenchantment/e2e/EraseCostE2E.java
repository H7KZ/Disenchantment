package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_ERASE;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The erase XP cost ({@code erase.anvil.repair.*}, CONFIG "Erase Mode" pointing at "Repair Cost"): levels charged for
 * erasing a sharpness 5 / unbreaking 3 sword are compared with hand-computed literals of the documented formula (base,
 * then level times a multiplier that grows by {@code multiply} per enchantment, highest level first). The default test
 * is the paired control for every switch: cost off, max-cost, a per-enchantment override, the 40-level "Too Expensive!"
 * limit with and without {@code bypass-too-expensive}, and creative mode (no levels, catalyst still used up).
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class EraseCostE2E {

    private static final int START_LEVEL = 60;
    private static final String REPAIR = "erase.anvil.repair.";
    private static final Map<String, Integer> ENCHANTS = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);

    private static Map<String, Object> erase(Object... extra) {
        // Nether star: exists on 1.18.2 and repairs nothing, so vanilla offers nothing for it (see EraseModeE2E).
        Map<String, Object> patch = new HashMap<>(Map.of("erase.enabled", true, "erase.catalysts", List.of("NETHER_STAR")));
        for (int i = 0; i < extra.length; i += 2) {
            patch.put((String) extra[i], extra[i + 1]);
        }
        return patch;
    }

    private static PlayerHandle stand(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL)
                .give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("nether_star").amount(2));
        DualAssert.level(player, client).isEqualTo(START_LEVEL);
        return player;
    }

    /** Erases the sword with one nether star, asserts the delivery and one star used, and returns the levels charged. */
    private static int eraseAndReturnLevelsPaid(Agent agent, Client client, PlayerHandle player) {
        try (EventProbe post = agent.events().subscribe(POST_ERASE)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("nether_star"), 1);
                anvil.awaitSlot(2, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("diamond_sword"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            post.awaitOne();
            assertThat(post.events()).as("one erase fires one PostEraseEvent").hasSize(1);
        }
        DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).amount(1).enchants(Map.of());
        // CONFIG "Erase Mode": consume-catalyst (default true) uses up one catalyst per erase.
        DualAssert.item(player, client).inInventory(item -> item.is("nether_star")).amount(1);
        return START_LEVEL - player.state().level();
    }

    /** CONFIG "Repair Cost" with the defaults base 10, multiply 0.25: 10 + 5 * 0.25 + 3 * 0.5 = 12.75, rounded 13. */
    @CellTest
    void theDefaultFormulaCharges13(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase())) {
            PlayerHandle player = stand(agent, client);
            assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isEqualTo(13);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - 13);
        }
    }

    /** CONFIG "Repair Cost": 7 + 5 * 1.0 + 3 * 2.0 = 18 (integer terms, so no rounding question). */
    @CellTest
    void baseSevenMultiplyOneCharges18(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "base", 7, REPAIR + "multiply", 1.0))) {
            PlayerHandle player = stand(agent, client);
            assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isEqualTo(18);
        }
    }

    /** CONFIG "Repair Cost": 3 + 5 * 2.0 + 3 * 4.0 = 25; a second pair so base and multiply cannot be swapped. */
    @CellTest
    void baseThreeMultiplyTwoCharges25(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "base", 3, REPAIR + "multiply", 2.0))) {
            PlayerHandle player = stand(agent, client);
            assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isEqualTo(25);
        }
    }

    /** CONFIG "Repair Cost": cost false is free (compare the default: 13). */
    @CellTest
    void costOffChargesNothing(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "cost", false))) {
            PlayerHandle player = stand(agent, client);
            assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isZero();
            DualAssert.level(player, client).isEqualTo(START_LEVEL);
        }
    }

    /** CONFIG "Erase Mode" max-cost caps the formula: 18 uncapped with base 7 and multiply 1 (see above), capped at 8. */
    @CellTest
    void maxCostCapsTheCharge(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "base", 7, REPAIR + "multiply", 1.0, REPAIR + "max-cost", 8))) {
            PlayerHandle player = stand(agent, client);
            assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isEqualTo(8);
        }
    }

    /**
     * CONFIG "Repair Cost" overrides: the sharpness term becomes a flat 2 and the multiplier is not advanced for it, so
     * unbreaking still gets 1.0: 7 + 2 + 3 * 1.0 = 12 (18 without the override).
     */
    @CellTest
    void perEnchantmentOverrideReplacesItsTerm(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "base", 7, REPAIR + "multiply", 1.0,
                REPAIR + "enchantment-costs", Map.of("sharpness", 2)))) {
            PlayerHandle player = stand(agent, client);
            assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isEqualTo(12);
        }
    }

    /**
     * CONFIG "Erase Mode" bypass-too-expensive off: an erase costing 40+ levels is refused in survival like vanilla's "Too
     * Expensive!" (base 40, multiply 0 gives exactly 40). The player has 60 levels, so only the limit can refuse it.
     * The result click is sent whatever the client shows, so an offered-and-takeable result would show in the oracle.
     */
    @CellTest
    void fortyLevelsAreRefusedWithoutTheBypass(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "base", 40, REPAIR + "multiply", 0.0,
                "erase.anvil.bypass-too-expensive", false))) {
            PlayerHandle player = stand(agent, client);
            try (EventProbe post = agent.events().subscribe(POST_ERASE)) {
                try (Window anvil = client.openBlock(ANVIL)) {
                    anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                    anvil.moveFromInventory(item -> item.is("nether_star"), 1);
                    Fixture.refusedClick(anvil, 2, Click.LEFT);
                    assertThat(player.state().cursor().isEmpty()).as("server cursor after the refused click").isTrue();
                    anvil.awaitCursor(ItemView::isEmpty);
                    assertThat(player.state().level()).as("level after the refused click").isEqualTo(START_LEVEL);
                    assertThat(anvil.slot(0).enchants()).as("source keeps its enchantments").isEqualTo(ENCHANTS);
                }
                assertThat(post.events()).as("no erase happened").isEmpty();
            }
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(ENCHANTS);
            DualAssert.item(player, client).inInventory(item -> item.is("nether_star")).amount(2);
            DualAssert.level(player, client).isEqualTo(START_LEVEL);
        }
    }

    /** Boundary control: 39 levels (base 39, multiply 0) are under the vanilla limit and charged in full without the bypass. */
    @CellTest
    void thirtyNineLevelsAreChargedWithoutTheBypass(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "base", 39, REPAIR + "multiply", 0.0,
                "erase.anvil.bypass-too-expensive", false))) {
            PlayerHandle player = stand(agent, client);
            assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isEqualTo(39);
        }
    }

    /** Paired control: with the bypass on the same 40-level erase is delivered and the real cost of 40 is charged (FAQ). */
    @CellTest
    void fortyLevelsAreChargedWithTheBypass(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "base", 40, REPAIR + "multiply", 0.0,
                "erase.anvil.bypass-too-expensive", true))) {
            PlayerHandle player = stand(agent, client);
            assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isEqualTo(40);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - 40);
        }
    }

    /**
     * FAQ "Creative mode": creative players pay no levels (survival pays 13, see the default test). CONFIG "Erase Mode":
     * consume-catalyst uses up one catalyst for creative players too.
     */
    @CellTest
    void creativePaysNoLevelsButUsesUpTheCatalyst(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase())) {
            PlayerHandle player = stand(agent, client);
            try {
                creative(agent, client, player);
                assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isZero();
                DualAssert.level(player, client).isEqualTo(START_LEVEL);
            } finally {
                agent.command("gamemode survival " + client.name());
            }
        }
    }

    /** CONFIG "Erase Mode": the 40-level refusal is "not creative", so the refused layout above is delivered, for free. */
    @CellTest
    void creativeIsNotRefusedAtFortyLevels(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(REPAIR + "base", 40, REPAIR + "multiply", 0.0,
                "erase.anvil.bypass-too-expensive", false))) {
            PlayerHandle player = stand(agent, client);
            try {
                creative(agent, client, player);
                assertThat(eraseAndReturnLevelsPaid(agent, client, player)).isZero();
            } finally {
                agent.command("gamemode survival " + client.name());
            }
        }
    }

    private static void creative(Agent agent, Client client, PlayerHandle player) {
        agent.command("gamemode creative " + client.name());
        player.awaitState("creative mode", state -> "creative".equalsIgnoreCase(state.gamemode()));
    }
}
