package com.example.totem;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Tracks who owns each Totem of Life. Whenever a totem ends up in the inventory of someone who is not
 * its recorded owner (pickup, trade, command, death transfer...) the owner is updated and the cooldown
 * is reset, both on the item and on the client-side item cooldown.
 */
public final class TotemOwnership implements Runnable, Listener {
    private final JavaPlugin plugin;
    private final TotemItem totem;

    public TotemOwnership(JavaPlugin plugin, TotemItem totem) {
        this.plugin = plugin;
        this.totem = totem;
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            scan(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        scan(event.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!totem.isTotemOfLife(event.getItem().getItemStack())) {
            return;
        }
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                scan(player);
            }
        });
    }

    private void scan(Player player) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (stack == null || !totem.isTotemOfLife(stack)) {
                continue;
            }
            ItemStack updated = totem.claim(stack, player.getUniqueId());
            if (updated == null) {
                continue;
            }
            boolean wasCoolingDown = !totem.isReady(stack);
            inv.setItem(slot, updated);
            if (wasCoolingDown && totem.isReady(updated)) {
                player.setCooldown(Material.TOTEM_OF_UNDYING, 0);
            }
        }
    }
}
