package com.jankominek.disenchantment.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.Cell;
import io.github.h7kz.proofstone.api.CellTest;
import io.github.h7kz.proofstone.api.Client;
import io.github.h7kz.proofstone.api.ItemView;
import io.github.h7kz.proofstone.api.Matrix;
import io.github.h7kz.proofstone.api.Platform;
import io.github.h7kz.proofstone.api.PlayerHandle;
import io.github.h7kz.proofstone.api.Proofstone;
import io.github.h7kz.proofstone.api.ServerWindow;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The admin GUI pages that list what the version-specific NMS module reports (docs/user/HOW_TO.md "Open and use the
 * in-game GUI"): Worlds (head buttons textured by the module), Materials (the server's materials, filtered to the
 * enchantable ones) and Enchantments (every enchantment registered on the server). {@code /disenchantment gui} opens
 * the navigation window; the client cannot click inside a server-opened window, so the hooks plugin's
 * {@code /e2eguiclick} fires the click as a Bukkit event and each page is read from the server side with
 * {@code PlayerState.openWindow}. The paired control of every page is the navigation window it was opened from, and
 * of the GUI itself a player without {@code disenchantment.command.gui}.
 */
@Proofstone(plugins = {"target/support-jars/*-hooks.jar", "target/plugin-under-test/Disenchantment-*.jar"})
@Matrix(platform = Platform.PAPER, versions = {"1.18.2", "1.20.4", "1.20.6", "1.21.4", "1.21.7", "1.21.11", "26.3"})
@Matrix(platform = Platform.FOLIA, versions = {"26.3"})
class NmsGuiE2E {

    // Both Bukkit's own refusal and the plugin's requires-permission line (en.yml) contain this phrase.
    private static final Pattern NO_PERMISSION = Pattern.compile("(?i)do not have permission");
    private static final Pattern COLOUR = Pattern.compile("§.");

    @CellTest
    void theGuiNeedsItsPermission(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        // disenchantment.command.gui defaults to op (docs/user/PERMISSIONS.md "General").
        agent.command("deop " + client.name());
        client.command("disenchantment gui");
        client.awaitMessage(NO_PERMISSION);
        assertThat(player.state().openWindow()).as("no GUI without the permission").isEmpty();

        agent.command("op " + client.name());
        try {
            ServerWindow nav = openNavigation(player, client);
            assertThat(nav.title()).as("en.yml gui.navigation.inventory").contains("Navigation");
        } finally {
            agent.command("deop " + client.name());
        }
    }

    /** Worlds page: one head per loaded world, named after it; building the heads logs no WARN or exception. */
    @CellTest
    void theWorldsPageShowsAHeadForTheWorld(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        agent.command("op " + client.name());
        try {
            ServerWindow nav = openNavigation(player, client);
            assertThat(nav.slots()).as("the navigation window has no world heads").noneMatch(item -> item.is("player_head"));

            ServerWindow worlds = clickThrough(player, client, nav, "Worlds", "Worlds");
            // The default world of a Proofstone fixture is "world" (Proofstone Agent.blockType Javadoc).
            assertThat(worlds.slots()).as("a head button for the world the player is in")
                    .anyMatch(item -> item.is("player_head") && plain(item.name()).contains("world"));

            String marker = "e2e-gui-worlds-done-" + client.name();
            agent.command("say " + marker);
            Fixture.assertNothingProblematicLogged(agent, Pattern.compile(Pattern.quote(marker)));
        } finally {
            agent.command("deop " + client.name());
        }
    }

    /**
     * Materials page: the materials of this server version filtered to the enchantable ones, sorted by key. Bow is the
     * first enchantable item id alphabetically on every version (nothing before it can take Unbreaking, Mending or
     * Binding); apple, arrow and acacia_boat exist on every version, sort before it and are not enchantable.
     */
    @CellTest
    void theMaterialsPageListsOnlyEnchantableMaterials(Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        agent.command("op " + client.name());
        try {
            ServerWindow nav = openNavigation(player, client);
            ServerWindow materials = clickThrough(player, client, nav, "Materials", "Materials");
            assertThat(materials.slots()).as("bow, the first enchantable material").anyMatch(item -> item.is("bow"));
            assertThat(materials.slots()).as("crossbow is enchantable too").anyMatch(item -> item.is("crossbow"));
            // A material button is named after its own id; the "Back" arrow and the fillers are not material buttons.
            assertThat(materials.slots().stream().filter(NmsGuiE2E::isMaterialButton).toList())
                    .as("materials that cannot be enchanted are not listed")
                    .noneMatch(item -> item.is("apple") || item.is("arrow") || item.is("acacia_boat") || item.is("book"));
        } finally {
            agent.command("deop " + client.name());
        }
    }

    /**
     * Enchantments page 1 (28 per page, sorted by key): the vanilla registry of this version. Breach and density are
     * registered from Minecraft 1.20.5 (they came with the 1.21 experiment and are registered whether or not it is on)
     * and sort into the first 28 keys, pushing punch and quick_charge to page 2; before 1.20.5 they do not exist and
     * quick_charge is the 28th key.
     */
    @CellTest
    void theEnchantmentsPageListsThisVersionsRegistry(Cell cell, Agent agent, Client client) {
        PlayerHandle player = Fixture.standNextToAnAnvil(agent, client);
        agent.command("op " + client.name());
        try {
            ServerWindow nav = openNavigation(player, client);
            ServerWindow page = clickThrough(player, client, nav, "Enchantments", "Enchantments");
            List<String> names = page.slots().stream().map(item -> plain(item.name())).toList();
            assertThat(names).as("enchantments present on every version").contains("aqua_affinity", "mending", "efficiency");
            if (atLeast1205(cell.version())) {
                assertThat(names).as("1.20.5+ registry").contains("breach", "density").doesNotContain("quick_charge");
            } else {
                assertThat(names).as("pre-1.20.5 registry").contains("quick_charge").doesNotContain("breach", "density");
            }
        } finally {
            agent.command("deop " + client.name());
        }
    }

    private static ServerWindow openNavigation(PlayerHandle player, Client client) {
        client.command("disenchantment gui");
        return player.awaitState("the navigation GUI is open",
                state -> state.openWindow().filter(window -> window.title().contains("Navigation")).isPresent())
                .openWindow().orElseThrow();
    }

    /** Clicks the navigation button whose name contains {@code button} and waits for the page titled {@code title}. */
    private static ServerWindow clickThrough(PlayerHandle player, Client client, ServerWindow nav, String button, String title) {
        int slot = -1;
        for (int i = 0; i < nav.slots().size(); i++) {
            if (plain(nav.slots().get(i).name()).contains(button)) {
                slot = i;
                break;
            }
        }
        assertThat(slot).as("the " + button + " button in " + nav.slots()).isNotNegative();
        client.command("e2eguiclick " + slot);
        return player.awaitState("the " + title + " page is open",
                state -> state.openWindow().filter(window -> window.title().contains(title)
                        && !window.title().contains("Navigation")).isPresent())
                .openWindow().orElseThrow();
    }

    private static boolean isMaterialButton(ItemView item) {
        return plain(item.name()).equals(item.type().replace("minecraft:", ""));
    }

    private static boolean atLeast1205(String version) {
        String[] parts = version.split("\\.");
        int major = Integer.parseInt(parts[0]);
        int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
        int patch = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
        return major > 1 || minor > 20 || (minor == 20 && patch >= 5);
    }

    private static String plain(String text) {
        return text == null ? "" : COLOUR.matcher(text).replaceAll("");
    }
}
