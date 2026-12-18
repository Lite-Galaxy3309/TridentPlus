package com.minecraftwork.tridentplus;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.recipe.CraftingBookCategory;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Paper 1.20.1 enhanced trident plugin.
 */
public final class TridentPlusPlugin extends JavaPlugin {

    private Settings settings;
    private TridentItems items;
    private OrbitManager orbitManager;
    private final List<NamespacedKey> recipeKeys = new ArrayList<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();

        settings = new Settings(this);
        items = new TridentItems(this);
        orbitManager = new OrbitManager(this, settings);

        recipeKeys.clear();
        recipeKeys.add(new NamespacedKey(this, "enhanced_trident"));
        registerRecipe();

        getServer().getPluginManager().registerEvents(
                new TridentListener(this, items, orbitManager), this);

        PluginCommand command = getCommand("tridentplus");
        if (command != null) {
            TridentCommand executor = new TridentCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().warning("Command tridentplus is missing from plugin.yml.");
        }

        orbitManager.start();
        getLogger().info("TridentPlus enabled for Paper 1.20.1.");
    }

    @Override
    public void onDisable() {
        if (orbitManager != null) {
            orbitManager.shutdown();
        }
        for (NamespacedKey key : recipeKeys) {
            Bukkit.removeRecipe(key);
        }
        getLogger().info("TridentPlus disabled.");
    }

    /**
     * Registers the two-core recipe:
     * top corners are hearts of the sea, bottom corners are conduits, the four
     * edge centers are diamonds and the center is a trident.
     */
    public void registerRecipe() {
        for (NamespacedKey key : recipeKeys) {
            Bukkit.removeRecipe(key);
        }
        // Remove keys used by earlier 1.0.3 builds if this jar was hot-swapped.
        Bukkit.removeRecipe(new NamespacedKey(this, "enhanced_trident_heart"));
        Bukkit.removeRecipe(new NamespacedKey(this, "enhanced_trident_mixed"));

        addRecipe(recipeKeys.get(0), Material.HEART_OF_THE_SEA, Material.CONDUIT);
    }

    private void addRecipe(NamespacedKey key, Material topCorner, Material bottomCorner) {
        ItemStack result = items.create();
        ShapedRecipe recipe = new ShapedRecipe(key, result);
        recipe.setGroup("tridentplus:enhanced_trident");
        recipe.setCategory(CraftingBookCategory.EQUIPMENT);
        recipe.shape("ABA", "BTB", "CDC");
        recipe.setIngredient('A', new RecipeChoice.MaterialChoice(topCorner));
        recipe.setIngredient('B', new RecipeChoice.MaterialChoice(Material.DIAMOND));
        recipe.setIngredient('C', new RecipeChoice.MaterialChoice(bottomCorner));
        recipe.setIngredient('D', new RecipeChoice.MaterialChoice(Material.DIAMOND));
        recipe.setIngredient('T', new RecipeChoice.MaterialChoice(Material.TRIDENT));
        Bukkit.addRecipe(recipe);
    }

    public void reloadPlugin() {
        reloadConfig();
        settings.reload();
        registerRecipe();
    }

    public Settings settings() {
        return settings;
    }

    public TridentItems items() {
        return items;
    }

    public OrbitManager orbitManager() {
        return orbitManager;
    }
}
