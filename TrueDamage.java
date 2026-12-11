package com.example.totem;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

/** Damage that ignores armor, enchantments, resistance and absorption. */
public final class TrueDamage {
    private TrueDamage() {
    }

    /**
     * Deals {@code amount} health points (2 per heart) of true damage.
     *
     * A tiny normal hit goes first so other plugins can still cancel it (PvP off, claims) and so the
     * hurt animation / kill credit are set. If that hit lands, the rest is taken straight off the health.
     * A lethal amount goes through the normal damage path so totems and death hooks still fire.
     *
     * @return true if the hit landed (false if it was cancelled, blocked, or the target was already dead)
     */
    public static boolean deal(LivingEntity target, double amount, Entity source) {
        if (target.isDead()) {
            return false;
        }
        double before = target.getHealth() + target.getAbsorptionAmount();
        target.setNoDamageTicks(0);
        if (source != null) {
            target.damage(0.01, source);
        } else {
            target.damage(0.01);
        }
        if (target.isDead()) {
            return true;
        }
        double after = target.getHealth() + target.getAbsorptionAmount();
        if (after >= before) {
            return false; // the hit was cancelled or fully blocked
        }
        double health = target.getHealth();
        if (health - amount <= 0.0) {
            target.setNoDamageTicks(0);
            if (source != null) {
                target.damage(10000.0, source);
            } else {
                target.damage(10000.0);
            }
            return true;
        }
        target.setHealth(health - amount);
        return true;
    }
}
