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
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.Window;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Chat feedback: {@code economy.charge-message} sends "You have been charged ..." after a charge and nothing when off;
 * {@code feedback.not-enough-xp-message} tells a player without the levels how many they need, and nothing when off.
 * Texts come from locales/en.yml.
 *
 * <p>Absence is read with a barrier: once the operation is done the console whispers a marker to the player, and the test
 * awaits the first buffered message that is either the expected text or the marker. The client keeps received chat in
 * order, so if the plugin had sent the text before the marker, that text is found first. The "on" test of each pair uses
 * the same barrier and must find the text first, which shows the text arrives before the marker.
 */
@Proofstone(plugins = {"target/support-jars/*-vault.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class ChargeMessagesE2E {

    private static final int START_LEVEL = 30;
    private static final double START_BALANCE = 100.0;
    // CONFIG.md Repair Cost calculator: base 5, multiply 0 is a flat 5 levels.
    private static final int FLAT_COST = 5;
    // en.yml economy-charged "You have been charged {cost}."; CONFIG.md shows the amount as "$100.0".
    private static final String CHARGED = "You have been charged \\$?25(\\.0+)?\\.";
    // en.yml not-enough-levels "You need {levels} levels to do that."; at level 0 the missing and the total levels are both 5.
    private static final String NEED_LEVELS = "You need " + FLAT_COST + " levels to do that";
    private static final String ANY_NEED_LEVELS = "You need \\d+ levels";

    private static double balance(Agent agent, Client client) {
        return ((Number) agent.plugin("Vault").config("balances." + client.name().toLowerCase(Locale.ROOT))).doubleValue();
    }

    /**
     * Whispers a marker to the player and returns the first buffered message that matches {@code wanted} or is the marker.
     * The marker is consumed either way, so nothing is left over for a later await.
     */
    private static String firstOfOrBarrier(Agent agent, Client client, String wanted) {
        String marker = "e2e-barrier-" + client.name();
        agent.command("tell " + client.name() + " " + marker);
        String first = client.awaitMessage(Pattern.compile(wanted + "|" + Pattern.quote(marker)));
        if (!first.contains(marker)) {
            client.awaitMessage(Pattern.compile(Pattern.quote(marker)));
        }
        return first;
    }

    private static PlayerHandle swordPlayer(Agent agent, Client client, int level) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(level).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        agent.plugin("Vault").patchConfig("balances." + client.name().toLowerCase(Locale.ROOT), START_BALANCE);
        return player;
    }

    private static Map<String, Object> economy(boolean chargeMessage) {
        return Map.of("disenchantment.economy.enabled", true, "disenchantment.economy.cost", 25.0,
                "disenchantment.economy.charge-message", chargeMessage);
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
        }
        // The charge happened, so "after they are charged" applies in both tests of the pair.
        assertThat(balance(agent, client)).as("balance after the disenchant").isEqualTo(START_BALANCE - 25.0);
    }

    @CellTest
    void chargeMessageOnConfirmsTheCharge(Agent agent, Client client) {
        swordPlayer(agent, client, START_LEVEL);
        try (Cfg ignored = Cfg.with(agent, economy(true))) {
            disenchant(agent, client);
            assertThat(firstOfOrBarrier(agent, client, CHARGED)).as("first message after the charge").containsPattern(CHARGED);
        }
    }

    /** Paired control: the same charge with {@code charge-message: false} sends no confirmation before the barrier. */
    @CellTest
    void chargeMessageOffSendsNoConfirmation(Agent agent, Client client) {
        swordPlayer(agent, client, START_LEVEL);
        try (Cfg ignored = Cfg.with(agent, economy(false))) {
            disenchant(agent, client);
            assertThat(firstOfOrBarrier(agent, client, CHARGED)).as("first message after the charge")
                    .doesNotContainPattern(CHARGED).contains("e2e-barrier-");
        }
    }

    private static Map<String, Object> flatCost(boolean message) {
        return Map.of("disenchantment.anvil.repair.base", FLAT_COST, "disenchantment.anvil.repair.multiply", 0.0,
                "feedback.not-enough-xp-message", message);
    }

    /** Level 0 against a 5-level cost: the click is refused and nothing moves. */
    private static void refusedForLevels(Agent agent, Client client, PlayerHandle player) {
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            try (Window anvil = client.openBlock(ANVIL)) {
                anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
                anvil.moveFromInventory(item -> item.is("book"), 1);
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
                Fixture.refusedClick(anvil, 2, Click.LEFT);
                assertThat(player.state().level()).isZero();
                assertThat(player.state().cursor().isEmpty()).as("nothing delivered").isTrue();
                assertThat(anvil.slot(0).enchants()).as("source keeps its enchantments").hasSize(2);
            }
            assertThat(post.events()).isEmpty();
        }
    }

    @CellTest
    void notEnoughXpMessageOnSaysHowManyLevelsAreNeeded(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, 0);
        try (Cfg ignored = Cfg.with(agent, flatCost(true))) {
            refusedForLevels(agent, client, player);
            assertThat(firstOfOrBarrier(agent, client, ANY_NEED_LEVELS)).as("first message after the refusal")
                    .contains(NEED_LEVELS);
        }
    }

    /** Paired control: the same refusal with {@code not-enough-xp-message: false} sends no levels message. */
    @CellTest
    void notEnoughXpMessageOffSendsNothing(Agent agent, Client client) {
        PlayerHandle player = swordPlayer(agent, client, 0);
        try (Cfg ignored = Cfg.with(agent, flatCost(false))) {
            refusedForLevels(agent, client, player);
            assertThat(firstOfOrBarrier(agent, client, ANY_NEED_LEVELS)).as("first message after the refusal")
                    .doesNotContainPattern(ANY_NEED_LEVELS).contains("e2e-barrier-");
        }
    }
}
