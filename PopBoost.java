package com.example.totem;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * The health part of the pop: for one minute max health is 15 hearts (30 HP), the player is healed to
 * full, gets 5 golden hearts and Regeneration II. When the minute is over everything goes back to vanilla.
 */
public final class PopBoost implements Listener {
    public static final double TARGET_MAX_HEALTH = 30.0; // 15 hearts
    public static final double GOLDEN_HEARTS_HP = 10.0;  // 5 golden hearts
    public static final int DURATION_TICKS = 1200;       // 1 minute
    public static final int REGEN_AMPLIFIER = 1;         // Regeneration II

    private final JavaPlugin plugin;
    private final NamespacedKey modifierKey;
    private final Map<UUID, BukkitTask> active = new HashMap<>();

    public PopBoost(JavaPlugin plugin) {
        this.plugin = plugin;
        this.modifierKey = new NamespacedKey(plugin, "pop_max_health");
    }

    public void apply(Player player) {
        end(player);

        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) {
            double extra = TARGET_MAX_HEALTH - max.getBaseValue();
            max.addModifier(new AttributeModifier(modifierKey, extra, AttributeModifier.Operation.ADD_NUMBER));
            player.setHealth(Math.min(max.getValue(), TARGET_MAX_HEALTH));
        }

        // Vanilla's totem absorption would later strip part of ours when it expires, so drop it first.
        player.removePotionEffect(PotionEffectType.ABSORPTION);
        player.setAbsorptionAmount(GOLDEN_HEARTS_HP);
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, DURATION_TICKS, REGEN_AMPLIFIER, false, false, true));

        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> end(player), DURATION_TICKS);
        active.put(player.getUniqueId(), task);
    }

    /** Ends the boost now: max health back to vanilla, golden hearts gone. */
    public void end(Player player) {
        BukkitTask task = active.remove(player.getUniqueId());
        boolean wasActive = task != null;
        if (task != null) {
            task.cancel();
        }
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) {
            boolean removed = false;
            for (AttributeModifier modifier : max.getModifiers()) {
                if (modifier.getKey().equals(modifierKey)) {
                    max.removeModifier(modifier);
                    removed = true;
                }
            }
            if (removed && player.getHealth() > max.getValue()) {
                player.setHealth(max.getValue());
            }
        }
        if (wasActive && !player.hasPotionEffect(PotionEffectType.ABSORPTION)) {
            player.setAbsorptionAmount(0.0);
        }
    }

    public void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            end(player);
        }
        active.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        end(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        end(event.getEntity());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // Clears a leftover modifier if the server crashed mid-boost.
        end(event.getPlayer());
    }
}
