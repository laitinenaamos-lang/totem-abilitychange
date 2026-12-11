package com.example.totem;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** Shows the recharge timer in the action bar and restores the item cooldown on join. */
public final class CooldownDisplay implements Runnable, Listener {
    private final TotemItem totem;
    private final CombatLink combat;

    public CooldownDisplay(TotemItem totem, CombatLink combat) {
        this.totem = totem;
        this.combat = combat;
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = player.getInventory();
            ItemStack held;
            if (totem.isTotemOfLife(inv.getItemInMainHand())) {
                held = inv.getItemInMainHand();
            } else if (totem.isTotemOfLife(inv.getItemInOffHand())) {
                held = inv.getItemInOffHand();
            } else {
                continue;
            }
            long remaining = totem.remainingMs(held);
            if (remaining <= 0L || combat.isInCombat(player)) {
                continue;
            }
            long seconds = (remaining + 999L) / 1000L;
            String text = String.format("Totem Of Life recharging: %d:%02d", seconds / 60, seconds % 60);
            player.sendActionBar(Component.text(text, NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        long remaining = 0L;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || !totem.isTotemOfLife(stack)) {
                continue;
            }
            remaining = Math.max(remaining, totem.remainingMs(stack));
        }
        if (remaining > 0L) {
            player.setCooldown(Material.TOTEM_OF_UNDYING, (int) (remaining / 50L));
        }
    }
}
