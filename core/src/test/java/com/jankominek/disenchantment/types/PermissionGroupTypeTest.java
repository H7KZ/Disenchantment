package com.jankominek.disenchantment.types;

import com.jankominek.disenchantment.DisenchantmentTestBase;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionGroupTypeTest extends DisenchantmentTestBase {

    @Test
    void givenNothingSet_whenCheckAnvilGroups_thenDefaultsGrant() {
        PlayerMock player = server.addPlayer("TestPlayer");

        assertTrue(PermissionGroupType.DISENCHANT_EVENT.hasPermission(player, false));
        assertTrue(PermissionGroupType.GRINDSTONE_TRANSFER_EVENT.hasPermission(player, false));
    }

    @Test
    void givenSpecificNodeDenied_whenCheck_thenDeniedAlthoughAllDefaultsToTrue() {
        PlayerMock player = server.addPlayer("TestPlayer");
        player.addAttachment(plugin, "disenchantment.anvil.disenchant", false);
        player.addAttachment(plugin, "disenchantment.grindstone.transfer", false);

        assertFalse(PermissionGroupType.DISENCHANT_EVENT.hasPermission(player, false));
        assertTrue(PermissionGroupType.SHATTER_EVENT.hasPermission(player, false));
        assertFalse(PermissionGroupType.GRINDSTONE_TRANSFER_EVENT.hasPermission(player, false));
        assertTrue(PermissionGroupType.GRINDSTONE_EXTRACT_EVENT.hasPermission(player, false));
    }

    @Test
    void givenAllNodeDenied_whenCheck_thenDeniedAlthoughSpecificNodesDefaultToTrue() {
        PlayerMock player = server.addPlayer("TestPlayer");
        player.addAttachment(plugin, "disenchantment.anvil.all", false);

        assertFalse(PermissionGroupType.DISENCHANT_EVENT.hasPermission(player, false));
        assertFalse(PermissionGroupType.SHATTER_EVENT.hasPermission(player, false));
        assertFalse(PermissionGroupType.ERASE_EVENT.hasPermission(player, false));
    }

    @Test
    void givenAllDeniedAndSpecificGranted_whenCheck_thenOnlyTheSpecificOneIsGranted() {
        PlayerMock player = server.addPlayer("TestPlayer");
        player.addAttachment(plugin, "disenchantment.anvil.all", false);
        player.addAttachment(plugin, "disenchantment.anvil.disenchant", true);

        assertTrue(PermissionGroupType.DISENCHANT_EVENT.hasPermission(player, false));
        assertFalse(PermissionGroupType.SHATTER_EVENT.hasPermission(player, false));
    }

    @Test
    void givenDeniedWithFeedback_whenCheck_thenThePlayerIsTold() {
        PlayerMock player = server.addPlayer("TestPlayer");
        player.addAttachment(plugin, "disenchantment.anvil.shatter", false);

        assertFalse(PermissionGroupType.SHATTER_EVENT.hasPermission(player));
        assertTrue(player.nextMessage() != null);
    }

    @Test
    void givenNonOpWithNothingSet_whenCheckCommandGroup_thenOpDefaultDenies() {
        PlayerMock player = server.addPlayer("TestPlayer");
        player.setOp(false);

        assertFalse(PermissionGroupType.COMMAND_GUI.hasPermission(player, false));

        player.addAttachment(plugin, "disenchantment.command.all", true);
        assertTrue(PermissionGroupType.COMMAND_GUI.hasPermission(player, false));
    }
}
