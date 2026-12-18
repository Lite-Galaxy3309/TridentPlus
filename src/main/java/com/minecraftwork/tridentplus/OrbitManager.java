package com.minecraftwork.tridentplus;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Owns the custom flight lifecycle for an orbit-mode trident:
 * FLYING -> RETURNING (custom homing) -> ORBIT (item display) -> inventory.
 */
public final class OrbitManager {

    private final TridentPlusPlugin plugin;
    private final Settings settings;

    private final Map<UUID, ActiveThrow> active = new HashMap<>();
    private BukkitTask task;
    private long ticks;

    public OrbitManager(TridentPlusPlugin plugin, Settings settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public void start() {
        if (task != null) {
            task.cancel();
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (ActiveThrow thrown : new ArrayList<>(active.values())) {
            returnItem(thrown, null, false);
        }
        active.clear();
    }

    public void finishForQuit(Player player) {
        for (ActiveThrow thrown : matching(player)) {
            returnItem(thrown, player, false);
        }
    }

    /**
     * Starts tracking an orbit-mode throw. The caller has already verified that
     * the stack has Loyalty and has disabled vanilla loyalty on the entity.
     */
    public void track(Player owner, Trident trident, ItemStack item, boolean giveBack) {
        if (active.containsKey(trident.getUniqueId())) {
            return;
        }

        ActiveThrow thrown = new ActiveThrow(
                owner.getUniqueId(),
                trident.getUniqueId(),
                item.clone(),
                trident,
                owner.getWorld(),
                owner.getLocation().clone(),
                giveBack
        );
        thrown.launchTick = ticks;
        active.put(trident.getUniqueId(), thrown);

        trident.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        trident.setNoPhysics(false);
        trident.setGravity(true);
        trident.setLoyaltyLevel(0);
    }

    public void onProjectileHit(Trident trident) {
        ActiveThrow thrown = active.get(trident.getUniqueId());
        if (thrown == null || thrown.finished || thrown.state != State.FLYING) {
            return;
        }
        scheduleReturn(thrown);
    }

    public void dropForDeath(Player player) {
        for (ActiveThrow thrown : matching(player)) {
            returnItem(thrown, player, true);
        }
    }

    public void finishForWorldChange(Player player) {
        for (ActiveThrow thrown : matching(player)) {
            returnItem(thrown, player, false);
        }
    }

    private ArrayList<ActiveThrow> matching(Player player) {
        ArrayList<ActiveThrow> result = new ArrayList<>();
        for (ActiveThrow thrown : active.values()) {
            if (thrown.ownerId.equals(player.getUniqueId()) && !thrown.finished) {
                result.add(thrown);
            }
        }
        return result;
    }

    private void tickAll() {
        ticks++;
        if (active.isEmpty()) {
            return;
        }

        for (ActiveThrow thrown : new ArrayList<>(active.values())) {
            if (thrown.finished) {
                continue;
            }
            try {
                tick(thrown);
            } catch (RuntimeException exception) {
                plugin.getLogger().log(Level.SEVERE,
                        "Error while updating an enhanced trident; returning it safely.", exception);
                returnItem(thrown, null, false);
            }
        }
    }

    private void tick(ActiveThrow thrown) {
        Player owner = Bukkit.getPlayer(thrown.ownerId);
        if (owner == null || !owner.isOnline()) {
            returnItem(thrown, null, false);
            return;
        }

        if (!owner.getWorld().equals(thrown.world)) {
            returnItem(thrown, owner, false);
            return;
        }
        if (owner.isDead()) {
            returnItem(thrown, owner, true);
            return;
        }

        thrown.lastOwnerLocation = owner.getLocation().clone();
        thrown.world = owner.getWorld();

        switch (thrown.state) {
            case FLYING -> tickFlying(thrown, owner);
            case RETURNING -> tickReturning(thrown, owner);
            case ORBIT -> tickOrbit(thrown, owner);
            case FINISHED -> {
                // Nothing to do.
            }
        }
    }

    private void tickFlying(ActiveThrow thrown, Player owner) {
        Trident trident = thrown.trident;
        if (trident == null || !trident.isValid() || trident.isDead()) {
            // A launch cancelled by another plugin produces an invalid entity on
            // the first tick. In that case the item was never consumed, so do
            // not hand out a duplicate. Later losses are real losses.
            if (ticks - thrown.launchTick > 2L) {
                returnItem(thrown, owner, false);
            } else {
                finishSilently(thrown);
            }
            return;
        }

        thrown.lastOwnerLocation = owner.getLocation().clone();
        thrown.world = trident.getWorld();

        if (!trident.getWorld().equals(owner.getWorld())) {
            returnItem(thrown, owner, false);
            return;
        }

        long age = ticks - thrown.launchTick;
        boolean stuck = trident.isInBlock() || trident.isOnGround();
        boolean belowWorld = trident.getLocation().getY() < trident.getWorld().getMinHeight() - 8.0D;
        if (age >= settings.maxFlightTicks() || (stuck && age > 4L) || belowWorld) {
            beginReturn(thrown);
        }
    }

    private void tickReturning(ActiveThrow thrown, Player owner) {
        Trident trident = thrown.trident;
        if (trident == null || !trident.isValid() || trident.isDead()) {
            returnItem(thrown, owner, false);
            return;
        }

        if (!trident.getWorld().equals(owner.getWorld())) {
            returnItem(thrown, owner, false);
            return;
        }

        Location target = owner.getEyeLocation();
        double distance = trident.getLocation().distance(target);
        if (distance <= settings.orbitRadius() + 0.65D) {
            startOrbit(thrown, owner);
            return;
        }

        if (ticks - thrown.returnStartTick > 20L * 10L) {
            // The owner may be moving faster than the trident; never keep the
            // item in limbo forever.
            returnItem(thrown, owner, false);
            return;
        }

        Vector delta = target.toVector().subtract(trident.getLocation().toVector());
        double length = delta.length();
        if (length < 0.0001D) {
            startOrbit(thrown, owner);
            return;
        }

        double step = Math.min(settings.returnSpeed(), length);
        Location next = trident.getLocation().clone().add(delta.normalize().multiply(step));
        if (!trident.teleport(next)) {
            trident.teleport(target);
        }
        trident.setVelocity(new Vector());
        trident.setGravity(false);
        trident.setNoPhysics(true);
        trident.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        trident.setDamage(0.0D);

        World world = trident.getWorld();
        world.spawnParticle(Particle.ELECTRIC_SPARK, next, 4, 0.08D, 0.08D, 0.08D, 0.02D);
        if ((ticks & 3L) == 0L) {
            world.playSound(next, Sound.ITEM_TRIDENT_RETURN, 0.18F, 1.65F);
        }
    }

    private void beginReturn(ActiveThrow thrown) {
        if (thrown.finished || thrown.state != State.FLYING) {
            return;
        }

        Trident trident = thrown.trident;
        if (trident == null || !trident.isValid() || trident.isDead()) {
            Player owner = Bukkit.getPlayer(thrown.ownerId);
            returnItem(thrown, owner, false);
            return;
        }

        thrown.state = State.RETURNING;
        thrown.returnStartTick = ticks;
        thrown.returnScheduled = true;

        trident.setLoyaltyLevel(0);
        trident.setNoPhysics(true);
        trident.setGravity(false);
        trident.setVelocity(new Vector());
        trident.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        trident.setDamage(0.0D);
        trident.setCritical(false);

        trident.getWorld().spawnParticle(
                Particle.END_ROD,
                trident.getLocation(),
                14,
                0.15D, 0.15D, 0.15D, 0.03D
        );
        trident.getWorld().playSound(
                trident.getLocation(),
                Sound.ITEM_TRIDENT_RETURN,
                1.0F,
                1.2F
        );
    }

    private void scheduleReturn(ActiveThrow thrown) {
        if (thrown.returnScheduled || thrown.finished || thrown.state != State.FLYING) {
            return;
        }
        thrown.returnScheduled = true;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!thrown.finished && thrown.state == State.FLYING) {
                beginReturn(thrown);
            }
        }, 2L);
    }

    private void startOrbit(ActiveThrow thrown, Player owner) {
        if (thrown.finished || thrown.state == State.ORBIT) {
            return;
        }

        Location start;
        if (thrown.trident != null && thrown.trident.isValid()) {
            start = thrown.trident.getLocation().clone();
            Location center = owner.getLocation().add(0.0D, settings.orbitHeight(), 0.0D);
            Vector relative = start.toVector().subtract(center.toVector());
            if (relative.lengthSquared() > 0.0001D) {
                thrown.angle = Math.atan2(relative.getZ(), relative.getX());
            } else {
                thrown.angle = Math.toRadians(owner.getLocation().getYaw() + 90.0F);
            }
            thrown.trident.remove();
        } else {
            start = owner.getEyeLocation().clone();
            thrown.angle = Math.toRadians(owner.getLocation().getYaw() + 90.0F);
        }
        thrown.trident = null;

        thrown.state = State.ORBIT;
        thrown.orbitStartTick = ticks;
        thrown.hits = 0;
        thrown.lastOrbitHitTick = ticks - settings.hitCooldownTicks();
        thrown.lastHits.clear();
        thrown.world = owner.getWorld();

        try {
            ItemDisplay display = start.getWorld().spawn(start, ItemDisplay.class, entity -> {
                entity.setItemStack(thrown.item.clone());
                entity.setBillboard(Display.Billboard.FIXED);
                entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.THIRDPERSON_RIGHTHAND);
                entity.setGravity(false);
                entity.setInvulnerable(true);
                entity.setPersistent(false);
                entity.setSilent(true);
                entity.setViewRange(32.0F);
                entity.setShadowRadius(0.5F);
                entity.setShadowStrength(0.7F);
                entity.setTransformation(new Transformation(
                        new Vector3f(0.0F, 0.0F, 0.0F),
                        new AxisAngle4f(0.0F, 0.0F, 0.0F, 1.0F),
                        new Vector3f(1.0F, 1.0F, 1.0F),
                        new AxisAngle4f(0.0F, 0.0F, 0.0F, 1.0F)
                ));
            });
            thrown.display = display;
            Location first = orbitLocation(thrown, owner);
            display.teleport(first);
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not create the orbiting trident display; returning the item.", exception);
            returnItem(thrown, owner, false);
            return;
        }

        owner.sendActionBar("§d环绕模式启动 §7| §f最多命中 §b" + settings.maxHits() + " §f次");
        start.getWorld().playSound(start, Sound.ITEM_TRIDENT_RETURN, 1.2F, 1.0F);
        start.getWorld().spawnParticle(Particle.END_ROD, start, 20, 0.25D, 0.25D, 0.25D, 0.08D);
    }

    private void tickOrbit(ActiveThrow thrown, Player owner) {
        ItemDisplay display = thrown.display;
        if (display == null || !display.isValid() || display.isDead()) {
            returnItem(thrown, owner, false);
            return;
        }

        thrown.angle += settings.angularSpeed();
        if (thrown.angle > Math.PI * 2.0D) {
            thrown.angle -= Math.PI * 2.0D;
        }

        Location location = orbitLocation(thrown, owner);
        display.teleport(location);
        display.setRotation((float) Math.toDegrees(-thrown.angle), 0.0F);

        World world = display.getWorld();
        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                location,
                2,
                0.08D, 0.08D, 0.08D,
                0.01D
        );

        damageNearby(thrown, owner, display);
        if (thrown.finished) {
            return;
        }

        if (thrown.hits >= settings.maxHits()) {
            finishOrbit(thrown, owner);
            return;
        }
        if (ticks - thrown.orbitStartTick >= settings.maxOrbitTicks()) {
            finishOrbit(thrown, owner);
        }
    }

    private Location orbitLocation(ActiveThrow thrown, Player owner) {
        Location center = owner.getLocation().add(0.0D, settings.orbitHeight(), 0.0D);
        double x = Math.cos(thrown.angle) * settings.orbitRadius();
        double z = Math.sin(thrown.angle) * settings.orbitRadius();
        double bob = Math.sin(thrown.angle * 2.0D) * 0.12D;
        return new Location(
                owner.getWorld(),
                center.getX() + x,
                center.getY() + bob,
                center.getZ() + z
        );
    }

    private void damageNearby(ActiveThrow thrown, Player owner, ItemDisplay display) {
        // One orbit hit per cooldown. Damaging every entity in range on the same
        // tick can burn all 10 hits on a group of animals before the intended
        // target is ever touched.
        if (ticks - thrown.lastOrbitHitTick < settings.hitCooldownTicks()) {
            return;
        }

        double radius = Math.max(settings.hitRadius(), settings.orbitRadius() + 1.65D);
        double height = Math.max(settings.hitHeight(), 3.0D);
        Location displayLocation = display.getLocation();
        Location ownerLocation = owner.getLocation();
        LivingEntity target = null;
        double bestDistance = Double.MAX_VALUE;

        for (Entity entity : owner.getNearbyEntities(radius, height, radius)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (living.getUniqueId().equals(owner.getUniqueId())) {
                continue;
            }
            if (!living.isValid() || living.isDead() || living.isInvulnerable()) {
                continue;
            }
            if (living instanceof ArmorStand && settings.ignoreArmorStands()) {
                continue;
            }
            if (living instanceof Player other) {
                if (!settings.affectPlayers()) {
                    continue;
                }
                if (other.getGameMode() == GameMode.SPECTATOR) {
                    continue;
                }
            }

            Location entityLocation = living.getLocation();
            double dx = entityLocation.getX() - ownerLocation.getX();
            double dz = entityLocation.getZ() - ownerLocation.getZ();
            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }
            if (Math.abs(entityLocation.getY() - ownerLocation.getY()) > height) {
                continue;
            }

            UUID id = living.getUniqueId();
            Long last = thrown.lastHits.get(id);
            if (last != null && ticks - last < settings.hitCooldownTicks()) {
                continue;
            }

            // Prefer the entity nearest the visible orbiting trident.
            double distance = entityLocation.distanceSquared(displayLocation);
            if (distance < bestDistance) {
                bestDistance = distance;
                target = living;
            }
        }

        if (target == null) {
            return;
        }

        thrown.lastOrbitHitTick = ticks;
        thrown.lastHits.put(target.getUniqueId(), ticks);

        if (settings.resetInvulnerability()) {
            target.setNoDamageTicks(0);
        }

        double before = target.getHealth();
        target.damage(settings.orbitDamage(), owner);
        boolean damaged = target.isDead() || target.getHealth() < before;
        if (!damaged) {
            // Most often this is another plugin cancelling the damage. Tell the
            // player instead of silently orbiting for ten seconds.
            owner.sendActionBar("§c环绕伤害被取消 §7(" + target.getType() + ")");
            return;
        }

        thrown.hits++;

        World world = target.getWorld();
        world.spawnParticle(
                Particle.CRIT,
                target.getLocation().add(0.0D, 0.9D, 0.0D),
                10,
                0.25D, 0.35D, 0.25D,
                0.12D
        );
        world.playSound(
                target.getLocation(),
                Sound.ITEM_TRIDENT_HIT,
                0.85F,
                1.15F
        );

        if (settings.knockback() > 0.0D) {
            Vector push = target.getLocation().toVector()
                    .subtract(ownerLocation.toVector());
            push.setY(0.0D);
            if (push.lengthSquared() > 0.0001D) {
                push.normalize().multiply(settings.knockback()).setY(0.18D);
                target.setVelocity(target.getVelocity().add(push));
            }
        }

        owner.sendActionBar("§d环绕命中 §f" + thrown.hits + "§7/§f" + settings.maxHits());
    }

    private void finishOrbit(ActiveThrow thrown, Player owner) {
        if (thrown.finished) {
            return;
        }

        Location end = thrown.display != null && thrown.display.isValid()
                ? thrown.display.getLocation().clone()
                : owner.getLocation().clone();
        if (thrown.display != null && thrown.display.isValid()) {
            thrown.display.remove();
        }
        thrown.display = null;

        World world = end.getWorld();
        if (world != null) {
            world.spawnParticle(Particle.END_ROD, end, 18, 0.3D, 0.3D, 0.3D, 0.05D);
            world.playSound(end, Sound.ITEM_TRIDENT_RETURN, 1.0F, 1.0F);
        }

        int hits = thrown.hits;
        returnItem(thrown, owner, false);
        if (owner.isOnline()) {
            owner.sendActionBar("§b强化三叉戟已返回背包 §7| §f命中 §b" + hits + " §f次");
        }
    }

    private void returnItem(ActiveThrow thrown, Player owner, boolean forceDrop) {
        if (thrown.finished) {
            return;
        }
        thrown.finished = true;
        thrown.state = State.FINISHED;
        active.remove(thrown.projectileId);

        Trident trident = thrown.trident;
        if (trident != null && trident.isValid()) {
            trident.remove();
        }
        thrown.trident = null;

        ItemDisplay display = thrown.display;
        if (display != null && display.isValid()) {
            display.remove();
        }
        thrown.display = null;

        if (!thrown.giveBack) {
            return;
        }

        if (owner == null || !owner.isOnline()) {
            owner = Bukkit.getPlayer(thrown.ownerId);
        }

        if (forceDrop) {
            Location drop = owner != null ? owner.getLocation().clone() : thrown.lastOwnerLocation;
            dropItem(drop, thrown.item);
            return;
        }

        if (owner != null && owner.isOnline()) {
            HashMap<Integer, ItemStack> leftover;
            try {
                leftover = owner.getInventory().addItem(thrown.item.clone());
            } catch (RuntimeException exception) {
                plugin.getLogger().log(Level.WARNING,
                        "Could not add the returned trident to the inventory; dropping it.", exception);
                dropItem(owner.getLocation(), thrown.item);
                return;
            }
            if (!leftover.isEmpty()) {
                for (ItemStack stack : leftover.values()) {
                    dropItem(owner.getLocation(), stack);
                }
                owner.sendMessage("§e背包已满，强化三叉戟掉落在你脚边。");
            }
            return;
        }

        dropItem(thrown.lastOwnerLocation, thrown.item);
    }

    private void finishSilently(ActiveThrow thrown) {
        if (thrown.finished) {
            return;
        }
        thrown.finished = true;
        thrown.state = State.FINISHED;
        active.remove(thrown.projectileId);
        if (thrown.trident != null && thrown.trident.isValid()) {
            thrown.trident.remove();
        }
        thrown.trident = null;
    }

    private void dropItem(Location location, ItemStack item) {
        if (location == null || location.getWorld() == null || item == null) {
            plugin.getLogger().warning("Could not return an enhanced trident: no valid drop location.");
            return;
        }
        try {
            location.getWorld().dropItemNaturally(location, item.clone());
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not drop a returned enhanced trident at " + location + '.', exception);
        }
    }

    private enum State {
        FLYING,
        RETURNING,
        ORBIT,
        FINISHED
    }

    private static final class ActiveThrow {
        private final UUID ownerId;
        private final UUID projectileId;
        private final ItemStack item;
        private final boolean giveBack;

        private Trident trident;
        private ItemDisplay display;
        private World world;
        private Location lastOwnerLocation;

        private State state = State.FLYING;
        private boolean finished;
        private boolean returnScheduled;
        private long launchTick;
        private long returnStartTick;
        private long orbitStartTick;
        private long lastOrbitHitTick;
        private double angle;
        private int hits;
        private final Map<UUID, Long> lastHits = new HashMap<>();

        private ActiveThrow(UUID ownerId, UUID projectileId, ItemStack item,
                            Trident trident, World world, Location lastOwnerLocation,
                            boolean giveBack) {
            this.ownerId = ownerId;
            this.projectileId = projectileId;
            this.item = item;
            this.trident = trident;
            this.world = world;
            this.lastOwnerLocation = lastOwnerLocation;
            this.giveBack = giveBack;
        }
    }
}
