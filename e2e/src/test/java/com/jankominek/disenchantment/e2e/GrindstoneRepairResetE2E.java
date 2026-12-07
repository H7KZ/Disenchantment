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
import io.github.h7kz.proofstone.api.ItemView;
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.Map;
import java.util.function.Predicate;

/**
 * {@code grindstone.repair.reset} (extract) and {@code grindstone.transfer.repair.reset} (transfer, both items): with the
 * switch on the work penalty goes back to 0, with it off (the paired controls) it stays at 1. A vanilla anvil combine
 * gives each item its penalty of 1 first. The agent does not report repair cost on every cell, so the penalty is read
 * afterwards from vanilla's own anvil price: a fresh book's enchantment price plus the item's penalty. The one station
 * block is switched between anvil and grindstone with {@code setblock}; a fresh anvil is set before every combine so the
 * vanilla anvil damage roll can never break it mid-test.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class GrindstoneRepairResetE2E {

    private static final String EXTRACT_RESET = "grindstone.repair.reset";
    private static final String TRANSFER_RESET = "grindstone.transfer.repair.reset";
    private static final String GRINDSTONE = "minecraft:grindstone[face=floor]";
    private static final String ANVIL = "minecraft:anvil";
    private static final Map<String, Integer> UNBREAKING = Map.of("minecraft:unbreaking", 3);
    private static final Map<String, Integer> SHARPNESS_ONE = Map.of("minecraft:sharpness", 1);
    private static final Map<String, Integer> MENDING = Map.of("minecraft:mending", 1);
    // Vanilla: Unbreaking (uncommon) costs 1 per level from a book, so Unbreaking III is 3 before penalties.
    private static final int UNBREAKING_PRICE = 3;
    // Vanilla: Mending (rare) costs 2 per level from a book, so Mending I is 2 before penalties.
    private static final int MENDING_PRICE = 2;
    private static final int LEVEL = 30;

    @CellTest
    void extractResetClearsTheItemsWorkPenalty(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("grindstone.enabled", true, EXTRACT_RESET, true))) {
            assertThat(penaltyAfterExtract(agent, client)).as("work penalty after an extract with reset on").isZero();
        }
    }

    /** Paired control: vanilla penalty after one combine is 2*0+1 = 1, and with reset off the extract keeps it. */
    @CellTest
    void extractWithoutResetKeepsTheWorkPenalty(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("grindstone.enabled", true, EXTRACT_RESET, false))) {
            assertThat(penaltyAfterExtract(agent, client)).as("work penalty after an extract with reset off").isEqualTo(1);
        }
    }

    /** CONFIG Grindstone Transfer: {@code transfer.repair.reset} "resets the repair cost of both items". */
    @CellTest
    void transferResetClearsBothItemsWorkPenalty(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("grindstone.transfer.enabled", true, TRANSFER_RESET, true))) {
            Penalties after = penaltiesAfterTransfer(agent, client);
            assertThat(after.source()).as("source penalty after a transfer with reset on").isZero();
            assertThat(after.target()).as("target penalty after a transfer with reset on").isZero();
        }
    }

    /** Paired control: with reset off both items keep the vanilla penalty of 1 from their one combine. */
    @CellTest
    void transferWithoutResetKeepsBothItemsWorkPenalty(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("grindstone.transfer.enabled", true, TRANSFER_RESET, false))) {
            Penalties after = penaltiesAfterTransfer(agent, client);
            assertThat(after.source()).as("source penalty after a transfer with reset off").isEqualTo(1);
            assertThat(after.target()).as("target penalty after a transfer with reset off").isEqualTo(1);
        }
    }

    /** The two switches are separate keys: the extract switch on does not reset a transfer (penalties stay 1). */
    @CellTest
    void theExtractResetSwitchDoesNotResetATransfer(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("grindstone.transfer.enabled", true, EXTRACT_RESET, true, TRANSFER_RESET, false))) {
            Penalties after = penaltiesAfterTransfer(agent, client);
            assertThat(after.source()).as("source penalty, only the extract switch on").isEqualTo(1);
            assertThat(after.target()).as("target penalty, only the extract switch on").isEqualTo(1);
        }
    }

    private record Penalties(int source, int target) {
    }

    /** Gives a sword a work penalty of 1, extracts its enchantments at the grindstone and returns the sword's penalty. */
    private static int penaltyAfterExtract(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextTo(agent, client, ANVIL);
        player.level(LEVEL)
                .give(Item.of("diamond_sword").enchant("sharpness", 5))
                .give(Item.of("enchanted_book").storedEnchant("unbreaking", 3))
                .give(Item.of("book"));
        combine(agent, player, client, "diamond_sword", UNBREAKING, "minecraft:unbreaking");

        station(agent, GRINDSTONE);
        try (EventProbe post = agent.events().subscribe(POST_GRIND_EXTRACT)) {
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("book"), 1);
                grind.awaitSlot(1, item -> item.is("book"));
                grind.awaitSlot(2, item -> item.is("enchanted_book"));
                grind.click(2, Click.LEFT);
                grind.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                grind.awaitCursor(item -> item.is("enchanted_book"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            post.awaitOne();
        }
        find(player, "the stripped sword", item -> item.is("diamond_sword") && item.enchants().isEmpty());

        player.give(Item.of("enchanted_book").storedEnchant("unbreaking", 3));
        return measure(agent, player, client, "diamond_sword", UNBREAKING, "minecraft:unbreaking") - UNBREAKING_PRICE;
    }

    /**
     * Gives a diamond sword (source) and an iron sword (target) a work penalty of 1 each, transfers at the grindstone and
     * returns both penalties. The source is measured with Unbreaking III (it ends with no enchantments), the target with
     * Mending I (it ends with Sharpness V and Unbreaking III, so a book of either would only re-apply a level it has).
     */
    private static Penalties penaltiesAfterTransfer(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextTo(agent, client, ANVIL);
        player.level(LEVEL)
                .give(Item.of("diamond_sword").enchant("sharpness", 5))
                .give(Item.of("iron_sword"))
                .give(Item.of("enchanted_book").storedEnchant("unbreaking", 3))
                .give(Item.of("enchanted_book").storedEnchant("sharpness", 1));
        combine(agent, player, client, "diamond_sword", UNBREAKING, "minecraft:unbreaking");
        combine(agent, player, client, "iron_sword", SHARPNESS_ONE, "minecraft:sharpness");

        // CONFIG Grindstone Transfer: Sharpness V beats the target's Sharpness I, Unbreaking III is new to it.
        Map<String, Integer> moved = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
        player.level(LEVEL);
        DualAssert.level(player, client).isEqualTo(LEVEL);
        station(agent, GRINDSTONE);
        try (EventProbe post = agent.events().subscribe(POST_GRIND_TRANSFER)) {
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("iron_sword"), 1);
                grind.awaitSlot(2, item -> item.is("iron_sword") && item.enchants().equals(moved));
                grind.click(2, Click.LEFT);
                grind.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                grind.awaitCursor(item -> item.is("iron_sword"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            post.awaitOne();
        }
        find(player, "the stripped source", item -> item.is("diamond_sword") && item.enchants().isEmpty());
        find(player, "the enchanted target", item -> item.is("iron_sword") && item.enchants().equals(moved));

        player.give(Item.of("enchanted_book").storedEnchant("unbreaking", 3));
        int source = measure(agent, player, client, "diamond_sword", UNBREAKING, "minecraft:unbreaking") - UNBREAKING_PRICE;
        player.give(Item.of("enchanted_book").storedEnchant("mending", 1));
        int target = measure(agent, player, client, "iron_sword", MENDING, "minecraft:mending") - MENDING_PRICE;
        return new Penalties(source, target);
    }

    /** A vanilla combine priced from {@link #LEVEL}; returns the levels it cost. */
    private static int measure(Agent agent, PlayerHandle player, Client client, String type, Map<String, Integer> book,
            String added) {
        player.level(LEVEL);
        DualAssert.level(player, client).isEqualTo(LEVEL);
        combine(agent, player, client, type, book, added);
        return LEVEL - player.awaitState("the measuring combine paid", state -> state.level() < LEVEL).level();
    }

    /** A vanilla anvil combine of the item and the book with exactly {@code book} stored, taken into the inventory. */
    private static void combine(Agent agent, PlayerHandle player, Client client, String type, Map<String, Integer> book,
            String added) {
        station(agent, ANVIL);
        try (Window anvil = client.openBlock(STATION)) {
            anvil.moveFromInventory(item -> item.is(type), 0);
            anvil.moveFromInventory(item -> item.is("enchanted_book") && item.storedEnchants().equals(book), 1);
            anvil.awaitSlot(2, item -> item.is(type) && item.enchants().containsKey(added));
            anvil.click(2, Click.LEFT);
            anvil.awaitCursor(item -> item.is(type));
            anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
        }
        find(player, "the combined " + type, item -> item.is(type) && item.enchants().containsKey(added));
    }

    /** Puts a fresh block at the station and checks it on the server. */
    private static void station(Agent agent, String blockState) {
        agent.command("setblock " + STATION.x() + " " + STATION.y() + " " + STATION.z() + " " + blockState);
        String type = blockState.contains("[") ? blockState.substring(0, blockState.indexOf('[')) : blockState;
        assertThat(agent.blockType("world", STATION)).as("the station block").isEqualTo(type);
    }

    private static ItemView find(PlayerHandle player, String description, Predicate<ItemView> match) {
        return player.awaitState(description, state -> state.inventory().values().stream().anyMatch(match))
                .inventory().values().stream().filter(match).findFirst().orElseThrow();
    }
}
