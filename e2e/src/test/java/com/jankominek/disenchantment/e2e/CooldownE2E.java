package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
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
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code disenchantment.cooldown.seconds}: the minimum time between any two disenchant/shatter operations of a player
 * (config.yml comment). A disenchant is followed at once by a shatter of the book it produced, so the second operation is
 * of the other kind. With a 600 second cooldown the shatter is refused when clicked, the player is told to wait (FAQ
 * point 4) and nothing is taken or charged; the paired control is the same sequence with cooldown 0, where both complete.
 * No test waits for real time to pass.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class CooldownE2E {

    private static final Map<String, Integer> SWORD = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
    private static final int START_LEVEL = 30;
    /** Far longer than a test runs, so the window cannot expire between the two operations. */
    private static final int LONG_COOLDOWN = 600;
    /** en.yml messages.cooldown-active: "You must wait {seconds}s before doing that again." */
    private static final Pattern COOLDOWN_MESSAGE = Pattern.compile("You must wait (\\d+)s before doing that again");

    /** Disenchants the sword onto the book and returns the level the player has afterwards. */
    private static int disenchant(Agent agent, Client client, PlayerHandle player) {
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
            int xpCost = post.awaitOne().getInt("xpCost");
            DualAssert.level(player, client).isEqualTo(START_LEVEL - xpCost);
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).storedEnchants(SWORD);
            return START_LEVEL - xpCost;
        }
    }

    private static PlayerHandle prepare(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        return player;
    }

    @CellTest
    void aSecondOperationWithinTheCooldownIsRefused(Agent agent, Client client) {
        PlayerHandle player = prepare(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of("disenchantment.cooldown.seconds", LONG_COOLDOWN));
             EventProbe shatter = agent.events().subscribe(POST_SHATTER)) {
            int level = disenchant(agent, client, player);
            // Given after the first operation so it does not stack with the book that operation consumed.
            player.give(Item.of("book"));

            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                // The slot is not awaited: whether the result shows under a cooldown is not documented, the refusal is.
                Fixture.refusedClick(anvil, 2, Click.LEFT);

                assertThat(player.state().cursor().isEmpty()).as("server cursor after the refused click").isTrue();
                anvil.awaitCursor(ItemView::isEmpty);
                assertThat(player.state().level()).as("level after the refused shatter").isEqualTo(level);
                assertThat(shatter.events()).as("no shatter within the cooldown").isEmpty();
                assertThat(anvil.slot(0).storedEnchants()).as("the source book keeps both enchantments").isEqualTo(SWORD);

                // FAQ point 4: the player is told to wait when the result is clicked.
                Matcher wait = COOLDOWN_MESSAGE.matcher(client.awaitMessage(COOLDOWN_MESSAGE));
                assertThat(wait.find()).isTrue();
                // At most the configured cooldown remains, and some of it does (no real time passed).
                assertThat(Integer.parseInt(wait.group(1))).isBetween(1, LONG_COOLDOWN);
            }
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book") && item.amount() == 1)
                    .storedEnchants(SWORD);
            DualAssert.item(player, client).inInventory(item -> item.is("book")).amount(1);
            DualAssert.level(player, client).isEqualTo(level);
        }
    }

    /** Paired control: the same two operations back to back with cooldown 0 both complete. */
    @CellTest
    void withoutACooldownTwoOperationsRunBackToBack(Agent agent, Client client) {
        PlayerHandle player = prepare(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of("disenchantment.cooldown.seconds", 0));
             EventProbe shatter = agent.events().subscribe(POST_SHATTER)) {
            int level = disenchant(agent, client, player);
            player.give(Item.of("book"));

            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("enchanted_book"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                anvil.click(2, Click.LEFT);
                anvil.awaitSlot(0, item -> item.is("enchanted_book") && item.storedEnchants().size() == 1);
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            int xpCost = shatter.awaitOne().getInt("xpCost");
            assertThat(shatter.events()).hasSize(1);
            DualAssert.level(player, client).isEqualTo(level - xpCost);
            assertThat(player.state().inventory().values()).as("the split gives two single-enchantment books")
                    .filteredOn(item -> item.is("enchanted_book")).hasSize(2)
                    .allMatch(item -> item.storedEnchants().size() == 1);
        }
    }
}
