package com.example.totem;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;

/** Freezes other people's projectiles that enter a 4 block bubble around a Totem of Life holder. */
public final class ProjectileShield implements Runnable, Listener {
    public static final double RADIUS = 4.0;
    public static final double RADIUS_SQUARED = RADIUS * RADIUS;
    public static final double SCAN_RADIUS = 12.0;
    public static final double BODY_CENTER = 0.9;
    public static final double SLOW_FALL = 0.02;

    private final TotemItem totem;

    public ProjectileShield(TotemItem totem) {
        this.totem = totem;
    }

    @Override
    public void run() {
        for (Player holder : Bukkit.getOnlinePlayers()) {
            if (!totem.isHolding(holder)) {
                continue;
            }
            Location at = holder.getLocation();
            double cx = at.getX();
            double cy = at.getY() + BODY_CENTER;
            double cz = at.getZ();
            for (Entity entity : holder.getNearbyEntities(SCAN_RADIUS, SCAN_RADIUS, SCAN_RADIUS)) {
                if (entity instanceof Projectile projectile && isAffected(projectile) && !isOwnProjectile(projectile, holder)) {
                    capture(projectile, cx, cy, cz);
                }
            }
        }
    }

    private void capture(Projectile projectile, double cx, double cy, double cz) {
        Location loc = projectile.getLocation();
        Vector velocity = projectile.getVelocity();
        double px = loc.getX() - cx;
        double py = loc.getY() - cy;
        double pz = loc.getZ() - cz;
        if (px * px + py * py + pz * pz <= RADIUS_SQUARED) {
            hold(projectile);
            return;
        }
        double vx = velocity.getX();
        double vy = velocity.getY();
        double vz = velocity.getZ();
        double a = vx * vx + vy * vy + vz * vz;
        if (a < 1.0E-9) {
            return;
        }
        double b = 2.0 * (vx * px + vy * py + vz * pz);
        double c = px * px + py * py + pz * pz - RADIUS_SQUARED;
        double discriminant = b * b - 4.0 * a * c;
        if (discriminant < 0.0) {
            return;
        }
        double t = (-b - Math.sqrt(discriminant)) / (2.0 * a);
        if (t < 0.0 || t > 1.0) {
            return;
        }
        double entry = Math.min(1.0, t + 0.02);
        projectile.teleport(new Location(loc.getWorld(),
                loc.getX() + vx * entry, loc.getY() + vy * entry, loc.getZ() + vz * entry,
                loc.getYaw(), loc.getPitch()));
        hold(projectile);
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof Projectile projectile) || !isAffected(projectile)) {
            return;
        }
        Location loc = projectile.getLocation();
        for (Player holder : Bukkit.getOnlinePlayers()) {
            if (insideField(holder, loc) && !isOwnProjectile(projectile, holder)) {
                hold(projectile);
                return;
            }
        }
    }

    private void hold(Projectile projectile) {
        projectile.setVelocity(new Vector(0.0, -SLOW_FALL, 0.0));
    }

    private boolean insideField(Player holder, Location loc) {
        if (!totem.isHolding(holder)) {
            return false;
        }
        Location at = holder.getLocation();
        double dx = loc.getX() - at.getX();
        double dy = loc.getY() - (at.getY() + BODY_CENTER);
        double dz = loc.getZ() - at.getZ();
        return dx * dx + dy * dy + dz * dz <= RADIUS_SQUARED;
    }

    private boolean isOwnProjectile(Projectile projectile, Player holder) {
        ProjectileSource shooter = projectile.getShooter();
        return shooter instanceof Player p && p.getUniqueId().equals(holder.getUniqueId());
    }

    private boolean isAffected(Projectile projectile) {
        return !(projectile instanceof FishHook) && !(projectile instanceof Firework);
    }
}
