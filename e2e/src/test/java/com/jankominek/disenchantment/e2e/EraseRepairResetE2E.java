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
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * {@code erase.anvil.repair.reset} (CONFIG "Erase Mode"): with it on, the erased item's anvil work penalty goes back to
 * 0; with it off (the paired control) the penalty stays. A vanilla combine gives the sword a penalty of 1 first. The agent
 * does not report repair cost on every cell, so the penalty is read from vanilla's own price afterwards: an Unbreaking III
 * book costs 3 levels plus the sword's penalty. The erased sword keeps its lore either way (CONFIG "Erase Mode": name,
 * lore, durability and custom data kept).
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class EraseRepairResetE2E {

    private static final String RESET = "erase.anvil.repair.reset";
    private static final Map<String, Integer> UNBREAKING = Map.of("minecraft:unbreaking", 3);
    // Vanilla: Unbreaking III from a book is 3 levels times the book multiplier of 1, before any work penalty.
    private static final int BOOK_PRICE = 3;
    private static final int LEVEL = 30;

    private static Map<String, Object> eraseWithReset(boolean reset) {
        // Nether star: exists on 1.18.2 and repairs nothing, so vanilla offers nothing for it (see EraseModeE2E).
        return Map.of("erase.enabled", true, "erase.catalysts", List.of("NETHER_STAR"), RESET, reset);
    }

    @CellTest
    void resetClearsTheWorkPenaltyOnErase(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, eraseWithReset(true))) {
            // CONFIG "Erase Mode": reset sets the anvil repair penalty to 0.
            assertThat(penaltyAfterErase(agent, client)).as("work penalty after an erase with reset on").isZero();
        }
    }

    /** Paired control: the same layout with reset off keeps the penalty of 1 from the first combine. */
    @CellTest
    void withoutResetTheWorkPenaltyStays(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, eraseWithReset(false))) {
            // Vanilla: a combine of two penalty-0 inputs leaves 2 * max(0, 0) + 1 = 1.
            assertThat(penaltyAfterErase(agent, client)).as("work penalty after an erase with reset off").isEqualTo(1);
        }
    }

    /** Gives a sword a work penalty of 1, erases it and returns the erased sword's penalty. */
    private static int penaltyAfterErase(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(LEVEL)
                .give(Item.of("diamond_sword").enchant("sharpness", 5).lore("Kills: 7"))
                .give(Item.of("enchanted_book").storedEnchant("unbreaking", 3))
                .give(Item.of("nether_star"));

        combineWithUnbreakingBook(client);
        List<String> lore = sword(player, "the combined sword", item -> item.enchants().containsKey("minecraft:unbreaking")).lore();
        assertThat(lore).as("lore before the erase").isNotEmpty();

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
        }

        ItemView erased = sword(player, "the erased sword", item -> item.enchants().isEmpty());
        assertThat(erased.lore()).as("lore after the erase").isEqualTo(lore);

        player.level(LEVEL).give(Item.of("enchanted_book").storedEnchant("unbreaking", 3));
        DualAssert.level(player, client).isEqualTo(LEVEL);
        combineWithUnbreakingBook(client);
        int paid = LEVEL - player.awaitState("the second combine paid", state -> state.level() < LEVEL).level();
        return paid - BOOK_PRICE;
    }

    /** A vanilla anvil combine of the sword and an Unbreaking III book, taken into the inventory. */
    private static void combineWithUnbreakingBook(Client client) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
            anvil.moveFromInventory(item -> item.is("enchanted_book") && item.storedEnchants().equals(UNBREAKING), 1);
            anvil.awaitSlot(2, item -> item.is("diamond_sword") && item.enchants().containsKey("minecraft:unbreaking"));
            anvil.click(2, Click.LEFT);
            anvil.awaitCursor(item -> item.is("diamond_sword"));
            anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
        }
    }

    private static ItemView sword(PlayerHandle player, String description, Predicate<ItemView> predicate) {
        Predicate<ItemView> match = item -> item.is("diamond_sword") && predicate.test(item);
        return player.awaitState(description, state -> state.inventory().values().stream().anyMatch(match))
                .inventory().values().stream().filter(match).findFirst().orElseThrow();
    }
}
