package com.jankominek.disenchantment.nms;

import com.jankominek.disenchantment.guis.HeadBuilder;
import com.jankominek.disenchantment.plugins.ISupportedPlugin;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.meta.SkullMeta;

import java.lang.reflect.Field;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static com.jankominek.disenchantment.Disenchantment.logger;

/**
 * NMS implementation for Minecraft versions 1.18 through 1.20.4.
 * Provides version-specific logic for enchantment checks, anvil repair costs,
 * skull texture handling, and third-party plugin adapter registration.
 */
public class NMS_v1_18_R1 implements NMS {
    /**
     * {@inheritDoc}
     */
    @Override
    public boolean canItemBeEnchanted(ItemStack item) {
        Enchantment[] checkers = {
                Enchantment.BINDING_CURSE,
                Enchantment.DURABILITY,
                Enchantment.MENDING
        };

        return Arrays.stream(checkers).anyMatch(e -> e.canEnchantItem(item));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<Enchantment> getRegisteredEnchantments() {
        return new ArrayList<>(Arrays.asList(Enchantment.values()));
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
                add(new plugins.AdvancedEnchantments_v1_18_R1());
                add(new plugins.EcoEnchants_v1_18_R1());
                add(new plugins.EnchantsSquared_v1_18_R1());
                add(new plugins.UberEnchant_v1_18_R1());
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
        SkullMeta meta = (SkullMeta) headBuilder.getItemMeta();

        if (setOwnerProfile(meta, texture)) {
            headBuilder.setItemMeta(meta);
            return headBuilder;
        }

        GameProfile profile = new GameProfile(UUID.randomUUID(), "");

        profile.getProperties().put("textures", new Property("textures", texture));

        Field profileField;

        try {
            profileField = meta.getClass().getDeclaredField("profile");
            profileField.setAccessible(true);
            profileField.set(meta, profile);
        } catch (Exception e) {
            logger.warning("Failed to set texture for skull item: " + e.getMessage());
        }

        headBuilder.setItemMeta(meta);

        return headBuilder;
    }

    /**
     * Sets the skin through the {@code PlayerProfile} API, which servers have from 1.18.1. This module compiles against
     * 1.18, so the API is reached reflectively. Writing CraftMetaSkull's private field instead leaves its serialized
     * profile stale, which 1.20.2+ logs as "Found inconsistent skull meta" on every head.
     *
     * @return {@code false} when the server has no such API (1.18.0) or the texture has no skin URL
     */
    private static boolean setOwnerProfile(SkullMeta meta, String texture) {
        try {
            Class<?> profileType = Class.forName("org.bukkit.profile.PlayerProfile");
            Class<?> texturesType = Class.forName("org.bukkit.profile.PlayerTextures");
            JsonObject json = JsonParser.parseString(new String(Base64.getDecoder().decode(texture))).getAsJsonObject();
            URL skin = new URI(json.getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString()).toURL();

            Object profile = Bukkit.class.getMethod("createPlayerProfile", UUID.class, String.class).invoke(null, UUID.randomUUID(), "");
            Object textures = profileType.getMethod("getTextures").invoke(profile);
            texturesType.getMethod("setSkin", URL.class).invoke(textures, skin);
            profileType.getMethod("setTextures", texturesType).invoke(profile, textures);
            SkullMeta.class.getMethod("setOwnerProfile", profileType).invoke(meta, profile);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
