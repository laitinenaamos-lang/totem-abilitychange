package com.example.totem;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;

public final class TotemListener implements Listener {
    public static final long COOLDOWN_MS = 1_800_000L;   // 30 minutes
    public static final int COOLDOWN_TICKS = 36000;      // 30 minutes
    public static final int STRENGTH_TICKS = 18000;      // 15 minutes (was 30)

    private final JavaPlugin plugin;
    private final TotemItem totem;
    private final PopBlast blast;
    private final PopSequence sequence;
    private final PopBoost boost;
    private final TotemAbilityCommand ability;

    public TotemListener(JavaPlugin plugin, TotemItem totem, PopBlast blast, PopSequence sequence, PopBoost boost,
                         TotemAbilityCommand ability) {
        this.ability = ability;
        this.plugin = plugin;
        this.totem = totem;
        this.blast = blast;
        this.sequence = sequence;
        this.boost = boost;
    }

    @EventHandler(ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        ItemStack main = inventory.getItemInMainHand();
        ItemStack off = inventory.getItemInOffHand();
        boolean inMain = main.getType() == Material.TOTEM_OF_UNDYING;
        ItemStack used;
        if (inMain) {
            used = main;
        } else if (off.getType() == Material.TOTEM_OF_UNDYING) {
            used = off;
        } else {
            return;
        }
        if (!totem.isTotemOfLife(used)) {
            return;
        }

        // Changed owners since the last scan? Then it is a fresh totem: no cooldown.
        ItemStack claimed = totem.claim(used, player.getUniqueId());
        if (claimed != null) {
            used = claimed;
        }

        if (!totem.isReady(used)) {
            event.setCancelled(true);
            return;
        }
        ItemStack replacement = totem.withCooldown(used, System.currentTimeMillis() + COOLDOWN_MS);
        announce(player);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            if (inMain) {
                inventory.setItemInMainHand(replacement);
            } else {
                inventory.setItemInOffHand(replacement);
            }
            blast.unleash(player);
            afterglow(player);
            sequence.start(player);
            player.setCooldown(Material.TOTEM_OF_UNDYING, COOLDOWN_TICKS);
        }, 1L);
    }

    private void afterglow(Player player) {
        player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, STRENGTH_TICKS, 0, false, false, true));
        boost.apply(player);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        boolean hadTotem = false;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && totem.isTotemOfLife(stack)) {
                hadTotem = true;
                break;
            }
        }
        Player killer = player.getKiller();
        if (hadTotem && killer != null && !killer.getUniqueId().equals(player.getUniqueId())) {
            announceClaim(killer, player);
        }

        // Every death resets the cooldown, no matter who ends up with the totem.
        List<ItemStack> drops = event.getDrops();
        for (int i = 0; i < drops.size(); i++) {
            ItemStack drop = drops.get(i);
            if (totem.isTotemOfLife(drop)) {
                drops.set(i, totem.withoutCooldown(drop));
            }
        }
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (contents[slot] != null && totem.isTotemOfLife(contents[slot])) {
                inventory.setItem(slot, totem.withoutCooldown(contents[slot]));
            }
        }
        ability.resetCooldown(player.getUniqueId());
        player.setCooldown(Material.TOTEM_OF_UNDYING, 0);
    }

    private void announceClaim(Player killer, Player dead) {
        Component message = Component.text("The Totem of Life has been claimed by ", NamedTextColor.GREEN)
                .append(Component.text(killer.getName(), NamedTextColor.DARK_GREEN))
                .append(Component.text(", as the ", NamedTextColor.GREEN))
                .append(Component.text("Evoker King", NamedTextColor.DARK_GREEN))
                .append(Component.text(" found ", NamedTextColor.GREEN))
                .append(Component.text(dead.getName(), NamedTextColor.DARK_GREEN))
                .append(Component.text(" too feeble to hold on to it.", NamedTextColor.GREEN));
        Bukkit.getServer().broadcast(message);
    }

    private void announce(Player holder) {
        String attacker = attackerName(holder);
        String text = attacker != null
                ? holder.getName() + " was saved from " + attacker + " by a divine force."
                : holder.getName() + " was saved from death by a divine force.";
        Component message = Component.text(text, NamedTextColor.GREEN);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(message);
        }
    }

    private String attackerName(Player holder) {
        EntityDamageEvent last = holder.getLastDamageCause();
        if (!(last instanceof EntityDamageByEntityEvent cause)) {
            return null;
        }
        Entity damager = cause.getDamager();
        Entity source = damager;
        if (damager instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Entity shooterEntity) {
                source = shooterEntity;
            }
        }
        return source.getName();
    }
}
