package com.example.totem;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class GiveTotemCommand implements CommandExecutor {
    private final TotemItem totem;

    public GiveTotemCommand(TotemItem totem) {
        this.totem = totem;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Player target;
        if (args.length != 0) {
            target = Bukkit.getPlayerExact(args[0]);
        } else {
            target = sender instanceof Player p ? p : null;
        }
        if (target == null) {
            String msg = args.length == 0 ? "Usage: /" + label + " <player>" : "Player not found: " + args[0];
            sender.sendMessage(Component.text(msg, NamedTextColor.RED));
            return true;
        }
        Map<Integer, ItemStack> leftover = target.getInventory().addItem(totem.create());
        for (ItemStack stack : leftover.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), stack);
        }
        String name = args.length > 0 ? args[0] : "yourself";
        sender.sendMessage(Component.text("Gave a Totem Of Life to " + name + ".", NamedTextColor.GREEN));
        return true;
    }
}
