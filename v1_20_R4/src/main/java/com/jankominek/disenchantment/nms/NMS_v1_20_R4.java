package com.jankominek.disenchantment.nms;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jankominek.disenchantment.guis.HeadBuilder;
import com.jankominek.disenchantment.plugins.ISupportedPlugin;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static com.jankominek.disenchantment.Disenchantment.logger;
import static org.bukkit.Bukkit.getServer;

/**
 * NMS implementation for Minecraft versions 1.20.5 through 1.20.6.
 * Provides version-specific logic for enchantment checks, anvil repair costs,
 * skull texture handling, and third-party plugin adapter registration.
 */
public class NMS_v1_20_R4 implements NMS {
    /**
     * {@inheritDoc}
     */
    @Override
    public boolean canItemBeEnchanted(ItemStack item) {
        Enchantment[] checkers = {
                Enchantment.BINDING_CURSE,
                Enchantment.UNBREAKING,
                Enchantment.MENDING
        };

        return Arrays.stream(checkers).anyMatch(e -> e.canEnchantItem(item));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Enchantment> getRegisteredEnchantments() {
        return new ArrayList<>(Registry.ENCHANTMENT.stream().toList());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Material> getMaterials() {
        return new ArrayList<>(Arrays.asList(Material.values()));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<ISupportedPlugin> getSupportedPlugins() {
        return new ArrayList<>() {
            {
                add(new plugins.AdvancedEnchantments_v1_20_R4());
                add(new plugins.EcoEnchants_v1_20_R4());
                add(new plugins.EnchantsSquared_v1_20_R4());
                add(new plugins.UberEnchant_v1_20_R4());
            }
        };
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int getRepairCost(AnvilInventory anvilInventory, InventoryView inventoryView) {
        return anvilInventory.getRepairCost();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void setItemRepairCost(ItemStack item, int repairCost) {
        if (item.getItemMeta() instanceof Repairable meta) {
            meta.setRepairCost(repairCost);
            item.setItemMeta((ItemMeta) meta);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void setAnvilRepairCost(AnvilInventory anvilInventory, InventoryView inventoryView, int repairCost) {
        anvilInventory.setRepairCost(repairCost);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public HeadBuilder setTexture(HeadBuilder headBuilder, String texture) {
        PlayerProfile profile = getServer().createPlayerProfile(UUID.randomUUID(), "");

        PlayerTextures textures = profile.getTextures();

        String decodedTextureAsJson = new String(Base64.getDecoder().decode(texture));

        URL url;

        try {
            JsonObject textureJson = JsonParser.parseString(decodedTextureAsJson).getAsJsonObject();

            url = new URI(
                    textureJson
                            .get("textures")
                            .getAsJsonObject()
                            .get("SKIN")
                            .getAsJsonObject()
                            .get("url")
                            .getAsString()
            ).toURL();
        } catch (Exception e) {
            logger.warning("Failed to parse texture as JSON: " + e.getMessage());

            return headBuilder;
        }

        textures.setSkin(url);

        SkullMeta meta = (SkullMeta) headBuilder.getItemMeta();

        try {
            meta.setOwnerProfile(profile);
        } catch (Exception e) {
            logger.warning("Failed to set texture for skull item: " + e.getMessage());
        }

        headBuilder.setItemMeta(meta);

        return headBuilder;
    }
}
