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
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Admin settings: {@code enchantment-groups} through the enchantments command, {@code locale} and {@code logging.level}.
 * Each behaviour has a paired control: the group command leaves enchantments outside the group alone and the layout
 * delivers before the command; the Czech refusal message is paired with the English one; DEBUG per-operation lines are
 * paired with an INFO run of the same operation that logs none.
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class AdminSettingsE2E {

    private static final Map<String, Integer> SWORD = Map.of("minecraft:sharpness", 5, "minecraft:unbreaking", 3);
    private static final int START_LEVEL = 30;
    /** config.yml logging comment: DEBUG "logs [DEBUG][CATEGORY] lines to the console for every anvil interaction". */
    private static final Pattern DEBUG_LINE = Pattern.compile("\\[DEBUG]\\[[A-Za-z_-]+]");

    private static PlayerHandle sword(Agent agent, Client client, int level) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        player.level(level).give(Item.of("diamond_sword").enchant("sharpness", 5).enchant("unbreaking", 3))
                .give(Item.of("book"));
        return player;
    }

    private static void load(Client client, String source, boolean expectResult, String why) {
        try (Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is(source), 0);
            // Window actions are server-confirmed in order, so the result of this layout has been decided here.
            anvil.moveFromInventory(item -> item.is("book"), 1);
            if (expectResult) {
                anvil.awaitSlot(2, item -> item.is("enchanted_book"));
            } else {
                assertThat(anvil.slot(2).isEmpty()).as(why).isTrue();
            }
        }
    }

    /**
     * config.yml {@code enchantment-groups} comment: a group name in the enchantments command applies the state to every
     * member. DISABLE blocks the whole operation for an item carrying a member (COMMANDS Enchantment States). Controls: the
     * same layout delivers before the command, and an item with only a non-member enchantment still delivers after it.
     * The command writes enchantment states; both the group and the states are reverted by {@link Cfg}, and the group is
     * set back to {@code enable} first so a state stored outside the patched path is reverted too.
     */
    @CellTest
    void aGroupStateCommandAppliesToTheGroupMembers(Agent agent, Client client) {
        PlayerHandle player = sword(agent, client, START_LEVEL);
        player.give(Item.of("iron_sword").enchant("unbreaking", 3));
        try (Cfg ignored = Cfg.with(agent, Map.of("enchantment-groups", Map.of("e2egroup", List.of("sharpness")),
                "disenchantment.enchantments-states", List.of()));
             EventProbe post = agent.events().subscribe(POST_DISENCHANT)) {
            load(client, "diamond_sword", true, null);
            try {
                agent.command("disenchantment disenchant:enchantments e2egroup disable");
                load(client, "diamond_sword", false, "sharpness is in the disabled group");
                load(client, "iron_sword", true, null);
            } finally {
                agent.command("disenchantment disenchant:enchantments e2egroup enable");
            }
            assertThat(post.events()).as("only layouts were offered, nothing was taken").isEmpty();
            DualAssert.item(player, client).inInventory(item -> item.is("diamond_sword")).enchants(SWORD);
            DualAssert.level(player, client).isEqualTo(START_LEVEL);
        }
    }

    /** One level is below any disenchant cost, so the take is refused and the player is told the levels (FAQ point 1). */
    private static String refusalMessage(Agent agent, Client client, Pattern message) {
        PlayerHandle player = sword(agent, client, 1);
        try (EventProbe post = agent.events().subscribe(POST_DISENCHANT); Window anvil = client.openBlock(ANVIL)) {
            anvil.moveFromInventory(item -> item.is("diamond_sword"), 0);
            anvil.moveFromInventory(item -> item.is("book"), 1);
            anvil.awaitSlot(2, item -> item.is("enchanted_book"));
            Fixture.refusedClick(anvil, 2, Click.LEFT);
            assertThat(player.state().cursor().isEmpty()).isTrue();
            anvil.awaitCursor(ItemView::isEmpty);
            assertThat(player.state().level()).isEqualTo(1);
            assertThat(post.events()).isEmpty();
            return client.awaitMessage(message);
        }
    }

    /** {@code locale: cs} (CONFIG General): the refusal is cs.yml {@code messages.not-enough-levels}. */
    @CellTest
    void theCzechLocaleSendsTheCzechRefusal(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("locale", "cs"))) {
            // cs.yml: "K tomu potrebujete {levels} urovni zkusenosti." (with Czech diacritics, escaped here).
            refusalMessage(agent, client,
                    Pattern.compile("K tomu potřebujete \\d+ úrovní zkušeností\\."));
        }
    }

    /** Paired control: the same refusal under {@code locale: en} is en.yml {@code messages.not-enough-levels}. */
    @CellTest
    void theEnglishLocaleSendsTheEnglishRefusal(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("locale", "en"))) {
            refusalMessage(agent, client, Pattern.compile("You need \\d+ levels to do that\\."));
        }
    }

    /** Logs a unique console line and waits for it, so every line logged before it has been captured. */
    private static String barrier(Agent agent, String token) {
        agent.command("say " + token);
        assertThat(agent.logLines(Pattern.compile(Pattern.quote(token)), Duration.ofSeconds(10))).isNotEmpty();
        return token;
    }

    /** The plugin's {@code [DEBUG][...]} lines logged while one disenchant ran, between two barrier lines. */
    private static List<String> debugLinesOfOneDisenchant(Agent agent, Client client) {
        PlayerHandle player = sword(agent, client, START_LEVEL);
        String before = barrier(agent, "e2e-before-" + client.name());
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
        }
        String after = barrier(agent, "e2e-after-" + client.name());
        List<String> lines = agent.logLines();
        int from = indexOf(lines, before);
        int to = indexOf(lines, after);
        return lines.subList(from + 1, to).stream().filter(line -> DEBUG_LINE.matcher(line).find()).toList();
    }

    private static int indexOf(List<String> lines, String token) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(token)) {
                return i;
            }
        }
        throw new IllegalStateException("no log line with " + token);
    }

    /** CONFIG Logging: DEBUG adds "detailed per-operation output"; none of it is a warning or worse. */
    @CellTest
    void debugLoggingTracesAnOperation(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("logging.level", "DEBUG"))) {
            assertThat(debugLinesOfOneDisenchant(agent, client)).as("[DEBUG] lines logged by one disenchant").isNotEmpty();
            Fixture.assertNothingProblematicLogged(agent, Pattern.compile(Pattern.quote("e2e-after-" + client.name())));
        }
    }

    /** Paired control: at INFO (the default, a startup summary only) the same operation logs no [DEBUG] line. */
    @CellTest
    void infoLoggingDoesNotTraceAnOperation(Agent agent, Client client) {
        try (Cfg ignored = Cfg.with(agent, Map.of("logging.level", "INFO"))) {
            assertThat(debugLinesOfOneDisenchant(agent, client)).as("[DEBUG] lines logged by one disenchant").isEmpty();
        }
    }
}
