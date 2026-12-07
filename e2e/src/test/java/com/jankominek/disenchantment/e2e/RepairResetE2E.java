package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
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
 * {@code disenchantment.anvil.repair.reset}: with it on, the stripped item's work penalty goes back to 0; with it off
 * (the paired control) the penalty stays. Either way the item keeps its lore, which other plugins (stat trackers) use.
 * A vanilla combine gives the sword its penalty first. The agent does not report repair cost on every cell, so the
 * penalty is read from vanilla's own price afterwards: an Unbreaking III book costs 3 levels plus the sword's penalty.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class RepairResetE2E {

    private static final String RESET = "disenchantment.anvil.repair.reset";
    private static final Map<String, Integer> UNBREAKING = Map.of("minecraft:unbreaking", 3);
    // Unbreaking III from a book: 3 levels times the book multiplier of 1, before any work penalty.
    private static final int BOOK_PRICE = 3;
    private static final int LEVEL = 30;

    @CellTest
    void resetClearsTheWorkPenaltyAndKeepsTheLore(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of(RESET, true))) {
            assertThat(penaltyAfterDisenchant(agent, client)).as("work penalty after a disenchant with reset on").isZero();
        }
    }

    @CellTest
    void withoutResetTheWorkPenaltyStays(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of(RESET, false))) {
            assertThat(penaltyAfterDisenchant(agent, client)).as("work penalty after a disenchant with reset off").isEqualTo(1);
        }
    }

    /** Gives a sword a work penalty of 1, disenchants it and returns the stripped sword's penalty. */
    private static int penaltyAfterDisenchant(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(LEVEL)
                .give(Item.of("diamond_sword").enchant("sharpness", 5).lore("Kills: 7"))
                .give(Item.of("enchanted_book").storedEnchant("unbreaking", 3))
                .give(Item.of("book"));

        combineWithUnbreakingBook(player, client);
        List<String> lore = sword(player, "the combined sword", item -> item.enchants().containsKey("minecraft:unbreaking")).lore();
        assertThat(lore).as("lore before the disenchant").isNotEmpty();

        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                anvil.click(2, Click.LEFT);
                anvil.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            post.awaitOne();
        }

        ItemView stripped = sword(player, "the stripped sword", item -> item.enchants().isEmpty());
        assertThat(stripped.lore()).as("lore after the disenchant").isEqualTo(lore);

        player.level(LEVEL).give(Item.of("enchanted_book").storedEnchant("unbreaking", 3));
        DualAssert.level(player, client).isEqualTo(LEVEL);
        combineWithUnbreakingBook(player, client);
        int paid = LEVEL - player.awaitState("the second combine paid", state -> state.level() < LEVEL).level();
        return paid - BOOK_PRICE;
    }

    /** A vanilla anvil combine of the sword and an Unbreaking III book, taken into the inventory. */
    private static void combineWithUnbreakingBook(PlayerHandle player, Client client) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
            anvil.moveFromInventory(item -> item.is("enchanted_book") && item.storedEnchants().equals(UNBREAKING), 1);
            anvil.awaitSlot(2, item -> item.is("diamond_sword") && item.enchants().containsKey("minecraft:unbreaking"));
            anvil.click(2, Click.LEFT);
            anvil.awaitCursor(item -> item.is("diamond_sword"));
            anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
        }
        sword(player, "the combined sword", item -> item.enchants().containsKey("minecraft:unbreaking"));
    }

    private static ItemView sword(PlayerHandle player, String description, Predicate<ItemView> predicate) {
        Predicate<ItemView> match = item -> item.is("diamond_sword") && predicate.test(item);
        return player.awaitState(description, state -> state.inventory().values().stream().anyMatch(match))
                .inventory().values().stream().filter(match).findFirst().orElseThrow();
    }
}
