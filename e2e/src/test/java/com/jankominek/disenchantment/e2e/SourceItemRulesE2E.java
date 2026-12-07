package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.CellTest;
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
 * Which inputs a disenchant accepts. A stack of more than one source item gives no result (docs/user/FAQ.md "Can I
 * disenchant or shatter a stack of items?"), and a blank book with a custom name or lore is not accepted (FAQ "The blank
 * book is not accepted"). Each refusal is paired in the same test with a control layout that is offered the enchanted
 * book: a single source item, and a plain book. Vanilla enchanted items do not stack, so the stack is of enchanted sticks
 * (a stackable item given an enchantment, the case the FAQ describes for plugins that make enchanted items stackable).
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class SourceItemRulesE2E {

    private static final Map<String, Integer> SWORD = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
    private static final int START_LEVEL = 30;
    private static final Predicate<ItemView> PLAIN_BOOK = item -> item.is("book") && item.name() == null && item.lore().isEmpty();

    /** Loads a fresh anvil window; returns the offered result, or asserts that this layout offers none. */
    private static ItemView load(Client client, Predicate<ItemView> source, Predicate<ItemView> book, boolean expectResult) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(source, 0);
            anvil.moveFromInventory(book, 1);
            if (expectResult) {
                return anvil.awaitSlot(2, item -> item.is("enchanted_book"));
            }
            // Window actions are server-confirmed in order, so the result of this layout has been decided here.
            assertThat(anvil.slot(2).isEmpty()).as("no result for this layout").isTrue();
            return ItemView.EMPTY;
        }
    }

    @CellTest
    void aStackOfSourceItemsGivesNoResultAndASingleOneDoes(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        // Different levels keep the single stick and the stack from merging in the inventory.
        player.level(START_LEVEL)
                .give(Item.of("stick").enchant("sharpness", 1))
                .give(Item.of("stick").enchant("sharpness", 2).amount(2))
                .give(Item.of("book"));
        Predicate<ItemView> single = item -> item.is("stick") && item.amount() == 1;
        Predicate<ItemView> stack = item -> item.is("stick") && item.amount() == 2;

        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            ItemView control = load(client, single, PLAIN_BOOK, true);
            assertThat(control.storedEnchants()).as("control: a single enchanted stick is offered")
                    .isEqualTo(Map.of("minecraft:sharpness", 1));

            load(client, stack, PLAIN_BOOK, false);

            assertThat(post.events()).as("only layouts were offered, nothing was taken").isEmpty();
            DualAssert.item(player, client).inInventory(stack).amount(2).enchants(Map.of("minecraft:sharpness", 2));
            DualAssert.item(player, client).inInventory(PLAIN_BOOK).amount(1);
            DualAssert.level(player, client).isEqualTo(START_LEVEL);
        }
    }

    @CellTest
    void aBlankBookWithACustomNameOrLoreIsNotAcceptedAndAPlainOneIs(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL)
                .give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"))
                .give(Item.of("book").name("Quest Book"))
                .give(Item.of("book").lore("Voucher"));
        Predicate<ItemView> sword = item -> item.is("diamond_sword");
        Predicate<ItemView> named = item -> item.is("book") && "Quest Book".equals(item.name());
        Predicate<ItemView> lored = item -> item.is("book") && !item.lore().isEmpty();

        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            ItemView control = load(client, sword, PLAIN_BOOK, true);
            assertThat(control.storedEnchants()).as("control: a plain book is accepted").isEqualTo(SWORD);

            load(client, sword, named, false);
            load(client, sword, lored, false);

            assertThat(post.events()).as("only layouts were offered, nothing was taken").isEmpty();
            DualAssert.item(player, client).inInventory(sword).enchants(SWORD);
            DualAssert.item(player, client).inInventory(named).amount(1);
            DualAssert.item(player, client).inInventory(lored).amount(1);
            DualAssert.level(player, client).isEqualTo(START_LEVEL);
        }
    }
}
