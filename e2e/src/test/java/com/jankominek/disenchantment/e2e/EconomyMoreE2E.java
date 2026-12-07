package com.jankominek.disenchantment.e2e;

import static com.jankominek.disenchantment.e2e.Fixture.ANVIL;
import static com.jankominek.disenchantment.e2e.Fixture.POST_DISENCHANT;
import static com.jankominek.disenchantment.e2e.Fixture.POST_ERASE;
import static com.jankominek.disenchantment.e2e.Fixture.POST_GRIND_TRANSFER;
import static com.jankominek.disenchantment.e2e.Fixture.STATION;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.CapturedEvent;
import io.github.h7kz.proofstone.api.CellTest;
import io.github.h7kz.proofstone.api.Click;
import io.github.h7kz.proofstone.api.Client;
import io.github.h7kz.proofstone.api.DualAssert;
import io.github.h7kz.proofstone.api.EventProbe;
import io.github.h7kz.proofstone.api.Item;
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Economy charging beyond {@link EconomyE2E}: erase ({@code erase.economy.*}) and grindstone transfer
 * ({@code grindstone.transfer.economy.*}) charge their own flat cost, each paired with the economy switched off; and the
 * per-enchantment economy overrides in {@code disenchantment.anvil.repair.enchantment-costs} charge the sum of the
 * overrides of the enchantments that really move to the book (CONFIG.md "Economy Cost (Disenchantment)", "What is
 * charged"; FAQ "How much exactly is charged when enchantment-costs economy overrides are set?"). Money is read from the
 * Vault double's config, a server oracle.
 */
@Proofstone(plugins = {"target/support-jars/*-vault.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class EconomyMoreE2E {

    private static final int START_LEVEL = 30;
    private static final double START_BALANCE = 100.0;
    private static final String GRINDSTONE = "minecraft:grindstone[face=floor]";
    // A nether star exists on every cell and repairs nothing (EraseModeE2E uses it for the same reason).
    private static final List<String> CATALYSTS = List.of("NETHER_STAR");
    private static final String COSTS = "disenchantment.anvil.repair.enchantment-costs";
    // CONFIG.md Grindstone Extract table: the "mending: { xp: 10, economy: 500 }" form of an override.
    private static final Map<String, Object> OVERRIDES = Map.of(
            "sharpness", Map.of("xp", 2, "economy", 30.0),
            "unbreaking", Map.of("xp", 3, "economy", 20.0));

    private static double balance(Agent agent, Client client) {
        return ((Number) agent.plugin("Vault").config("balances." + client.name().toLowerCase(Locale.ROOT))).doubleValue();
    }

    private static void seed(Agent agent, Client client, double amount) {
        agent.plugin("Vault").patchConfig("balances." + client.name().toLowerCase(Locale.ROOT), amount);
    }

    private static PlayerHandle swordPlayer(Agent agent, Client client, String block) {
        PlayerHandle player = Fixture.standNextTo(agent, client, block);
        player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3));
        seed(agent, client, START_BALANCE);
        assertThat(balance(agent, client)).as("seeded balance").isEqualTo(START_BALANCE);
        return player;
    }

    private static Map<String, Object> eraseConfig(boolean economy) {
        Map<String, Object> config = new HashMap<>();
        config.put("erase.enabled", true);
        config.put("erase.catalysts", CATALYSTS);
        config.put("erase.economy.enabled", economy);
        config.put("erase.economy.cost", 30.0);
        return config;
    }

    /** Erases the sword with one nether star and returns the Post event. */
    private static CapturedEvent erase(Agent agent, Client client) {
        try (EventProbe post = agent.events().subscribe(POST_ERASE)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("nether_star"), 1);
                anvil.awaitSlot(2, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("diamond_sword"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            CapturedEvent event = post.awaitOne();
            assertThat(post.events()).as("one erase, one Post event").hasSize(1);
            return event;
        }
    }

    @CellTest
    void eraseChargesItsOwnEconomyCost(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, "minecraft:anvil");
        player.give(Item.of("nether_star"));
        try (Cfg ignored = Cfg.with(agent, eraseConfig(true))) {
            CapturedEvent event = erase(agent, client);
            // CONFIG.md Erase table: erase.economy.* charges its own flat cost, 30 here: 100 - 30.
            assertThat(balance(agent, client)).as("balance after one erase").isEqualTo(70.0);
            assertThat(((Number) event.field("economyCost")).doubleValue()).as("PostEraseEvent economyCost").isEqualTo(30.0);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - event.getInt("xpCost"));
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(Map.of());
        }
    }

    /** Paired control: the same erase with {@code erase.economy.enabled: false} moves no money. */
    @CellTest
    void eraseWithItsEconomyOffMovesNoMoney(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, "minecraft:anvil");
        player.give(Item.of("nether_star"));
        try (Cfg ignored = Cfg.with(agent, eraseConfig(false))) {
            CapturedEvent event = erase(agent, client);
            assertThat(balance(agent, client)).as("balance after an erase with economy off").isEqualTo(START_BALANCE);
            assertThat(((Number) event.field("economyCost")).doubleValue()).isZero();
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(Map.of());
        }
    }

    private static Map<String, Object> transferConfig(boolean economy) {
        Map<String, Object> config = new HashMap<>();
        config.put("grindstone.transfer.enabled", true);
        config.put("grindstone.transfer.economy.enabled", economy);
        config.put("grindstone.transfer.economy.cost", 40.0);
        return config;
    }

    /** Moves the diamond sword's enchantments onto an iron sword at the grindstone and returns the Post event. */
    private static CapturedEvent transfer(Agent agent, Client client) {
        try (EventProbe post = agent.events().subscribe(POST_GRIND_TRANSFER)) {
            try (Window grind = client.openBlock(STATION)) {
                grind.moveFromInventory(item -> item.is("diamond_sword"), 0);
                grind.moveFromInventory(item -> item.is("iron_sword"), 1);
                grind.awaitSlot(2, item -> item.is("iron_sword") && !item.enchants().isEmpty());
                grind.click(2, Click.LEFT);
                grind.awaitSlot(0, item -> item.is("diamond_sword") && item.enchants().isEmpty());
                grind.awaitCursor(item -> item.is("iron_sword"));
                grind.click(Fixture.firstFreePlayerSlot(grind), Click.LEFT);
            }
            CapturedEvent event = post.awaitOne();
            assertThat(post.events()).as("one transfer, one Post event").hasSize(1);
            return event;
        }
    }

    @CellTest
    void grindstoneTransferChargesItsOwnEconomyCost(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, GRINDSTONE);
        player.give(Item.of("iron_sword"));
        try (Cfg ignored = Cfg.with(agent, transferConfig(true))) {
            CapturedEvent event = transfer(agent, client);
            // CONFIG.md Grindstone Transfer: transfer.economy.* is its own flat cost, 40 here: 100 - 40.
            assertThat(balance(agent, client)).as("balance after one transfer").isEqualTo(60.0);
            assertThat(((Number) event.field("economyCost")).doubleValue()).isEqualTo(40.0);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - event.getInt("xpCost"));
        }
    }

    /** Paired control: the same transfer with {@code grindstone.transfer.economy.enabled: false} moves no money. */
    @CellTest
    void grindstoneTransferWithItsEconomyOffMovesNoMoney(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, GRINDSTONE);
        player.give(Item.of("iron_sword"));
        try (Cfg ignored = Cfg.with(agent, transferConfig(false))) {
            CapturedEvent event = transfer(agent, client);
            assertThat(balance(agent, client)).as("balance after a transfer with economy off").isEqualTo(START_BALANCE);
            assertThat(((Number) event.field("economyCost")).doubleValue()).isZero();
            DualAssert.item(player, client).inInventory(item -> item.is("iron_sword"))
                    .enchants(Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3));
        }
    }

    private static Map<String, Object> overrideConfig(boolean economy, List<String> states) {
        Map<String, Object> config = new HashMap<>();
        config.put("disenchantment.economy.enabled", economy);
        // The flat cost differs from every override sum below, so charging it instead shows.
        config.put("disenchantment.economy.cost", 100.0);
        config.put(COSTS, OVERRIDES);
        config.put("disenchantment.enchantments-states", states);
        return config;
    }

    /** Disenchants the sword onto a book and returns the Post event. */
    private static CapturedEvent disenchant(Agent agent, Client client, PlayerHandle player) {
        player.give(Item.of("book"));
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            CapturedEvent event = post.awaitOne();
            assertThat(post.events()).as("one disenchant, one Post event").hasSize(1);
            return event;
        }
    }

    @CellTest
    void economyOverridesChargeTheSumOfTheTransferredEnchantments(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, "minecraft:anvil");
        try (Cfg ignored = Cfg.with(agent, overrideConfig(true, List.of()))) {
            CapturedEvent event = disenchant(agent, client, player);
            // CONFIG.md "What is charged": the sum of the economy overrides, sharpness 30 + unbreaking 20 = 50, not the flat 100.
            assertThat(balance(agent, client)).as("balance after the disenchant").isEqualTo(50.0);
            assertThat(((Number) event.field("economyCost")).doubleValue()).isEqualTo(50.0);
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book"))
                    .storedEnchants(Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3));
            DualAssert.level(player, client).isEqualTo(START_LEVEL - event.getInt("xpCost"));
        }
    }

    /** A KEEP enchantment stays on the item, so its override is not charged: only sharpness is transferred. */
    @CellTest
    void economyOverridesSkipEnchantmentsThatStayOnTheItem(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, "minecraft:anvil");
        try (Cfg ignored = Cfg.with(agent, overrideConfig(true, List.of("unbreaking:keep")))) {
            CapturedEvent event = disenchant(agent, client, player);
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book"))
                    .storedEnchants(Map.of("minecraft:sharpness", 5));
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword"))
                    .enchants(Map.of("minecraft:unbreaking", 3));
            // FAQ "How much exactly is charged...": only transferred enchantments count, sharpness 30: 100 - 30.
            assertThat(balance(agent, client)).as("balance after the disenchant").isEqualTo(70.0);
            assertThat(((Number) event.field("economyCost")).doubleValue()).isEqualTo(30.0);
        }
    }

    /** Paired control: the same overrides with {@code disenchantment.economy.enabled: false} move no money. */
    @CellTest
    void economyOverridesWithTheEconomyOffMoveNoMoney(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, "minecraft:anvil");
        try (Cfg ignored = Cfg.with(agent, overrideConfig(false, List.of()))) {
            CapturedEvent event = disenchant(agent, client, player);
            assertThat(balance(agent, client)).as("balance with the economy off").isEqualTo(START_BALANCE);
            assertThat(((Number) event.field("economyCost")).doubleValue()).isZero();
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book"))
                    .storedEnchants(Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3));
        }
    }
}
