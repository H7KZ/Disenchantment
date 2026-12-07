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
import io.github.h7kz.proofstone.api.PlayerState;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * {@code disenchantment.enchantment-chances}: a failed roll destroys that enchantment (it leaves the item and never reaches
 * the book), and when every roll fails the player gets a plain book and a message while the source is still stripped
 * (docs/user/FAQ.md "I got a plain book instead of an enchanted book", docs/user/CONFIG.md "Grindstone mode" chances).
 * A chance of 0.0 is a deterministic failure and 1.0 a deterministic success (CONFIG.md clamping table: 0.0 to 1.0), so no
 * test depends on randomness. The control sets 1.0 for both enchantments and gets both on the book.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class DisenchantChancesE2E {

    private static final String CHANCES = "disenchantment.enchantment-chances";
    private static final Map<String, Integer> SWORD = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
    private static final int START_LEVEL = 30;
    // en.yml "enchantments-failed-to-transfer".
    private static final Pattern FAILED = Pattern.compile("The enchantments failed to transfer\\. You received a plain book instead\\.");
    private static final Predicate<ItemView> PLAIN_BOOK = item -> item.is("book") && item.storedEnchants().isEmpty()
            && item.enchants().isEmpty();

    private static PlayerHandle swordPlayer(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        return player;
    }

    /**
     * Takes the result of sword + blank book and returns what reached the player (cursor or inventory). The blank book is
     * awaited gone from slot 1 first, so a book closed back into the inventory can never pass for the delivered one.
     */
    private static ItemView takeResult(PlayerHandle player, Client client, Predicate<ItemView> delivered) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
            anvil.moveFromInventory(item -> item.is("book"), 1);
            // The docs do not say whether the offered book already reflects the rolls, so only "a result is offered" is checked.
            anvil.awaitSlot(2, item -> !item.isEmpty());
            anvil.click(2, Click.LEFT);
            anvil.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
            anvil.awaitSlot(1, ItemView::isEmpty);
            PlayerState after = player.awaitState("the result reached the player",
                    state -> delivered.test(state.cursor()) || state.inventory().values().stream().anyMatch(delivered));
            if (delivered.test(after.cursor())) {
                anvil.awaitCursor(delivered);
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
        }
        return player.awaitState("the result is in the inventory",
                        state -> state.cursor().isEmpty() && state.inventory().values().stream().anyMatch(delivered))
                .inventory().values().stream().filter(delivered).findFirst().orElseThrow();
    }

    @CellTest
    void whenEveryRollFailsThePlayerGetsAPlainBookAndTheSourceIsStillStripped(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of(CHANCES, Map.of("sharpness", 0.0, "unbreaking", 0.0)))) {
            ItemView book = takeResult(player, client, PLAIN_BOOK);
            assertThat(book.amount()).as("one plain book").isEqualTo(1);
            client.awaitMessage(FAILED);

            DualAssert.item(player, client).inInventory(PLAIN_BOOK).amount(1).storedEnchants(Map.of()).enchants(Map.of());
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).amount(1).enchants(Map.of());
            assertThat(player.state().inventory().values()).as("no enchanted book anywhere")
                    .noneMatch(item -> item.is("enchanted_book"));
            assertThat(player.state().inventory().values().stream().filter(item -> item.is("book")).mapToInt(ItemView::amount).sum())
                    .as("the blank book was consumed and one plain book given back").isEqualTo(1);
        }
    }

    /** Sharpness at 0.0 fails, unbreaking (absent, so 1.0 per CONFIG.md defaults) succeeds: only unbreaking reaches the book. */
    @CellTest
    void aFailedRollDestroysOnlyThatEnchantment(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of(CHANCES, Map.of("sharpness", 0.0)));
             EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            ItemView book = takeResult(player, client, item -> item.is("enchanted_book"));
            assertThat(book.storedEnchants()).as("the book holds only the enchantment whose roll succeeded")
                    .isEqualTo(Map.of("minecraft:unbreaking", 3));
            post.awaitOne();

            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1)
                    .storedEnchants(Map.of("minecraft:unbreaking", 3));
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).amount(1).enchants(Map.of());
        }
    }

    /** Control for both tests above: the same layout with both chances at 1.0 moves both enchantments. */
    @CellTest
    void aChanceOfOneAlwaysTransfers(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of(CHANCES, Map.of("sharpness", 1.0, "unbreaking", 1.0)));
             EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            ItemView book = takeResult(player, client, item -> item.is("enchanted_book"));
            assertThat(book.storedEnchants()).isEqualTo(SWORD);
            post.awaitOne();

            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SWORD);
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).amount(1).enchants(Map.of());
            assertThat(player.state().inventory().values()).as("no plain book").noneMatch(PLAIN_BOOK);
        }
    }
}
