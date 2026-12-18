package com.minecraftwork.tridentplus;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Creates and identifies the enhanced trident item. The item is still a normal
 * {@link Material#TRIDENT}, so all vanilla enchanting and repair mechanics apply.
 */
public final class TridentItems {

    private static final UUID ATTACK_MODIFIER_ID =
            UUID.nameUUIDFromBytes("tridentplus:melee_attack_damage".getBytes(StandardCharsets.UTF_8));

    private final TridentPlusPlugin plugin;
    private final NamespacedKey enhancedKey;
    private final NamespacedKey modeKey;

    public TridentItems(TridentPlusPlugin plugin) {
        this.plugin = plugin;
        this.enhancedKey = new NamespacedKey(plugin, "enhanced");
        this.modeKey = new NamespacedKey(plugin, "mode");
    }

    public ItemStack create() {
        ItemStack stack = new ItemStack(Material.TRIDENT);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }

        meta.setDisplayName("§b强化三叉戟");
        meta.getPersistentDataContainer().set(enhancedKey, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(modeKey, PersistentDataType.STRING, ThrowMode.NORMAL.key());
        meta.setLore(baseLore(ThrowMode.NORMAL));
        applyMeleeBonus(meta);
        stack.setItemMeta(meta);
        return stack;
    }

    public boolean isEnhanced(ItemStack stack) {
        if (stack == null || stack.getType() != Material.TRIDENT || !stack.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        return meta != null
                && meta.getPersistentDataContainer().has(enhancedKey, PersistentDataType.BYTE);
    }

    public boolean isEnhanced(Trident trident) {
        return trident != null && isEnhanced(trident.getItemStack());
    }

    public ThrowMode getMode(ItemStack stack) {
        if (!isEnhanced(stack)) {
            return ThrowMode.NORMAL;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return ThrowMode.NORMAL;
        }
        String stored = meta.getPersistentDataContainer().get(modeKey, PersistentDataType.STRING);
        return ThrowMode.fromStored(stored);
    }

    /**
     * Returns a modified clone without touching the original stack.
     */
    public ItemStack withMode(ItemStack stack, ThrowMode mode) {
        ItemStack copy = stack.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta == null) {
            return copy;
        }
        meta.getPersistentDataContainer().set(modeKey, PersistentDataType.STRING, mode.key());
        refreshModeLore(meta, mode);
        copy.setItemMeta(meta);
        return copy;
    }

    /**
     * Mirrors the one point of durability a vanilla thrown trident consumes.
     * The launch event fires before the server damages the inventory stack, so
     * the stack we keep for the return trip must be worn explicitly.
     */
    public ItemStack withThrowWear(ItemStack stack) {
        ItemStack copy = stack.clone();
        ItemMeta meta = copy.getItemMeta();
        if (!(meta instanceof Damageable damageable) || meta.isUnbreakable()) {
            return copy;
        }
        short maxDurability = copy.getType().getMaxDurability();
        if (maxDurability <= 1) {
            return copy;
        }
        damageable.setDamage(Math.min(maxDurability - 1, damageable.getDamage() + 1));
        copy.setItemMeta(meta);
        return copy;
    }

    public boolean hasLoyalty(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.getEnchantLevel(Enchantment.LOYALTY) > 0;
    }

    public boolean hasLoyalty(Trident trident) {
        if (trident == null) {
            return false;
        }
        if (trident.getLoyaltyLevel() > 0) {
            return true;
        }
        return hasLoyalty(trident.getItemStack());
    }

    private void applyMeleeBonus(ItemMeta meta) {
        double bonus = plugin.settings().meleeDamageBonus();
        if (bonus <= 0.0D) {
            return;
        }

        // Do not call getAttributeModifiers(Attribute) here: in CraftBukkit
        // 1.20.1 it NPEs when the item has no attribute modifiers yet. A freshly
        // created trident has none, and addAttributeModifier initializes the map.
        AttributeModifier modifier = new AttributeModifier(
                ATTACK_MODIFIER_ID,
                "tridentplus.melee_damage",
                bonus,
                AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlot.HAND
        );
        try {
            meta.addAttributeModifier(Attribute.GENERIC_ATTACK_DAMAGE, modifier);
        } catch (RuntimeException exception) {
            // Never let a cosmetic/stat API problem stop the whole plugin from
            // enabling; the ranged and orbit features are more important.
            plugin.getLogger().warning(
                    "Could not add the melee damage bonus: " + exception.getMessage());
        }
    }

    private List<String> baseLore(ThrowMode mode) {
        List<String> lore = new ArrayList<>();
        lore.add("§7海神祝福过的三叉戟");
        lore.add("§8伤害、初速与射程全面提升");
        lore.add("§8可像原版三叉戟一样附魔");
        lore.add("§8潜行 + 右键切换投掷模式");
        lore.add("§7当前模式: " + mode.color() + mode.label());
        return lore;
    }

    private void refreshModeLore(ItemMeta meta, ThrowMode mode) {
        List<String> lore = meta.hasLore() && meta.getLore() != null
                ? new ArrayList<>(meta.getLore())
                : new ArrayList<>();

        lore.removeIf(line -> {
            String plain = ChatColor.stripColor(line);
            return plain != null && plain.contains("当前模式");
        });
        lore.add("§7当前模式: " + mode.color() + mode.label());
        meta.setLore(lore);
    }
}
