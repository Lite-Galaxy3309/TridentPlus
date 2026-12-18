package com.minecraftwork.tridentplus;

import org.bukkit.configuration.file.FileConfiguration;

/**
 * Parsed and clamped plugin settings. All values are refreshed on /tridentplus reload.
 */
public final class Settings {

    private final TridentPlusPlugin plugin;

    private double damageMultiplier;
    private double velocityMultiplier;
    private double meleeDamageBonus;

    private int maxHits;
    private double orbitDamage;
    private int hitCooldownTicks;
    private int maxOrbitTicks;
    private double orbitRadius;
    private double orbitHeight;
    private double angularSpeed;
    private double hitRadius;
    private double hitHeight;
    private boolean affectPlayers;
    private boolean ignoreArmorStands;
    private boolean resetInvulnerability;
    private double knockback;
    private double returnSpeed;
    private int maxFlightTicks;

    public Settings(TridentPlusPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration config = plugin.getConfig();

        damageMultiplier = clamp(config.getDouble("enhanced.damage-multiplier", 1.5D), 1.0D, 10.0D);
        velocityMultiplier = clamp(config.getDouble("enhanced.velocity-multiplier", 1.35D), 1.0D, 5.0D);
        meleeDamageBonus = clamp(config.getDouble("enhanced.melee-damage-bonus", 2.0D), 0.0D, 50.0D);

        maxHits = (int) clamp(config.getInt("orbit.max-hits", 10), 1, 100);
        orbitDamage = clamp(config.getDouble("orbit.damage-per-hit", 8.0D), 0.0D, 100.0D);
        hitCooldownTicks = (int) clamp(config.getInt("orbit.hit-cooldown-ticks", 8), 1, 200);
        maxOrbitTicks = (int) clamp(config.getInt("orbit.max-duration-ticks", 200), 20, 20 * 60 * 5);
        orbitRadius = clamp(config.getDouble("orbit.radius", 2.35D), 0.8D, 10.0D);
        orbitHeight = clamp(config.getDouble("orbit.height", 1.15D), 0.0D, 5.0D);
        angularSpeed = clamp(config.getDouble("orbit.angular-speed", 0.28D), 0.01D, 1.0D);
        hitRadius = clamp(config.getDouble("orbit.hit-radius", 4.0D), 0.2D, 8.0D);
        hitHeight = clamp(config.getDouble("orbit.hit-height", 3.0D), 0.2D, 8.0D);
        affectPlayers = config.getBoolean("orbit.affect-other-players", false);
        ignoreArmorStands = config.getBoolean("orbit.ignore-armor-stands", true);
        resetInvulnerability = config.getBoolean("orbit.reset-invulnerability", true);
        knockback = clamp(config.getDouble("orbit.knockback", 0.25D), 0.0D, 3.0D);

        returnSpeed = clamp(config.getDouble("return.speed", 1.15D), 0.1D, 5.0D);
        maxFlightTicks = (int) clamp(config.getInt("return.max-flight-ticks", 100), 10, 20 * 60);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public double damageMultiplier() {
        return damageMultiplier;
    }

    public double velocityMultiplier() {
        return velocityMultiplier;
    }

    public double meleeDamageBonus() {
        return meleeDamageBonus;
    }

    public int maxHits() {
        return maxHits;
    }

    public double orbitDamage() {
        return orbitDamage;
    }

    public int hitCooldownTicks() {
        return hitCooldownTicks;
    }

    public int maxOrbitTicks() {
        return maxOrbitTicks;
    }

    public double orbitRadius() {
        return orbitRadius;
    }

    public double orbitHeight() {
        return orbitHeight;
    }

    public double angularSpeed() {
        return angularSpeed;
    }

    public double hitRadius() {
        return hitRadius;
    }

    public double hitHeight() {
        return hitHeight;
    }

    public boolean affectPlayers() {
        return affectPlayers;
    }

    public boolean ignoreArmorStands() {
        return ignoreArmorStands;
    }

    public boolean resetInvulnerability() {
        return resetInvulnerability;
    }

    public double knockback() {
        return knockback;
    }

    public double returnSpeed() {
        return returnSpeed;
    }

    public int maxFlightTicks() {
        return maxFlightTicks;
    }
}
