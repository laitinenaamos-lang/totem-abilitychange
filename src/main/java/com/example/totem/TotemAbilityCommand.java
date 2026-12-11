package com.example.totem;

import java.util.HashMap;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class TotemAbilityCommand implements CommandExecutor {
    public static final long COOLDOWN_MS = 300_000L; // 5 minutes

    private final TotemItem totem;
    private final TotemVindicators vindicators;
    private final TotemEvoker evokers;
    private final HashMap<UUID, Long> lastUse = new HashMap<>();

    public TotemAbilityCommand(TotemItem totem, TotemVindicators vindicators, TotemEvoker evokers) {
        this.totem = totem;
        this.vindicators = vindicators;
        this.evokers = evokers;
    }

    /** Dying resets the ability cooldown too. */
    public void resetCooldown(UUID player) {
        lastUse.remove(player);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use this.", NamedTextColor.RED));
            return true;
        }
        boolean hasTotem = false;
        for (ItemStack item : player.getInventory().getContents()) {
            if (totem.isTotemOfLife(item)) {
                hasTotem = true;
                break;
            }
        }
        if (!hasTotem) {
            player.sendMessage(Component.text("You need a Totem Of Life to use this.", NamedTextColor.RED));
            return true;
        }
        long now = System.currentTimeMillis();
        Long last = lastUse.get(player.getUniqueId());
        long remaining = (last != null ? last : 0L) + COOLDOWN_MS - now;
        if (remaining > 0L) {
            long seconds = (remaining + 999L) / 1000L;
            player.sendMessage(Component.text("The ability is ready in " + seconds / 60 + "m " + seconds % 60 + "s.", NamedTextColor.RED));
            return true;
        }
        lastUse.put(player.getUniqueId(), now);
        vindicators.summon(player);
        evokers.summon(player);
        player.sendActionBar(Component.text("Two vindicators and an Evoker answer your call.", NamedTextColor.GREEN));
        return true;
    }
}
