package com.jankominek.disenchantment.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.CellTest;
import io.github.h7kz.proofstone.api.Client;
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.ServerWindow;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The Bedrock fallback's access options beyond the PREFIX case of {@link BedrockMenuE2E} (docs/user/CONFIG.md "Bedrock
 * Fallback"): {@code allow-java-players: true} lets an undetected player open the menu, and a {@code detect} list without
 * {@code PREFIX} does not recognise a prefixed name. Each refusal is paired with the same command succeeding when only that
 * one key is flipped; the oracle is the container the server holds open ({@code PlayerState.openWindow}).
 */
@Proofstone(plugins = "target/plugin-under-test/Disenchantment-*.jar")
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class BedrockOptionsE2E {

    /** en.yml {@code bedrock-only}. */
    private static final Pattern BEDROCK_ONLY = Pattern.compile("only available to Bedrock players");

    private static void assertRefused(Client client, PlayerHandle player, String why) {
        client.command("disenchantment anvil");
        client.awaitMessage(BEDROCK_ONLY);
        assertThat(player.state().openWindow()).as(why).isEmpty();
    }

    private static void assertMenuOpens(Client client, PlayerHandle player) {
        client.command("disenchantment anvil");
        ServerWindow menu = player.awaitState("the Bedrock menu is open", state -> state.openWindow().isPresent())
                .openWindow().orElseThrow();
        // CONFIG.md "Bedrock Fallback": a three-row chest menu; title is en.yml bedrock-title.
        assertThat(menu.type()).isEqualTo("chest");
        assertThat(menu.title()).contains("Disenchantment anvil");
        assertThat(menu.slots()).hasSize(27);
    }

    /**
     * Detection off (an empty {@code detect} list, which CONFIG.md says turns detection off) refuses a Java player while
     * {@code allow-java-players} is false; flipping only that key to true opens the menu for the same player.
     */
    @CellTest
    void allowJavaPlayersLetsAnUndetectedPlayerOpenTheMenu(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of("bedrock.fallback-enabled", true, "bedrock.detect", List.of(),
                "bedrock.allow-java-players", false))) {
            assertRefused(client, player, "allow-java-players false, nobody detected");
        }
        try (Cfg ignored = Cfg.with(agent, Map.of("bedrock.fallback-enabled", true, "bedrock.detect", List.of(),
                "bedrock.allow-java-players", true))) {
            assertMenuOpens(client, player);
        }
    }

    /**
     * {@code detect: [UUID]} with the player's own name as a prefix: the name is not looked at, so the player is refused
     * (an offline-mode UUID does not start with 16 zero digits). Control: {@code detect: [UUID, PREFIX]}, same prefixes,
     * opens the menu.
     */
    @CellTest
    void aDetectListWithoutPrefixIgnoresAPrefixedName(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        try (Cfg ignored = Cfg.with(agent, Map.of("bedrock.fallback-enabled", true, "bedrock.detect", List.of("UUID"),
                "bedrock.prefixes", List.of(client.name())))) {
            assertRefused(client, player, "detect without PREFIX");
        }
        try (Cfg ignored = Cfg.with(agent, Map.of("bedrock.fallback-enabled", true, "bedrock.detect", List.of("UUID", "PREFIX"),
                "bedrock.prefixes", List.of(client.name())))) {
            assertMenuOpens(client, player);
        }
    }
}
