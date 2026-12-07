package com.jankominek.disenchantment.guis;

import com.jankominek.disenchantment.DisenchantmentTestBase;
import com.jankominek.disenchantment.guis.impl.EnchantmentsGUI;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class EnchantmentsGUITest extends DisenchantmentTestBase {

    @Test
    void givenAnImmutableRegistryList_whenOpenFirstPage_thenItBuilds() {
        EnchantmentsGUI gui = assertDoesNotThrow(() -> new EnchantmentsGUI(0));
        assertNotNull(gui.getInventory());
    }
}
