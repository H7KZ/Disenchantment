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
import java.util.HashMap;
import java.util.Map;

/**
 * Which enchantments a grindstone operation moves (CONFIG "Grindstone Settings"): {@code grindstone.curses} (curses stay
 * on the item unless true, for extract and transfer), {@code grindstone.transfer.allow-over-max} (levels above the vanilla
 * maximum are lowered unless true, and the source loses the enchantment either way) and
 * {@code grindstone.transfer.max-enchantments} (a cap, highest levels first, clamped to 1-64). Each switch is run both
 * ways. Last, two items of the same material are a vanilla repair and the plugin never touches them; the different-kind
 * transfers above are the control that the same window does deliver.
 */
@Proofstone(plugins = {"target/support-jars/*-hooks.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class GrindstoneRulesE2E {

    private static final int START_LEVEL = 60;
    private static final String GRINDSTONE = "minecraft:grindstone[face=floor]";
    private static final String SHARPNESS = "minecraft:sharpness";
    private static final String VANISHING = "minecraft:vanishing_curse";
    private static final Item CURSED_SWORD = Item.of("diamond_sword").enchant("sharpness", 5).enchant("vanishing_curse", 1);
    // Four enchantments with distinct levels, so "highest levels first" has one order: 5, 3, 2, 1.
    private static final Item FOUR_ENCHANTS = Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3)
            .enchant("fire_aspect", 2).enchant("knockback", 1);
    private static final Map<String, Integer> ALL_FOUR = Map.of(SHARPNESS, 5, "minecraft:unbreaking", 3,
            "minecraft:fire_aspect", 2, "minecraft:knockback", 1);

    /** Default {@code curses: false}: the book gets Sharpness only, the curse stays on the sword. */
    @CellTest
    void extractLeavesCursesOnTheItemByDefault(Agent agent, Client client) {
        Result result = extract(agent, client, CURSED_SWORD, Map.of());
        assertThat(result.moved()).as("the book").isEqualTo(Map.of(SHARPNESS, 5));
        assertThat(result.source()).as("the sword").isEqualTo(Map.of(VANISHING, 1));
    }

    /** Paired control: {@code curses: true} moves the curse to the book too. */
    @CellTest
    void extractMovesCursesWhenEnabled(Agent agent, Client client) {
        Result result = extract(agent, client, CURSED_SWORD, Map.of("grindstone.curses", true));
        assertThat(result.moved()).as("the book").isEqualTo(Map.of(SHARPNESS, 5, VANISHING, 1));
        assertThat(result.source()).as("the sword").isEmpty();
    }

    /** CONFIG: {@code curses} "also applies to transfer"; default false keeps the curse on the source. */
    @CellTest
    void transferLeavesCursesOnTheSourceByDefault(Agent agent, Client client) {
        Result result = transfer(agent, client, CURSED_SWORD, Map.of());
        assertThat(result.moved()).as("the target").isEqualTo(Map.of(SHARPNESS, 5));
        assertThat(result.source()).as("the source").isEqualTo(Map.of(VANISHING, 1));
    }

    /** Paired control: with {@code curses: true} the curse moves to the target. */
    @CellTest
    void transferMovesCursesWhenEnabled(Agent agent, Client client) {
        Result result = transfer(agent, client, CURSED_SWORD, Map.of("grindstone.curses", true));
        assertThat(result.moved()).as("the target").isEqualTo(Map.of(SHARPNESS, 5, VANISHING, 1));
        assertThat(result.source()).as("the source").isEmpty();
    }

    /** Sharpness VI arrives as V (vanilla maximum 5); the source still loses it (CONFIG Grindstone Transfer). */
    @CellTest
    void transferLowersOverMaxLevelsByDefault(Agent agent, Client client) {
        Result result = transfer(agent, client, Item.of("diamond_sword").enchant("sharpness", 6), Map.of());
        assertThat(result.moved()).as("the target").isEqualTo(Map.of(SHARPNESS, 5));
        assertThat(result.source()).as("the source").isEmpty();
    }

    /** Paired control: {@code allow-over-max: true} keeps Sharpness VI. */
    @CellTest
    void transferKeepsOverMaxLevelsWhenAllowed(Agent agent, Client client) {
        Result result = transfer(agent, client, Item.of("diamond_sword").enchant("sharpness", 6),
                Map.of("grindstone.transfer.allow-over-max", true));
        assertThat(result.moved()).as("the target").isEqualTo(Map.of(SHARPNESS, 6));
        assertThat(result.source()).as("the source").isEmpty();
    }

    /** Cap 2: the two highest levels (Sharpness V, Unbreaking III) move, the rest stay on the source. */
    @CellTest
    void transferMovesAtMostMaxEnchantmentsHighestFirst(Agent agent, Client client) {
        Result result = transfer(agent, client, FOUR_ENCHANTS, Map.of("grindstone.transfer.max-enchantments", 2));
        assertThat(result.moved()).as("the target").isEqualTo(Map.of(SHARPNESS, 5, "minecraft:unbreaking", 3));
        assertThat(result.source()).as("the source").isEqualTo(Map.of("minecraft:fire_aspect", 2, "minecraft:knockback", 1));
    }

    /** Paired control: the default cap of 16 moves all four. */
    @CellTest
    void transferMovesEverythingUnderTheDefaultCap(Agent agent, Client client) {
        Result result = transfer(agent, client, FOUR_ENCHANTS, Map.of());
        assertThat(result.moved()).as("the target").isEqualTo(ALL_FOUR);
        assertThat(result.source()).as("the source").isEmpty();
    }

    /**
     * CONFIG Validation: a cap outside 1-64 is clamped, so 0 behaves as 1 and only Sharpness V moves, and the value is
     * reported with one "Config:" warning plus the problem summary line (CONFIG "Config validation").
     */
    @CellTest
    void aZeroCapIsClampedToOne(Agent agent, Client client) {
        Result result;
        try (ExpectedLog warnings = ExpectedLog.of(agent, "grindstone\\.transfer\\.max-enchantments", "Config: \\d+ problems? found")) {
            result = transfer(agent, client, FOUR_ENCHANTS, Map.of("grindstone.transfer.max-enchantments", 0));
            assertThat(warnings.count(0)).as("the max-enchantments warning").isPositive();
            assertThat(warnings.count(1)).as("the problem summary line").isPositive();
        }
        assertThat(result.moved()).as("the target").isEqualTo(Map.of(SHARPNESS, 5));
        assertThat(result.source()).as("the source")
                .isEqualTo(Map.of("minecraft:unbreaking", 3, "minecraft:fire_aspect", 2, "minecraft:knockback", 1));
    }

    /**
     * Two diamond swords are a vanilla repair (CONFIG Grindstone Transfer), even with transfer on: the result is vanilla's
     * plain sword, not the bottom sword carrying the enchantments, no Post event fires and the plugin charges nothing.
     * The control is the different-kind transfers above, which deliver from the same layout.
     */
    @CellTest
    void sameMaterialIsAVanillaRepairAndNeverTransferred(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextTo(agent, client, GRINDSTONE).level(START_LEVEL)
                .give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3).damage(100))
                .give(Item.of("diamond_sword").damage(100));
        try (Cfg ignored = Cfg.with(agent, Map.of("grindstone.transfer.enabled", true));
             EventProbe post = agent.events().subscribe(POST_GRIND_TRANSFER)) {
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword") && !item.enchants().isEmpty(), 0);
                grind.moveFromInventory(item -> item.is("diamond_sword"), 1);
                // Vanilla grindstone: two of the same item combine into one with the non-curse enchantments removed.
                ItemView offered = grind.awaitSlot(2, item -> item.is("diamond_sword"));
                assertThat(offered.enchants()).as("vanilla's repaired sword carries no enchantments").isEmpty();
                grind.click(2, Click.LEFT);
                grind.awaitCursor(item -> item.is("diamond_sword"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).amount(1).enchants(Map.of());
            assertThat(post.events()).as("no transfer happened").isEmpty();
            // Vanilla may add XP orbs for the removed enchantments; what must not happen is a plugin charge.
            assertThat(player.state().level()).as("level after a vanilla repair").isGreaterThanOrEqualTo(START_LEVEL);
        }
    }

    private record Result(Map<String, Integer> moved, Map<String, Integer> source) {
    }

    /** Extracts from {@code source} with the patch applied; returns the book's enchantments and what the item kept. */
    private static Result extract(Agent agent, Client client, Item source, Map<String, Object> patch) {
        PlayerHandle player = Fixture.standNextTo(agent, client, GRINDSTONE).level(START_LEVEL).give(source).give(Item.of("book"));
        Map<String, Object> config = new HashMap<>(patch);
        config.put("grindstone.enabled", true);
        try (Cfg ignored = Cfg.with(agent, config); EventProbe post = agent.events().subscribe(POST_GRIND_EXTRACT)) {
            // Every case here moves at least one enchantment, so the source shrinks; waiting on that avoids reading slot 0
            // before the take reached the client.
            int before = source.enchants().size();
            Map<String, Integer> moved;
            Map<String, Integer> kept;
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("book"), 1);
                grind.awaitSlot(1, item -> item.is("book"));
                moved = grind.awaitSlot(2, item -> item.is("enchanted_book")).storedEnchants();
                grind.click(2, Click.LEFT);
                kept = grind.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().size() < before).enchants();
                grind.awaitCursor(item -> item.is("enchanted_book"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            post.awaitOne();
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(moved);
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).amount(1).enchants(kept);
            return new Result(moved, kept);
        }
    }

    /** Transfers from {@code source} onto a plain iron sword; returns the target's enchantments and what the source kept. */
    private static Result transfer(Agent agent, Client client, Item source, Map<String, Object> patch) {
        PlayerHandle player = Fixture.standNextTo(agent, client, GRINDSTONE).level(START_LEVEL).give(source)
                .give(Item.of("iron_sword"));
        Map<String, Object> config = new HashMap<>(patch);
        config.put("grindstone.transfer.enabled", true);
        try (Cfg ignored = Cfg.with(agent, config); EventProbe post = agent.events().subscribe(POST_GRIND_TRANSFER)) {
            // Every case here moves at least one enchantment, so the source shrinks; waiting on that avoids reading slot 0
            // before the take reached the client.
            int before = source.enchants().size();
            Map<String, Integer> moved;
            Map<String, Integer> kept;
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("iron_sword"), 1);
                moved = grind.awaitSlot(2, item -> item.is("iron_sword") && !item.enchants().isEmpty()).enchants();
                grind.click(2, Click.LEFT);
                kept = grind.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().size() < before).enchants();
                grind.awaitCursor(item -> item.is("iron_sword"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            post.awaitOne();
            DualAssert.item(player, client).inInventory(item -> item.is("iron_sword")).amount(1).enchants(moved);
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).amount(1).enchants(kept);
            return new Result(moved, kept);
        }
    }
}
