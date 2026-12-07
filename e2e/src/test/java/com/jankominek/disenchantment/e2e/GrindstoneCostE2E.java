package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.POST_GRIND_EXTRACT;
import static com.jankominek.disenchantment.e2e.Fixture.POST_GRIND_TRANSFER;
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
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.HashMap;
import java.util.Map;

/**
 * The grindstone XP cost (CONFIG "Grindstone Settings": {@code base + sum(level x multiply)}, the multiplier growing by
 * {@code multiply} per enchantment, highest level first, as for the anvil). Every expected charge is a literal computed by
 * hand for a sword with Sharpness V and Unbreaking III and asserted on the levels the player actually lost, which also
 * pins "there is no XP refund". Extract reads {@code grindstone.repair.*}, transfer reads {@code grindstone.transfer.repair.*}
 * (base 15); each is also run with the other section's base changed to prove the two are not crossed.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class GrindstoneCostE2E {

    private static final int START_LEVEL = 60;
    private static final String GRINDSTONE = "minecraft:grindstone[face=floor]";
    private static final String EXTRACT = "grindstone.repair.";
    private static final String TRANSFER = "grindstone.transfer.repair.";
    private static final Map<String, Integer> ENCHANTS = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);

    /** Defaults base 10, multiply 0.25: 10 + 5 * 0.25 + 3 * 0.5 = 12.75, rounded 13 (CONFIG Cost formula). */
    @CellTest
    void extractDefaultCharges13(Agent agent, Client client) {
        assertThat(extractCharge(agent, client, Map.of())).isEqualTo(13);
    }

    /** base 7, multiply 1: 7 + 5 * 1 + 3 * 2 = 18. */
    @CellTest
    void extractBaseSevenMultiplyOneCharges18(Agent agent, Client client) {
        assertThat(extractCharge(agent, client, Map.of(EXTRACT + "base", 7, EXTRACT + "multiply", 1.0))).isEqualTo(18);
    }

    /** base 2, multiply 2 (a different pair, so base and multiply cannot be swapped): 2 + 5 * 2 + 3 * 4 = 24. */
    @CellTest
    void extractBaseTwoMultiplyTwoCharges24(Agent agent, Client client) {
        assertThat(extractCharge(agent, client, Map.of(EXTRACT + "base", 2, EXTRACT + "multiply", 2.0))).isEqualTo(24);
    }

    /** {@code repair.cost: false} charges nothing (compare the default: 13). */
    @CellTest
    void extractCostOffChargesNothing(Agent agent, Client client) {
        assertThat(extractCharge(agent, client, Map.of(EXTRACT + "cost", false))).isZero();
    }

    /** {@code max-cost: 8} caps the 18 of base 7, multiply 1. */
    @CellTest
    void extractMaxCostCapsTheCharge(Agent agent, Client client) {
        assertThat(extractCharge(agent, client, Map.of(EXTRACT + "base", 7, EXTRACT + "multiply", 1.0, EXTRACT + "max-cost", 8)))
                .isEqualTo(8);
    }

    /** A fixed cost replaces Sharpness' term and does not advance the multiplier (CONFIG): 7 + 3 + 3 * 1 = 13. */
    @CellTest
    void extractEnchantmentCostReplacesItsTerm(Agent agent, Client client) {
        assertThat(extractCharge(agent, client, Map.of(EXTRACT + "base", 7, EXTRACT + "multiply", 1.0,
                EXTRACT + "enchantment-costs", Map.of("sharpness", 3)))).isEqualTo(13);
    }

    /** The transfer section does not price an extract: transfer base 40 leaves the default 13. */
    @CellTest
    void extractIgnoresTheTransferCost(Agent agent, Client client) {
        assertThat(extractCharge(agent, client, Map.of(TRANSFER + "base", 40))).isEqualTo(13);
    }

    /** Transfer base defaults to 15 (CONFIG Grindstone Transfer): 15 + 5 * 0.25 + 3 * 0.5 = 17.75, rounded 18. */
    @CellTest
    void transferDefaultCharges18(Agent agent, Client client) {
        assertThat(transferCharge(agent, client, Map.of())).isEqualTo(18);
    }

    /** base 2, multiply 2: 2 + 5 * 2 + 3 * 4 = 24. */
    @CellTest
    void transferBaseTwoMultiplyTwoCharges24(Agent agent, Client client) {
        assertThat(transferCharge(agent, client, Map.of(TRANSFER + "base", 2, TRANSFER + "multiply", 2.0))).isEqualTo(24);
    }

    /** {@code transfer.repair.cost: false} charges nothing (compare the default: 18). */
    @CellTest
    void transferCostOffChargesNothing(Agent agent, Client client) {
        assertThat(transferCharge(agent, client, Map.of(TRANSFER + "cost", false))).isZero();
    }

    /** {@code transfer.repair.max-cost: 8} caps the default 18. */
    @CellTest
    void transferMaxCostCapsTheCharge(Agent agent, Client client) {
        assertThat(transferCharge(agent, client, Map.of(TRANSFER + "max-cost", 8))).isEqualTo(8);
    }

    /** base 7, multiply 1, Unbreaking fixed at 10: 7 + 5 * 1 + 10 = 22 (the fixed term does not advance the multiplier). */
    @CellTest
    void transferEnchantmentCostReplacesItsTerm(Agent agent, Client client) {
        assertThat(transferCharge(agent, client, Map.of(TRANSFER + "base", 7, TRANSFER + "multiply", 1.0,
                TRANSFER + "enchantment-costs", Map.of("unbreaking", 10)))).isEqualTo(22);
    }

    /** The extract section does not price a transfer: extract base 40 leaves the default 18. */
    @CellTest
    void transferIgnoresTheExtractCost(Agent agent, Client client) {
        assertThat(transferCharge(agent, client, Map.of(EXTRACT + "base", 40))).isEqualTo(18);
    }

    /** Extracts from a Sharpness V / Unbreaking III sword with the patch applied and returns the levels it cost. */
    private static int extractCharge(Agent agent, Client client, Map<String, Object> patch) {
        PlayerHandle player = stand(agent, client).give(Item.of("book"));
        Map<String, Object> config = new HashMap<>(patch);
        config.put("grindstone.enabled", true);
        try (Cfg ignored = Cfg.with(agent, config); EventProbe post = agent.events().subscribe(POST_GRIND_EXTRACT)) {
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("book"), 1);
                grind.awaitSlot(1, item -> item.is("book"));
                grind.awaitSlot(2, item -> item.is("enchanted_book") && item.storedEnchants().equals(ENCHANTS));
                grind.click(2, Click.LEFT);
                grind.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                grind.awaitCursor(item -> item.is("enchanted_book"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            return charged(player, client, post.awaitOne().getInt("xpCost"));
        }
    }

    /** Transfers Sharpness V / Unbreaking III onto a plain iron sword with the patch applied; returns the levels it cost. */
    private static int transferCharge(Agent agent, Client client, Map<String, Object> patch) {
        PlayerHandle player = stand(agent, client).give(Item.of("iron_sword"));
        Map<String, Object> config = new HashMap<>(patch);
        config.put("grindstone.transfer.enabled", true);
        try (Cfg ignored = Cfg.with(agent, config); EventProbe post = agent.events().subscribe(POST_GRIND_TRANSFER)) {
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("iron_sword"), 1);
                grind.awaitSlot(2, item -> item.is("iron_sword") && item.enchants().equals(ENCHANTS));
                grind.click(2, Click.LEFT);
                grind.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                grind.awaitCursor(item -> item.is("iron_sword"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            return charged(player, client, post.awaitOne().getInt("xpCost"));
        }
    }

    private static PlayerHandle stand(Agent agent, Client client) {
        return Fixture.standNextTo(agent, client, GRINDSTONE).level(START_LEVEL)
                .give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3));
    }

    /**
     * The levels lost, read from the player once both oracles agree with the plugin's reported cost. The callers compare
     * it with the hand-computed literal, so an event that misreports the charge still fails there.
     */
    private static int charged(PlayerHandle player, Client client, int reported) {
        DualAssert.level(player, client).isEqualTo(START_LEVEL - reported);
        return START_LEVEL - player.state().level();
    }
}
