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
import java.util.HashMap;
import java.util.Map;

/**
 * {@code disenchantment.anvil.bypass-too-expensive} for a disenchant priced at 40 levels or more. Off: the result is shown
 * but taking it is refused in survival and nothing is charged, like vanilla's "Too Expensive!"; the paired control turns the
 * bypass on and the same layout delivers and charges the real cost (docs/user/FAQ.md "The anvil shows a result but nothing
 * happens when I click", config.yml comment on the option). With the bypass on the check on take uses the real cost, not
 * the 1 level the anvil shows. Creative mode is exempt from the refusal. The price is built from the documented formula.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class TooExpensiveE2E {

    private static final String REPAIR = "disenchantment.anvil.repair.";
    private static final String BYPASS = "disenchantment.anvil.bypass-too-expensive";
    private static final Map<String, Integer> SWORD = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
    // CONFIG.md "Cost formula" with base 40, multiply 1.0: 40 + 5 * 1.0 + 3 * 2.0 = 51, over vanilla's limit of 39.
    private static final int REAL_COST = 51;
    private static final int START_LEVEL = 60;
    // At least the 1 level the anvil shows with the bypass (FAQ), below the real 51.
    private static final int BELOW_REAL_COST = 10;

    private static Map<String, Object> expensive(boolean bypass) {
        Map<String, Object> patch = new HashMap<>();
        patch.put(REPAIR + "base", 40);
        patch.put(REPAIR + "multiply", 1.0);
        patch.put(BYPASS, bypass);
        return patch;
    }

    private static PlayerHandle swordPlayer(Agent agent, Client client, int level) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(level).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        DualAssert.level(player, client).isEqualTo(level);
        return player;
    }

    private static void load(Window anvil) {
        anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
        anvil.moveFromInventory(item -> item.is("book"), 1);
        anvil.awaitSlot(2, item -> item.is("enchanted_book"));
    }

    private static void takeAndStore(Window anvil) {
        anvil.click(2, Click.LEFT);
        anvil.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
        anvil.awaitCursor(item -> item.is("enchanted_book"));
        anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
    }

    /** A refused take: nothing on the cursor, the source untouched, no level charged, no Post event. */
    private static void assertRefused(Window anvil, PlayerHandle player, EventProbe post, int level) {
        Fixture.refusedClick(anvil, 2, Click.LEFT);
        assertThat(player.state().cursor().isEmpty()).as("server cursor after the refused click").isTrue();
        assertThat(player.state().level()).as("level after the refused click").isEqualTo(level);
        assertThat(anvil.slot(0).enchants()).as("source keeps its enchantments").isEqualTo(SWORD);
        assertThat(post.events()).as("no Post event for a refused click").isEmpty();
        anvil.awaitCursor(ItemView::isEmpty);
    }

    @CellTest
    void withoutTheBypassA40PlusCostIsRefusedAndWithItTheSameLayoutDelivers(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, START_LEVEL);
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Cfg ignored = Cfg.with(agent, expensive(false)); Window anvil = client.openBlock(ANVIL)) {
                load(anvil);
                assertRefused(anvil, player, post, START_LEVEL);
            }
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(SWORD);
            DualAssert.level(player, client).isEqualTo(START_LEVEL);

            try (Cfg ignored = Cfg.with(agent, expensive(true)); Window anvil = client.openBlock(ANVIL)) {
                load(anvil);
                takeAndStore(anvil);
            }
            assertThat(post.awaitOne().getInt("xpCost")).as("the real cost").isEqualTo(REAL_COST);
            assertThat(post.events()).hasSize(1);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - REAL_COST);
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SWORD);
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(Map.of());
        }
    }

    /**
     * With the bypass, a player who can pay the shown 1 level but not the real 51 is refused; raising the level and clicking
     * again in the same window delivers and charges 51.
     */
    @CellTest
    void withTheBypassTheTakeChecksAndChargesTheRealCost(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, BELOW_REAL_COST);
        try (Cfg ignored = Cfg.with(agent, expensive(true));
             EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                load(anvil);
                assertRefused(anvil, player, post, BELOW_REAL_COST);

                player.level(START_LEVEL);
                DualAssert.level(player, client).isEqualTo(START_LEVEL);
                takeAndStore(anvil);
            }
            assertThat(post.awaitOne().getInt("xpCost")).as("the real cost").isEqualTo(REAL_COST);
            assertThat(post.events()).hasSize(1);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - REAL_COST);
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SWORD);
        }
    }

    /**
     * FAQ: the 40+ refusal does not apply in creative. Paired with the survival refusal above (same price, bypass off). The
     * docs do not say what creative pays, so only the delivery is asserted.
     */
    @CellTest
    void inCreativeA40PlusCostIsNotRefused(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, START_LEVEL);
        agent.command("gamemode creative " + client.name());
        try {
            player.awaitState("creative mode", state -> state.gamemode().equals("creative"));
            try (Cfg ignored = Cfg.with(agent, expensive(false));
                 EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
                try (Window anvil = client.openBlock(ANVIL)) {
                    load(anvil);
                    takeAndStore(anvil);
                }
                post.awaitOne();
                assertThat(post.events()).hasSize(1);
                DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(SWORD);
                DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(Map.of());
            }
        } finally {
            agent.command("gamemode survival " + client.name());
            player.awaitState("survival mode", state -> state.gamemode().equals("survival"));
        }
    }
}
