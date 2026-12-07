package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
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
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * The shatter XP cost switches of CONFIG.md "Repair Cost (Shatter)" ("the cost formula is identical to the disenchantment
 * formula"): the formula itself, {@code cost: false}, {@code max-cost}, per-enchantment {@code enchantment-costs}, and
 * {@code bypass-too-expensive} with a 40-level cost (FAQ "nothing happens when I click"). The source book holds three
 * enchantments at the same level 3, so the randomly chosen split prices the same whichever one is picked; the override
 * test reads the chosen key off the offered book. Every charge is checked against a hand-computed literal on the
 * server's XP and on the Post event.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class ShatterCostE2E {

    private static final String REPAIR = "shatterment.anvil.repair.";
    private static final String BYPASS = "shatterment.anvil.bypass-too-expensive";
    private static final Map<String, Integer> SOURCE =
            Map.of("minecraft:sharpness", 3, "minecraft:unbreaking", 3, "minecraft:looting", 3);
    private static final int START_LEVEL = 30;

    private static PlayerHandle withSourceBook(Agent agent, Client client, int level) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(level)
                .give(Item.of("enchanted_book").storedEnchant("sharpness", 3).storedEnchant("unbreaking", 3)
                        .storedEnchant("looting", 3))
                .give(Item.of("book"));
        return player;
    }

    /**
     * Shatters the source book and asserts the levels charged (server XP and Post event) equal {@code expected} of the
     * split-off enchantments.
     */
    private static void shatterCharges(Agent agent, Client client, ToIntFunction<Map<String, Integer>> expected) {
        PlayerHandle player = withSourceBook(agent, client, START_LEVEL);
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            Map<String, Integer> split;
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                split = anvil.awaitSlot(2, item -> item.is("enchanted_book")).storedEnchants();
                assertThat(split).as("split-count 1 offers one enchantment").hasSize(1);
                assertThat(SOURCE).containsAllEntriesOf(split);
                anvil.click(2, Click.LEFT);
                anvil.awaitSlot(0, item -> item.is("enchanted_book") && item.storedEnchants().size() == 2);
                anvil.awaitCursor(item -> item.is("enchanted_book") && item.storedEnchants().equals(split));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            int cost = expected.applyAsInt(split);
            assertThat(post.awaitOne().getInt("xpCost")).as("PostShatterEvent xpCost for " + split).isEqualTo(cost);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - cost);
        }
    }

    /** Defaults base 10, multiply 0.25 (CONFIG.md "Repair Cost"): 10 + 3 * 0.25 = 10.75, rounded to 11. */
    @CellTest
    void theDefaultFormulaCharges11(Agent agent, Client client) {
        shatterCharges(agent, client, split -> 11);
    }

    /** base 7, multiply 1.0: 7 + 3 * 1.0 = 10 (the reference for the switches below). */
    @CellTest
    void baseSevenMultiplyOneCharges10(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of(REPAIR + "base", 7, REPAIR + "multiply", 1.0))) {
            shatterCharges(agent, client, split -> 10);
        }
    }

    /** {@code cost: false} makes shattering free ("Enable XP cost for shattering"); 10 with it on (test above). */
    @CellTest
    void costOffChargesNothing(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of(REPAIR + "base", 7, REPAIR + "multiply", 1.0, REPAIR + "cost", false))) {
            shatterCharges(agent, client, split -> 0);
        }
    }

    /** {@code max-cost} caps the formula: 10 uncapped (base 7, multiply 1.0), capped to 6. */
    @CellTest
    void maxCostCapsTheCharge(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of(REPAIR + "base", 7, REPAIR + "multiply", 1.0, REPAIR + "max-cost", 6))) {
            shatterCharges(agent, client, split -> 6);
        }
    }

    /**
     * An {@code enchantment-costs} override is a flat amount in place of the split enchantment's formula term
     * (CONFIG.md "Repair Cost", per-enchantment overrides): 7 + the override, so 9, 11 or 13, never the formula's 10.
     */
    @CellTest
    void perEnchantmentOverrideReplacesTheSplitEnchantmentsTerm(Agent agent, Client client) {
        Map<String, Integer> overrides = Map.of("sharpness", 2, "unbreaking", 4, "looting", 6);
        Map<String, Integer> byKey = new HashMap<>();
        overrides.forEach((key, value) -> byKey.put("minecraft:" + key, value));
        try (Cfg ignored = Cfg.with(agent, Map.of(REPAIR + "base", 7, REPAIR + "multiply", 1.0,
                REPAIR + "enchantment-costs", overrides))) {
            shatterCharges(agent, client, split -> 7 + byKey.get(split.keySet().iterator().next()));
        }
    }

    /**
     * A 40-level shatter (base 40, multiply 0: "flat cost", CONFIG.md cost calculator). Without the bypass it is refused
     * like vanilla's "Too Expensive!" (FAQ "nothing happens when I click"): nothing taken, nothing charged, no Post event.
     * Paired control in the same test: with the bypass the same layout delivers and charges the real 40 levels.
     */
    @CellTest
    void fortyLevelsAreRefusedWithoutTheBypassAndChargedWithIt(Agent agent, Client client) {
        int start = 45;
        PlayerHandle player = withSourceBook(agent, client, start);
        Map<String, Object> flatForty = Map.of(REPAIR + "base", 40, REPAIR + "multiply", 0.0);
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            Map<String, Object> off = new HashMap<>(flatForty);
            off.put(BYPASS, false);
            try (Cfg ignored = Cfg.with(agent, off); Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                // The docs do not say whether the result is shown, so the take is attempted either way.
                Fixture.refusedClick(anvil, 2, Click.LEFT);
                assertThat(player.state().cursor().isEmpty()).as("server cursor after the refused take").isTrue();
                anvil.awaitCursor(ItemView::isEmpty);
            }
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SOURCE);
            DualAssert.item(player, client).inInventory(item -> item.is("book")).amount(1);
            DualAssert.level(player, client).isEqualTo(start);
            assertThat(post.events()).as("a refused shatter fires no Post event").isEmpty();

            Map<String, Object> on = new HashMap<>(flatForty);
            on.put(BYPASS, true);
            try (Cfg ignored = Cfg.with(agent, on)) {
                try (Window anvil = client.openBlock(ANVIL)) {
                    anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
                    anvil.moveFromInventory(item -> item.is("book"), 1);
                    Map<String, Integer> split = anvil.awaitSlot(2, item -> item.is("enchanted_book")).storedEnchants();
                    anvil.click(2, Click.LEFT);
                    anvil.awaitCursor(item -> item.is("enchanted_book") && item.storedEnchants().equals(split));
                    anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
                }
                // 40 + 3 * 0 = 40, the real cost (FAQ: with the bypass the real cost is charged, not the shown 1).
                assertThat(post.awaitOne().getInt("xpCost")).isEqualTo(40);
                DualAssert.level(player, client).isEqualTo(start - 40);
            }
        }
    }
}
