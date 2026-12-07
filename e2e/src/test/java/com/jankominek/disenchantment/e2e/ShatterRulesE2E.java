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
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The shatterment rules of CONFIG.md "Feature Toggle and Restrictions (Shatter)": {@code split-count}, the
 * {@code enchantments-states} KEEP / DELETE / DISABLE (same semantics as the disenchantment state table),
 * {@code enchantment-chances} (FAQ "I got a plain book instead of an enchanted book"), and the {@code worlds} and
 * {@code materials} restrictions (materials checked against the enchanted book). Every "no result" has a control: the
 * same layout offers a book with the switch flipped.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class ShatterRulesE2E {

    private static final String STATES = "shatterment.enchantments-states";
    private static final Map<String, Integer> TWO = Map.of("minecraft:sharpness", 3, "minecraft:unbreaking", 3);
    private static final Map<String, Integer> THREE =
            Map.of("minecraft:sharpness", 3, "minecraft:unbreaking", 3, "minecraft:looting", 3);
    private static final int START_LEVEL = 30;

    private static PlayerHandle withBook(Agent agent, Client client, Map<String, Integer> enchants) {
        Item book = Item.of("enchanted_book");
        for (Map.Entry<String, Integer> enchant : enchants.entrySet()) {
            book = book.storedEnchant(enchant.getKey(), enchant.getValue());
        }
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL).give(book).give(Item.of("book"));
        return player;
    }

    /** Loads the source and a blank book into a fresh anvil and returns what is offered, without taking it. */
    private static Map<String, Integer> offered(Client client) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
            anvil.moveFromInventory(item -> item.is("book"), 1);
            return anvil.awaitSlot(2, item -> item.is("enchanted_book")).storedEnchants();
        }
    }

    /** Loads the same layout and asserts there is no result (vanilla offers nothing for a book on a book). */
    private static void nothingOffered(Client client) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
            // Window actions are server-confirmed in order, so the result of this layout is decided when this returns.
            anvil.moveFromInventory(item -> item.is("book"), 1);
            assertThat(anvil.slot(2).isEmpty()).as("no result for this layout").isTrue();
        }
    }

    /** Takes the offered book; returns {offered, leftover in the first slot}. */
    private static List<Map<String, Integer>> take(Client client, int leftoverSize) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
            anvil.moveFromInventory(item -> item.is("book"), 1);
            Map<String, Integer> split = anvil.awaitSlot(2, item -> item.is("enchanted_book")).storedEnchants();
            anvil.click(2, Click.LEFT);
            Map<String, Integer> leftover = anvil.awaitSlot(0,
                    item -> item.is("enchanted_book") && item.storedEnchants().size() == leftoverSize).storedEnchants();
            anvil.awaitCursor(item -> item.is("enchanted_book") && item.storedEnchants().equals(split));
            anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            return List.of(split, leftover);
        }
    }

    private static void assertUntouched(PlayerHandle player, Client client, EventProbe post, Map<String, Integer> source) {
        DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(source);
        DualAssert.item(player, client).inInventory(item -> item.is("book")).amount(1);
        DualAssert.level(player, client).isEqualTo(START_LEVEL);
        assertThat(post.events()).as("no shatter happened").isEmpty();
    }

    /**
     * split-count 2 (CONFIG.md: "number of enchantments to split off per shatter operation") offers two of the three
     * enchantments and leaves one; the default 1 (control, same layout first) offers one. The cost prices both split
     * enchantments with the growing multiplier: base 7, multiply 1.0 gives 7 + 3 * 1.0 + 3 * 2.0 = 16.
     */
    @CellTest
    void splitCountTwoSplitsTwoEnchantmentsAndPricesBoth(Agent agent, Client client) {
        PlayerHandle player = withBook(agent, client, THREE);
        assertThat(offered(client)).as("control: default split-count 1").hasSize(1);
        try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.split-count", 2,
                "shatterment.anvil.repair.base", 7, "shatterment.anvil.repair.multiply", 1.0));
             EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            List<Map<String, Integer>> result = take(client, 1);
            Map<String, Integer> split = result.get(0);
            assertThat(split).as("split-count 2").hasSize(2);
            assertThat(THREE).containsAllEntriesOf(split);
            Map<String, Integer> rest = new HashMap<>(THREE);
            split.keySet().forEach(rest::remove);
            assertThat(result.get(1)).as("the source keeps the one enchantment not split off").isEqualTo(rest);
            assertThat(post.awaitOne().getInt("xpCost")).isEqualTo(16);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - 16);
        }
    }

    /**
     * KEEP (state table: stays on the source, not on the result) steers the split: with sharpness kept only unbreaking
     * can be offered, and the swapped state (control) offers only sharpness. The take leaves the kept one on the source.
     */
    @CellTest
    void aKeptEnchantmentIsNeverSplitOffAndStaysOnTheSource(Agent agent, Client client) {
        withBook(agent, client, TWO);
        try (Cfg ignored = Cfg.with(agent, Map.of(STATES, List.of("unbreaking:keep")))) {
            assertThat(offered(client)).as("control: unbreaking kept").isEqualTo(Map.of("minecraft:sharpness", 3));
        }
        try (Cfg ignored = Cfg.with(agent, Map.of(STATES, List.of("sharpness:keep")));
             EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            List<Map<String, Integer>> result = take(client, 1);
            assertThat(result.get(0)).isEqualTo(Map.of("minecraft:unbreaking", 3));
            assertThat(result.get(1)).as("the kept enchantment stays on the source").isEqualTo(Map.of("minecraft:sharpness", 3));
            post.awaitOne();
        }
    }

    /**
     * DELETE (state table: removed and destroyed, not on the result): the source loses sharpness as well as the split
     * enchantment, and no book carries sharpness afterwards. Contrast with KEEP above, where it stays on the source.
     */
    @CellTest
    void aDeletedEnchantmentIsDestroyed(Agent agent, Client client) {
        PlayerHandle player = withBook(agent, client, THREE);
        try (Cfg ignored = Cfg.with(agent, Map.of(STATES, List.of("sharpness:delete")));
             EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            List<Map<String, Integer>> result = take(client, 1);
            Map<String, Integer> split = result.get(0);
            assertThat(split).hasSize(1).doesNotContainKey("minecraft:sharpness");
            assertThat(THREE).containsAllEntriesOf(split);
            assertThat(result.get(1)).as("the source keeps only the third enchantment")
                    .hasSize(1).doesNotContainKey("minecraft:sharpness").doesNotContainKeys(split.keySet().toArray(new String[0]));
            post.awaitOne();
            player.awaitState("both books in the inventory", state -> state.inventory().values().stream()
                    .filter(item -> item.is("enchanted_book")).count() == 2);
            assertThat(player.state().inventory().values()).as("server inventory")
                    .noneMatch(item -> item.storedEnchants().containsKey("minecraft:sharpness"));
        }
    }

    /** DISABLE (state table: operation blocked, no output). Control: the same layout offers a book by default. */
    @CellTest
    void aDisabledEnchantmentBlocksTheShatter(Agent agent, Client client) {
        PlayerHandle player = withBook(agent, client, TWO);
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            assertThat(offered(client)).as("control: default states").hasSize(1);
            try (Cfg ignored = Cfg.with(agent, Map.of(STATES, List.of("sharpness:disable")))) {
                nothingOffered(client);
            }
            assertUntouched(player, client, post, TWO);
        }
    }

    /** Chance 1.0 for every enchantment (control): the split enchantment arrives on the new book. */
    @CellTest
    void chanceOneTransfersTheSplitEnchantment(Agent agent, Client client) {
        withBook(agent, client, TWO);
        try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.enchantment-chances", Map.of("sharpness", 1.0, "unbreaking", 1.0)));
             EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            List<Map<String, Integer>> result = take(client, 1);
            assertThat(result.get(0)).hasSize(1);
            assertThat(TWO).containsAllEntriesOf(result.get(0));
            post.awaitOne();
        }
    }

    /**
     * Chance 0.0 for every enchantment (FAQ "I got a plain book instead of an enchanted book"): the roll fails, the player
     * gets a plain book and the "failed to transfer" message (en.yml {@code enchantments-failed-to-transfer}), and the
     * enchantment is still removed from the source.
     */
    @CellTest
    void chanceZeroGivesAPlainBookAndStillRemovesTheEnchantment(Agent agent, Client client) {
        PlayerHandle player = withBook(agent, client, TWO);
        try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.enchantment-chances", Map.of("sharpness", 0.0, "unbreaking", 0.0)))) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                // The docs do not say what the preview shows before the roll, only that a result is offered.
                anvil.awaitSlot(2, item -> !item.isEmpty());
                anvil.click(2, Click.LEFT);
                anvil.awaitSlot(0, item -> item.is("enchanted_book") && item.storedEnchants().size() == 1);
                anvil.awaitSlot(1, ItemView::isEmpty);
                anvil.awaitCursor(item -> item.is("book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            client.awaitMessage(Pattern.compile("The enchantments failed to transfer\\. You received a plain book instead\\."));
            List<ItemView> items = List.copyOf(player.awaitState("the plain book and the one-enchantment source back",
                    state -> state.inventory().values().stream().anyMatch(item -> item.is("book"))
                            && state.inventory().values().stream()
                            .anyMatch(item -> item.is("enchanted_book") && item.storedEnchants().size() == 1))
                    .inventory().values());
            assertThat(items).as("one plain book (the result; the blank was consumed)")
                    .filteredOn(item -> item.is("book")).hasSize(1).allMatch(item -> item.amount() == 1);
            assertThat(items).filteredOn(item -> item.is("enchanted_book")).singleElement()
                    .satisfies(item -> assertThat(item.storedEnchants()).hasSize(1));
        }
    }

    /**
     * {@code shatterment.worlds}. The fixture world is named {@code world} (Proofstone {@code Agent.blockType} Javadoc: "the
     * default world of a fixture is world"); the ALLOWLIST control proves it, since an allowlist without the player's
     * world would block. DENYLIST with that world gives the vanilla result (nothing).
     */
    @CellTest
    void aDeniedWorldBlocksTheShatterAndAnAllowedOneDoesNot(Agent agent, Client client) {
        PlayerHandle player = withBook(agent, client, TWO);
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.worlds.mode", "ALLOWLIST",
                    "shatterment.worlds.list", List.of("world")))) {
                assertThat(offered(client)).as("control: allowlisted world").hasSize(1);
            }
            try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.worlds.mode", "DENYLIST",
                    "shatterment.worlds.list", List.of("world")))) {
                nothingOffered(client);
            }
            assertUntouched(player, client, post, TWO);
        }
    }

    /**
     * {@code shatterment.materials} is checked against the enchanted book being shattered (CONFIG.md): denying
     * ENCHANTED_BOOK blocks; denying BOOK (the blank in the second slot, the control) does not.
     */
    @CellTest
    void theMaterialListIsCheckedAgainstTheEnchantedBook(Agent agent, Client client) {
        PlayerHandle player = withBook(agent, client, TWO);
        try (EventProbe post = agent.events().subscribe(POST_SHATTER)) {
            try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.materials.mode", "DENYLIST",
                    "shatterment.materials.list", List.of("BOOK")))) {
                assertThat(offered(client)).as("control: only the blank book's material denied").hasSize(1);
            }
            try (Cfg ignored = Cfg.with(agent, Map.of("shatterment.materials.mode", "DENYLIST",
                    "shatterment.materials.list", List.of("ENCHANTED_BOOK")))) {
                nothingOffered(client);
            }
            assertUntouched(player, client, post, TWO);
        }
    }
}
