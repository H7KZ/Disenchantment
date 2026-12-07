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
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.Locale;
import java.util.Map;

/**
 * Creative mode pays nothing: a disenchant in creative charges neither levels nor money (FAQ "Can players disenchant in
 * Creative mode?", CONFIG.md "Economy Cost (Disenchantment)" and "Economy Integration"), while the same disenchant in
 * survival (the paired control) charges both. The cost is a flat 5 levels so the survival charge is known by hand.
 */
@Proofstone(plugins = {"target/support-jars/*-vault.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class CreativeModeE2E {

    private static final int START_LEVEL = 30;
    private static final double START_BALANCE = 100.0;
    // CONFIG.md Repair Cost calculator: base 5, multiply 0 is a flat 5 levels whatever the enchantments.
    private static final int FLAT_COST = 5;
    private static final double MONEY_COST = 25.0;
    private static final Map<String, Object> COSTS = Map.of(
            "disenchantment.anvil.repair.base", FLAT_COST, "disenchantment.anvil.repair.multiply", 0.0,
            "disenchantment.economy.enabled", true, "disenchantment.economy.cost", MONEY_COST);
    private static final Map<String, Integer> ENCHANTS = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);

    private static double balance(Agent agent, Client client) {
        return ((Number) agent.plugin("Vault").config("balances." + client.name().toLowerCase(Locale.ROOT))).doubleValue();
    }

    private static PlayerHandle stand(Agent agent, Client client, String gamemode) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        agent.command("gamemode " + gamemode + " " + client.name());
        player.awaitState(gamemode + " mode", state -> gamemode.equals(state.gamemode()));
        player.level(START_LEVEL).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        agent.plugin("Vault").patchConfig("balances." + client.name().toLowerCase(Locale.ROOT), START_BALANCE);
        return player;
    }

    private static void disenchant(Agent agent, Client client) {
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                anvil.click(2, Click.LEFT);
                anvil.awaitCursor(item -> item.is("enchanted_book"));
                anvil.click(Fixture.firstFreePlayerSlot(anvil), Click.LEFT);
            }
            post.awaitOne();
            assertThat(post.events()).as("one disenchant, one Post event").hasSize(1);
        }
    }

    @CellTest
    void creativeModePaysNeitherLevelsNorMoney(Agent agent, Client client) {
        PlayerHandle player = stand(agent, client, "creative");
        try (Cfg ignored = Cfg.with(agent, COSTS)) {
            disenchant(agent, client);
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(ENCHANTS);
            // FAQ "Can players disenchant in Creative mode?": neither the XP cost nor the economy cost is charged.
            DualAssert.level(player, client).isEqualTo(START_LEVEL);
            assertThat(balance(agent, client)).as("balance after a creative disenchant").isEqualTo(START_BALANCE);
        } finally {
            agent.command("gamemode survival " + client.name());
        }
    }

    /** Paired control: the same disenchant in survival pays the flat 5 levels and the 25 money. */
    @CellTest
    void survivalModePaysLevelsAndMoney(Agent agent, Client client) {
        PlayerHandle player = stand(agent, client, "survival");
        try (Cfg ignored = Cfg.with(agent, COSTS)) {
            disenchant(agent, client);
            DualAssert.item(player, client).inInventory(item -> item.is("enchanted_book")).amount(1).storedEnchants(ENCHANTS);
            DualAssert.level(player, client).isEqualTo(START_LEVEL - FLAT_COST);
            // CONFIG.md Economy Cost: the flat economy.cost, 100 - 25.
            assertThat(balance(agent, client)).as("balance after a survival disenchant").isEqualTo(START_BALANCE - MONEY_COST);
        }
    }
}
