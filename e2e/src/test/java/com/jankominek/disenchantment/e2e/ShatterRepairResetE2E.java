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
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.HashMap;
import java.util.Map;

/**
 * {@code shatterment.anvil.repair.reset} (CONFIG.md "Repair Cost (Shatter)": reset the book's repair cost to 0 after
 * shattering): with it on, the book left in the first slot has no work penalty; with it off (the paired control) it
 * keeps the penalty it had. A vanilla book-on-book combine gives the source book a penalty of 1 first. The agent does not
 * report repair cost on every cell, so the leftover book's penalty is read from vanilla's own price when that book is
 * then combined onto a fresh sword: 2 levels for the level II enchantment plus the book's penalty.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class ShatterRepairResetE2E {

    private static final String RESET = "shatterment.anvil.repair.reset";
    private static final Map<String, Integer> SOURCE = Map.of("minecraft:sharpness", 2, "minecraft:unbreaking", 1);
    private static final Map<String, Integer> SACRIFICE = Map.of("minecraft:unbreaking", 1);
    // Vanilla: equal levels (unbreaking I + I) merge to the next level, so the combined book holds both at level II.
    private static final Map<String, Integer> COMBINED = Map.of("minecraft:sharpness", 2, "minecraft:unbreaking", 2);
    // Vanilla price of the first combine: unbreaking II at its book multiplier (uncommon 2, halved for a book sacrifice
    // = 1) is 2, plus both inputs' penalties of 0. The result's penalty is 2 * max(0, 0) + 1 = 1.
    private static final int FIRST_COMBINE_PRICE = 2;
    // Either leftover (sharpness II or unbreaking II) onto a plain sword from a book: level 2 times a book multiplier of
    // 1 (sharpness common 1 halved, min 1; unbreaking uncommon 2 halved = 1), before the work penalties (sword: 0).
    private static final int LEFTOVER_PRICE = 2;
    private static final int LEVEL = 30;

    @CellTest
    void resetClearsTheLeftoverBooksWorkPenalty(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of(RESET, true))) {
            assertThat(penaltyAfterShatter(agent, client)).as("leftover book's work penalty with reset on").isZero();
        }
    }

    @CellTest
    void withoutResetTheLeftoverBookKeepsItsWorkPenalty(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of(RESET, false))) {
            // The penalty of 1 from the vanilla combine (2 * 0 + 1), untouched by the shatter.
            assertThat(penaltyAfterShatter(agent, client)).as("leftover book's work penalty with reset off").isEqualTo(1);
        }
    }

    /** Gives a two-enchantment book a work penalty of 1, shatters it and returns the leftover book's penalty. */
    private static int penaltyAfterShatter(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(LEVEL)
                .give(Item.of("enchanted_book").storedEnchant("sharpness", 2).storedEnchant("unbreaking", 1))
                .give(Item.of("enchanted_book").storedEnchant("unbreaking", 1))
                .give(Item.of("book"))
                .give(Item.of("diamond_sword"));

        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("enchanted_book") && item.storedEnchants().equals(SOURCE), 0);
            anvil.moveFromInventory(item -> item.is("enchanted_book") && item.storedEnchants().equals(SACRIFICE), 1);
            anvil.awaitSlot(2, item -> item.is("enchanted_book") && item.storedEnchants().equals(COMBINED));
            anvil.click(2, Click.LEFT);
            anvil.awaitCursor(item -> item.is("enchanted_book") && item.storedEnchants().equals(COMBINED));
            anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
        }
        int afterCombine = player.awaitState("the vanilla combine paid", state -> state.level() < LEVEL).level();
        assertThat(LEVEL - afterCombine).as("vanilla price of the book-on-book combine").isEqualTo(FIRST_COMBINE_PRICE);

        Map<String, Integer> leftover = new HashMap<>(COMBINED);
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("enchanted_book") && item.storedEnchants().equals(COMBINED), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                Map<String, Integer> split = anvil.awaitSlot(2, item -> item.is("enchanted_book")).storedEnchants();
                assertThat(split).as("split-count 1 offers one enchantment").hasSize(1);
                assertThat(COMBINED).containsAllEntriesOf(split);
                split.keySet().forEach(leftover::remove);
                anvil.click(2, Click.LEFT);
                anvil.awaitSlot(0, item -> item.is("enchanted_book") && item.storedEnchants().equals(leftover));
                anvil.awaitCursor(item -> item.is("enchanted_book") && item.storedEnchants().equals(split));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            post.awaitOne();
        }

        player.level(LEVEL);
        DualAssert.level(player, client).isEqualTo(LEVEL);
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
            anvil.moveFromInventory(item -> item.is("enchanted_book") && item.storedEnchants().equals(leftover), 1);
            anvil.awaitSlot(2, item -> item.is("diamond_sword") && item.enchants().equals(leftover));
            anvil.click(2, Click.LEFT);
            anvil.awaitCursor(item -> item.is("diamond_sword"));
            anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
        }
        player.awaitState("the sword got the leftover enchantment", state -> state.inventory().values().stream()
                .anyMatch(item -> item.is("diamond_sword") && item.enchants().equals(leftover)));
        int paid = LEVEL - player.awaitState("the second combine paid", state -> state.level() < LEVEL).level();
        return paid - LEFTOVER_PRICE;
    }
}
