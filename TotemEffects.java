package com.example.totem;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Gives Resistance I to anyone holding a ready Totem of Life. */
public final class TotemEffects implements Runnable {
    public static final int DURATION_TICKS = 15;

    private final TotemItem totem;

    public TotemEffects(TotemItem totem) {
        this.totem = totem;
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
            if (!totem.isReady(held)) {
                continue;
            }
            player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, DURATION_TICKS, 0, false, false, true));
        }
    }
}
