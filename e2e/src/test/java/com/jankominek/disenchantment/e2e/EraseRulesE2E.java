package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Which items and catalysts erase accepts (CONFIG "Erase Mode", "Catalyst rules" and "Shared restrictions"): KEEP
 * enchantments stay, DELETE ones are erased, a DISABLE one makes the item un-erasable, an item with nothing erasable or a
 * stack of more than one gives no result, rename text is ignored, BOOK is never a catalyst and an unlisted material is not
 * one. Every "no result" test has a delivering control with the same layout and the trigger removed. The refused result
 * click is always sent, so a result the client had not drawn yet would still show in the server oracle.
 */
@Proofstone(plugins = {"target/support-jars/*-hooks.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class EraseRulesE2E {

    private static final int START_LEVEL = 60;
    private static final String STATES = "disenchantment.enchantments-states";
    private static final Map<String, Integer> ENCHANTS = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);

    private static Map<String, Object> erase(Object... extra) {
        // Nether star: exists on 1.18.2 and repairs nothing, so vanilla offers nothing for it (see EraseModeE2E).
        Map<String, Object> patch = new HashMap<>(Map.of("erase.enabled", true, "erase.catalysts", List.of("NETHER_STAR")));
        for (int i = 0; i < extra.length; i += 2) {
            patch.put((String) extra[i], extra[i + 1]);
        }
        return patch;
    }

    private static PlayerHandle stand(Agent agent, Client client, Item item) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL).give(item).give(Item.of("nether_star").amount(2));
        DualAssert.level(player, client).isEqualTo(START_LEVEL);
        return player;
    }

    private static Item sword() {
        return Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3);
    }

    /** Erases the first item of the type with a nether star, expecting the given enchantments to be left on the result. */
    private static void eraseExpecting(Agent agent, Client client, PlayerHandle player, String type, Map<String, Integer> left) {
        try (EventProbe post = agent.events().subscribe(POST_ERASE)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is(type), 0);
                anvil.moveFromInventory(item -> item.is("nether_star"), 1);
                anvil.awaitSlot(2, item -> item.is(type) && item.enchants().equals(left));
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is(type));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            post.awaitOne();
        }
        DualAssert.item(player, client).inInventory(item -> item.is(type)).amount(1).enchants(left);
        DualAssert.item(player, client).inInventory(item -> item.is("nether_star")).amount(1);
    }

    /**
     * Loads the item (the first of its type) and a nether star, sends the result click and asserts nothing moved: no
     * erase event, no levels, the item and both catalysts back in the inventory.
     */
    private static void assertNoErase(Agent agent, Client client, PlayerHandle player, String type, int amount,
            Map<String, Integer> enchants) {
        try (EventProbe post = agent.events().subscribe(POST_ERASE)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is(type), 0);
                anvil.moveFromInventory(item -> item.is("nether_star"), 1);
                Fixture.refusedClick(anvil, 2, Click.LEFT);
                assertThat(player.state().cursor().isEmpty()).as("server cursor after the refused click").isTrue();
                anvil.awaitCursor(ItemView::isEmpty);
                assertThat(player.state().level()).as("level after the refused click").isEqualTo(START_LEVEL);
            }
            assertThat(post.events()).as("no erase happened").isEmpty();
        }
        DualAssert.item(player, client).inInventory(item -> item.is(type)).amount(amount).enchants(enchants);
        DualAssert.item(player, client).inInventory(item -> item.is("nether_star")).amount(2);
        DualAssert.level(player, client).isEqualTo(START_LEVEL);
    }

    /** Control for the states and the catalyst tests: with no state set, both enchantments are erased. */
    @CellTest
    void withoutStatesEverythingIsErased(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase())) {
            PlayerHandle player = stand(agent, client, sword());
            eraseExpecting(agent, client, player, "diamond_sword", Map.of());
        }
    }

    /** CONFIG "Shared restrictions": a KEEP enchantment stays on the erased item. */
    @CellTest
    void keepEnchantmentStaysOnTheItem(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(STATES, List.of("sharpness:keep")))) {
            PlayerHandle player = stand(agent, client, sword());
            eraseExpecting(agent, client, player, "diamond_sword", Map.of("minecraft:sharpness", 5));
        }
    }

    /** CONFIG "Shared restrictions": DELETE is erased like ENABLE (the KEEP test is the flipped control). */
    @CellTest
    void deleteEnchantmentIsErased(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(STATES, List.of("sharpness:delete")))) {
            PlayerHandle player = stand(agent, client, sword());
            eraseExpecting(agent, client, player, "diamond_sword", Map.of());
        }
    }

    /** CONFIG "Shared restrictions": a DISABLE enchantment makes the whole item un-erasable (control: no states). */
    @CellTest
    void disableEnchantmentBlocksTheErase(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase(STATES, List.of("unbreaking:disable")))) {
            PlayerHandle player = stand(agent, client, sword());
            assertNoErase(agent, client, player, "diamond_sword", 1, ENCHANTS);
        }
    }

    /** CONFIG "Shared restrictions": an item with only a curse has nothing erasable (erase-curses off) and gives no result. */
    @CellTest
    void onlyACurseGivesNoResult(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase())) {
            PlayerHandle player = stand(agent, client, Item.of("diamond_sword").enchant("vanishing_curse", 1));
            assertNoErase(agent, client, player, "diamond_sword", 1, Map.of("minecraft:vanishing_curse", 1));
        }
    }

    /** Paired control: with erase-curses on the same curse-only sword is erasable (CONFIG "Erase Mode"). */
    @CellTest
    void onlyACurseIsErasedWithEraseCurses(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase("erase.erase-curses", true))) {
            PlayerHandle player = stand(agent, client, Item.of("diamond_sword").enchant("vanishing_curse", 1));
            eraseExpecting(agent, client, player, "diamond_sword", Map.of());
        }
    }

    /** CONFIG "Shared restrictions": a stack of more than one item is rejected. Two enchanted sticks stack. */
    @CellTest
    void aStackOfTwoIsRejected(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase())) {
            PlayerHandle player = stand(agent, client, Item.of("stick").enchant("sharpness", 1).amount(2));
            assertNoErase(agent, client, player, "stick", 2, Map.of("minecraft:sharpness", 1));
        }
    }

    /** Paired control: one enchanted stick in the same layout is erased. */
    @CellTest
    void aSingleEnchantedStickIsErased(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase())) {
            PlayerHandle player = stand(agent, client, Item.of("stick").enchant("sharpness", 1));
            eraseExpecting(agent, client, player, "stick", Map.of());
        }
    }

    /**
     * CONFIG "Shared restrictions": rename text is ignored. In the same window the typed name first renames the sword
     * alone (vanilla, the control that the text reaches the server), then the catalyst turns it into an erase that keeps
     * the original name. The charge is the plain formula, 13 (CONFIG "Repair Cost" defaults, see EraseCostE2E).
     */
    @CellTest
    void renameTextIsIgnored(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase()); EventProbe post = agent.events().subscribe(POST_ERASE)) {
            PlayerHandle player = stand(agent, client, sword().name("Excalibur"));
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.rename("Other");
                anvil.awaitSlot(2, item -> item.is("diamond_sword") && "Other".equals(item.name()));
                anvil.moveFromInventory(item -> item.is("nether_star"), 1);
                ItemView result = anvil.awaitSlot(2, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                assertThat(result.name()).as("offered erase result name").isEqualTo("Excalibur");
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("diamond_sword"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            post.awaitOne();
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).amount(1).enchants(Map.of())
                    .name("Excalibur");
            DualAssert.level(player, client).isEqualTo(START_LEVEL - 13);
        }
    }

    /**
     * CONFIG "Catalyst rules": BOOK is always rejected as a catalyst, so with catalysts [BOOK, NETHER_STAR] a sword and a
     * book are a plain disenchant (a book with both enchantments, no erase). Control in the same config: the nether star,
     * still a valid entry, erases a second sword.
     */
    @CellTest
    void bookIsNeverACatalyst(Agent agent, Client client) {
        // CONFIG "Catalyst rules": BOOK is skipped with a console warning, reported like every config problem.
        try (ExpectedLog warnings = ExpectedLog.of(agent, "erase\\.catalysts: BOOK", "Config: \\d+ problems? found");
             Cfg ignored = Cfg.with(agent, erase("erase.catalysts", List.of("BOOK", "NETHER_STAR")));
             EventProbe erased = agent.events().subscribe(POST_ERASE);
             EventProbe disenchanted = agent.events().subscribe(POST_DISENCHANT)) {
            PlayerHandle player = stand(agent, client, sword());
            player.give(sword()).give(Item.of("book"));
            Predicate<ItemView> enchantedSword = item -> item.is("diamond_sword") && !item.enchants().isEmpty();
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(enchantedSword, 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book") && item.storedEnchants().equals(ENCHANTS));
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            disenchanted.awaitOne();
            assertThat(erased.events()).as("a book never triggers an erase").isEmpty();
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(ENCHANTS);

            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(enchantedSword, 0);
                anvil.moveFromInventory(item -> item.is("nether_star"), 1);
                anvil.awaitSlot(2, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("diamond_sword"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            erased.awaitOne();
            DualAssert.item(player, client).inInventory(item -> item.is("nether_star")).amount(1);
            player.awaitState("both swords are stripped", state -> state.inventory().values().stream()
                    .filter(item -> item.is("diamond_sword") && item.enchants().isEmpty()).count() == 2);
            assertThat(warnings.count(0)).as("the warning about BOOK in erase.catalysts").isPositive();
            assertThat(warnings.count(1)).as("the problem summary line").isPositive();
        }
    }

    /**
     * CONFIG "Erase Mode": only listed materials are catalysts. An amethyst shard (exists on 1.18.2, repairs nothing) is
     * refused; swapping it for the listed nether star in the same window then erases, which bounds the refusal.
     */
    @CellTest
    void anUnlistedMaterialIsNoCatalyst(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, erase()); EventProbe post = agent.events().subscribe(POST_ERASE)) {
            PlayerHandle player = stand(agent, client, sword());
            player.give(Item.of("amethyst_shard"));
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("amethyst_shard"), 1);
                Fixture.refusedClick(anvil, 2, Click.LEFT);
                assertThat(player.state().cursor().isEmpty()).as("server cursor after the refused click").isTrue();
                anvil.awaitCursor(ItemView::isEmpty);
                assertThat(player.state().level()).as("level after the refused click").isEqualTo(START_LEVEL);
                assertThat(post.events()).as("no erase with an unlisted material").isEmpty();

                anvil.click(1, Click.LEFT);
                anvil.awaitCursor(item -> item.is("amethyst_shard"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
                anvil.awaitCursor(ItemView::isEmpty);
                anvil.moveFromInventory(item -> item.is("nether_star"), 1);
                anvil.awaitSlot(2, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("diamond_sword"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            post.awaitOne();
            assertThat(post.events()).as("only the nether star erased").hasSize(1);
            DualAssert.item(player, client).inInventory(item -> item.is("amethyst_shard")).amount(1);
            DualAssert.item(player, client).inInventory(item -> item.is("nether_star")).amount(1);
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(Map.of());
        }
    }
}
