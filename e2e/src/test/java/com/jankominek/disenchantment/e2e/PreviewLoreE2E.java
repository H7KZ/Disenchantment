package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.CellTest;
import io.github.h7kz.proofstone.api.Click;
import io.github.h7kz.proofstone.api.Client;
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
import java.util.stream.Collectors;

/**
 * {@code feedback.preview-lore}: while the result book sits in the anvil its lore lists what transfers and what it costs,
 * and the lines are gone from the book the player takes (docs/user/CONFIG.md "Feedback"). The paired control turns the
 * option off: the offered book then has no lore. The source sword has no lore of its own, so any line is the plugin's.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class PreviewLoreE2E {

    private static final String PREVIEW = "feedback.preview-lore";
    private static final Map<String, Integer> SWORD = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
    private static final int START_LEVEL = 30;
    // CONFIG.md "Cost formula" with the defaults: 10 + 5 * 0.25 + 3 * 0.5 = 12.75, rounded to 13.
    private static final int COST = 13;

    private static PlayerHandle swordPlayer(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        return player;
    }

    /** Lore lines without legacy colour codes, which the server oracle keeps and a client view may not. */
    private static List<String> plain(List<String> lore) {
        return lore.stream().map(line -> line.replaceAll("§.", "").trim()).collect(Collectors.toList());
    }

    @CellTest
    void theOfferedBookListsTransfersAndCostAndTheTakenBookHasNoLore(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of(PREVIEW, true));
             EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                ItemView offered = anvil.awaitSlot(2, item -> item.is("enchanted_book") && !item.lore().isEmpty());
                List<String> lines = plain(offered.lore());
                // en.yml "preview-transfers" and "preview-cost-levels" (economy is off by default).
                assertThat(lines).as("preview lore").anyMatch(line -> line.startsWith("Transfers: "));
                assertThat(lines).as("preview lore").contains("Cost: " + COST + " levels");

                anvil.click(2, Click.LEFT);
                anvil.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            post.awaitOne();
            ItemView taken = player.awaitState("the taken book is in the inventory",
                            state -> state.inventory().values().stream().anyMatch(item -> item.is("enchanted_book")))
                    .inventory().values().stream().filter(item -> item.is("enchanted_book")).findFirst().orElseThrow();
            assertThat(taken.storedEnchants()).isEqualTo(SWORD);
            assertThat(taken.lore()).as("lore of the book the player took").isEmpty();
        }
    }

    /** Control: with the option off the same layout offers the same book without any lore. */
    @CellTest
    void withPreviewLoreOffTheOfferedBookHasNoLore(Agent agent, Client client) {
        swordPlayer(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of(PREVIEW, false))) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                ItemView offered = anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                assertThat(offered.storedEnchants()).isEqualTo(SWORD);
                assertThat(offered.lore()).as("offered book lore with preview-lore off").isEmpty();
            }
        }
    }
}
