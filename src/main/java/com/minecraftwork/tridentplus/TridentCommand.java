package com.minecraftwork.tridentplus;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * Small administrative command used for testing and for handing out the item.
 */
public final class TridentCommand implements CommandExecutor, TabCompleter {

    private final TridentPlusPlugin plugin;

    public TridentCommand(TridentPlusPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("tridentplus.admin")) {
            sender.sendMessage("§c你没有权限使用该命令。");
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("§bTridentPlus §7- 强化三叉戟");
            sender.sendMessage("§7/" + label + " give [玩家] §8- 获取强化三叉戟");
            sender.sendMessage("§7/" + label + " reload §8- 重载配置和配方");
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("give")) {
            Player target;
            if (args.length >= 2) {
                target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage("§c找不到在线玩家: " + args[1]);
                    return true;
                }
            } else if (sender instanceof Player player) {
                target = player;
            } else {
                sender.sendMessage("§c控制台请指定玩家: /" + label + " give <玩家>");
                return true;
            }

            ItemStack item = plugin.items().create();
            HashMap<Integer, ItemStack> leftover = target.getInventory().addItem(item);
            if (!leftover.isEmpty()) {
                for (ItemStack stack : leftover.values()) {
                    target.getWorld().dropItemNaturally(target.getLocation(), stack);
                }
                target.sendMessage("§e背包已满，强化三叉戟掉落在你脚边。");
            }
            target.sendMessage("§b已获得强化三叉戟。");
            if (sender != target) {
                sender.sendMessage("§a已给予 " + target.getName() + " 一把强化三叉戟。");
            }
            return true;
        }

        if (sub.equals("reload")) {
            plugin.reloadPlugin();
            sender.sendMessage("§aTridentPlus 配置与配方已重载。");
            return true;
        }

        sender.sendMessage("§c未知子命令。用法: /" + label + " <give|reload>");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> result = new ArrayList<>();
        if (!sender.hasPermission("tridentplus.admin")) {
            return result;
        }

        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String option : List.of("give", "reload")) {
                if (option.startsWith(prefix)) {
                    result.add(option);
                }
            }
            return result;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    result.add(player.getName());
                }
            }
        }
        return result;
    }
}
