package com.example.totem;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class TotemOfLifePlugin extends JavaPlugin {
    private PopSequence sequence;
    private PopBoost boost;
    private TotemEvoker evokers;

    @Override
    public void onEnable() {
        TotemItem totem = new TotemItem(this);
        ProjectileShield shield = new ProjectileShield(totem);
        PopBlast blast = new PopBlast(this);
        CooldownDisplay cooldown = new CooldownDisplay(totem, new CombatLink());
        TotemVindicators vindicators = new TotemVindicators(this);
        TotemOwnership ownership = new TotemOwnership(this, totem);
        this.sequence = new PopSequence(this);
        this.boost = new PopBoost(this);

        PluginManager events = getServer().getPluginManager();
        events.registerEvents(shield, this);
        events.registerEvents(blast, this);
        this.evokers = new TotemEvoker(this);
        TotemAbilityCommand abilityCommand = new TotemAbilityCommand(totem, vindicators, evokers);
        events.registerEvents(new TotemListener(this, totem, blast, sequence, boost, abilityCommand), this);
        events.registerEvents(evokers, this);
        events.registerEvents(boost, this);
        events.registerEvents(sequence, this);
        events.registerEvents(ownership, this); // before the cooldown display so a join claims first
        events.registerEvents(cooldown, this);
        events.registerEvents(new ItemGuard(totem), this);
        events.registerEvents(vindicators, this);

        PluginCommand give = getCommand("givetotem");
        if (give != null) {
            give.setExecutor(new GiveTotemCommand(totem));
        }
        PluginCommand ability = getCommand("totemability1");
        if (ability != null) {
            ability.setExecutor(abilityCommand);
        }

        getServer().getScheduler().runTaskTimer(this, shield, 1L, 1L);
        getServer().getScheduler().runTaskTimer(this, new TotemEffects(totem), 0L, 5L);
        getServer().getScheduler().runTaskTimer(this, ownership, 5L, 5L);
        getServer().getScheduler().runTaskTimer(this, cooldown, 20L, 20L);
        getServer().getScheduler().runTaskTimer(this, vindicators, 20L, 10L);
        getServer().getScheduler().runTaskTimer(this, evokers, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (evokers != null) {
            evokers.shutdown();
        }
        if (sequence != null) {
            sequence.shutdown();
        }
        if (boost != null) {
            boost.shutdown();
        }
    }
}
