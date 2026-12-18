package com.minecraftwork.tridentplus;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Handles mode selection, throw buffs and the beginning of the orbit lifecycle.
 */
public final class TridentListener implements Listener {

    private static final long TOGGLE_COOLDOWN_MS = 250L;

    private final TridentPlusPlugin plugin;
    private final TridentItems items;
    private final OrbitManager orbitManager;
    private final Map<UUID, Long> lastToggle = new HashMap<>();

    public TridentListener(TridentPlusPlugin plugin, TridentItems items, OrbitManager orbitManager) {
        this.plugin = plugin;
        this.items = items;
        this.orbitManager = orbitManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLaunch(PlayerLaunchProjectileEvent event) {
        if (!(event.getProjectile() instanceof Trident trident)) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack stack = event.getItemStack();
        if (!items.isEnhanced(stack)) {
            return;
        }

        Vector velocity = trident.getVelocity();
        if (velocity.lengthSquared() > 0.0001D) {
            trident.setVelocity(velocity.multiply(plugin.settings().velocityMultiplier()));
        }
        trident.setDamage(trident.getDamage() * plugin.settings().damageMultiplier());

        ThrowMode mode = items.getMode(stack);
        boolean loyalty = items.hasLoyalty(stack);

        if (mode == ThrowMode.ORBIT && !loyalty) {
            player.sendActionBar("§c环绕模式需要忠诚附魔，本次按普通方式投掷");
            return;
        }
        if (mode != ThrowMode.ORBIT) {
            return;
        }

        // PlayerLaunchProjectileEvent is fired before Paper damages/consumes the
        // inventory stack. If another plugin disables consumption, the item is
        // still in the inventory and must not be returned a second time.
        boolean giveBack = event.shouldConsume()
                && player.getGameMode() != GameMode.CREATIVE;
        ItemStack returnStack = giveBack ? items.withThrowWear(stack) : stack.clone();
        orbitManager.track(player, trident, returnStack, giveBack);
        player.sendActionBar("§d环绕模式已装填 §7| §f忠诚回收后将环绕攻击");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHit(ProjectileHitEvent event) {
        if (event.getEntity() instanceof Trident trident) {
            orbitManager.onProjectileHit(trident);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        if (!player.isSneaking()) {
            return;
        }

        ItemStack stack = player.getInventory().getItemInMainHand();
        if (!items.isEnhanced(stack)) {
            return;
        }

        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);

        long now = System.currentTimeMillis();
        Long previous = lastToggle.get(player.getUniqueId());
        if (previous != null && now - previous < TOGGLE_COOLDOWN_MS) {
            return;
        }
        lastToggle.put(player.getUniqueId(), now);

        ThrowMode next = items.getMode(stack).next();
        ItemStack updated = items.withMode(stack, next);
        player.getInventory().setItemInMainHand(updated);

        boolean loyal = items.hasLoyalty(updated);
        String suffix = next == ThrowMode.ORBIT && !loyal ? " §c(需要忠诚)" : "";
        player.sendActionBar("§b三叉戟模式: " + next.color() + next.label() + suffix);
        player.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.7F, 1.5F);
    }

    /**
     * Fallback for servers/plugins where the custom shaped recipe does not
     * produce the result (or the recipe book preview is empty). The matrix is
     * matched exactly, so the intended recipe layout is still required.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        ItemStack[] matrix = event.getInventory().getMatrix();
        if (matrix.length != 9) {
            return;
        }
        if (!is(matrix[0], Material.HEART_OF_THE_SEA)
                || !is(matrix[1], Material.DIAMOND)
                || !is(matrix[2], Material.HEART_OF_THE_SEA)
                || !is(matrix[3], Material.DIAMOND)
                || !is(matrix[4], Material.TRIDENT)
                || !is(matrix[5], Material.DIAMOND)
                || !is(matrix[6], Material.CONDUIT)
                || !is(matrix[7], Material.DIAMOND)
                || !is(matrix[8], Material.CONDUIT)) {
            return;
        }
        event.getInventory().setResult(items.create());
    }

    private boolean is(ItemStack stack, Material material) {
        return stack != null && stack.getType() == material;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        lastToggle.remove(event.getPlayer().getUniqueId());
        orbitManager.finishForQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        orbitManager.dropForDeath(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        orbitManager.finishForWorldChange(event.getPlayer());
    }
}
