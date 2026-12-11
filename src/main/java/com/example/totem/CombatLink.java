package com.example.totem;

import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;

/** Reads the CombatSystem plugin's combat timer (if it is installed). */
public final class CombatLink {
    public static final String COMBAT_UNTIL_KEY = "combatsystem_combat_until";

    public boolean isInCombat(Player player) {
        long now = System.currentTimeMillis();
        for (MetadataValue value : player.getMetadata(COMBAT_UNTIL_KEY)) {
            if (value.asLong() > now) {
                return true;
            }
        }
        return false;
    }
}
