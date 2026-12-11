package com.example.totem;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/** Everything that goes off around the holder when the totem pops: TNT ring, warden beam, launch. */
public final class PopBlast implements Listener {
    public static final int TNT_COUNT = 5;
    public static final double RING_RADIUS = 3.0;
    public static final int FUSE_TICKS = 10;
    public static final float TNT_POWER = 2.5f;
    public static final double BLAST_RADIUS = 5.0;
    public static final double TNT_DAMAGE = 5.0;
    public static final int BEAM_RANGE = 45; // 3x the old 15
    public static final double BEAM_WIDTH = 1.5;
    public static final double BEAM_DAMAGE = 4.0; // true damage, 2 hearts

    public static final int CREEPER_COUNT = 3;
    public static final double CREEPER_DISTANCE = 2.0;
    public static final int CREEPER_FUSE_TICKS = 10;       // 0.5 seconds
    public static final double CREEPER_DAMAGE_CAP = 6.0;   // 3 hearts

    private final NamespacedKey tntKey;
    private final NamespacedKey creeperKey;

    public PopBlast(Plugin plugin) {
        this.tntKey = new NamespacedKey(plugin, "popblast_tnt");
        this.creeperKey = new NamespacedKey(plugin, "popblast_creeper");
    }

    public void unleash(Player holder) {
        tnt(holder);
        creepers(holder);
        beam(holder);
    }

    /** Three charged creepers, 120 degrees apart, 2 blocks out. They blow up half a second after the pop. */
    private void creepers(Player holder) {
        World world = holder.getWorld();
        Location center = holder.getLocation();
        double phase = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2);
        for (int i = 0; i < CREEPER_COUNT; i++) {
            double angle = phase + i * (Math.PI * 2 / CREEPER_COUNT);
            Location spot = new Location(world,
                    center.getX() + Math.cos(angle) * CREEPER_DISTANCE,
                    center.getY(),
                    center.getZ() + Math.sin(angle) * CREEPER_DISTANCE,
                    (float) Math.toDegrees(angle) + 90.0f, 0.0f);
            Creeper creeper = world.spawn(spot, Creeper.class, c -> {
                c.setPowered(true);
                c.setAI(false);
                c.setInvulnerable(true);
                c.setPersistent(false);
                c.setMaxFuseTicks(CREEPER_FUSE_TICKS);
                c.setFuseTicks(0);
                c.getPersistentDataContainer().set(creeperKey, PersistentDataType.STRING, holder.getUniqueId().toString());
            });
            creeper.ignite();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCreeperExplode(EntityExplodeEvent event) {
        if (event.getEntity() instanceof Creeper creeper
                && creeper.getPersistentDataContainer().has(creeperKey, PersistentDataType.STRING)) {
            event.blockList().clear();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreeperDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Creeper creeper)) {
            return;
        }
        String owner = creeper.getPersistentDataContainer().get(creeperKey, PersistentDataType.STRING);
        if (owner == null) {
            return;
        }
        if (event.getEntity().getUniqueId().toString().equals(owner)) {
            event.setCancelled(true);
            return;
        }
        if (event.getDamage() > CREEPER_DAMAGE_CAP) {
            event.setDamage(CREEPER_DAMAGE_CAP);
        }
    }

    private void tnt(Player holder) {
        World world = holder.getWorld();
        Location center = holder.getLocation();
        double phase = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2);
        for (int i = 0; i < TNT_COUNT; i++) {
            double angle = phase + i * (Math.PI * 2 / TNT_COUNT);
            Location spot = new Location(world,
                    center.getX() + Math.cos(angle) * RING_RADIUS,
                    center.getY() + 0.5,
                    center.getZ() + Math.sin(angle) * RING_RADIUS,
                    0.0f, 0.0f);
            TNTPrimed tnt = world.spawn(spot, TNTPrimed.class);
            tnt.setSource(holder);
            tnt.setFuseTicks(FUSE_TICKS);
            tnt.setYield(TNT_POWER);
            tnt.setIsIncendiary(false);
            tnt.getPersistentDataContainer().set(tntKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof TNTPrimed tnt
                && tnt.getPersistentDataContainer().has(tntKey, PersistentDataType.BYTE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (!(event.getEntity() instanceof TNTPrimed tnt)
                || !tnt.getPersistentDataContainer().has(tntKey, PersistentDataType.BYTE)) {
            return;
        }
        event.blockList().clear();
        Entity owner = tnt.getSource();
        Location center = tnt.getLocation();
        for (Entity entity : tnt.getNearbyEntities(BLAST_RADIUS, BLAST_RADIUS, BLAST_RADIUS)) {
            if (!(entity instanceof LivingEntity living) || entity instanceof ArmorStand) {
                continue;
            }
            if (owner != null && living.getUniqueId().equals(owner.getUniqueId())) {
                continue;
            }
            if (living.getLocation().distanceSquared(center) > BLAST_RADIUS * BLAST_RADIUS) {
                continue;
            }
            living.setNoDamageTicks(0);
            if (owner != null) {
                living.damage(TNT_DAMAGE, owner);
            } else {
                living.damage(TNT_DAMAGE);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        if (event.getRemover() instanceof TNTPrimed tnt
                && tnt.getPersistentDataContainer().has(tntKey, PersistentDataType.BYTE)) {
            event.setCancelled(true);
        }
    }

    private void beam(Player holder) {
        World world = holder.getWorld();
        Location eye = holder.getEyeLocation();
        Vector look = eye.getDirection();
        double length = BEAM_RANGE;
        Block block = holder.getTargetBlockExact(BEAM_RANGE);
        if (block != null) {
            Location spot = block.getLocation();
            double dx = spot.getX() + 0.5 - eye.getX();
            double dy = spot.getY() + 0.5 - eye.getY();
            double dz = spot.getZ() + 0.5 - eye.getZ();
            length = Math.min(length, Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        world.playSound(eye, Sound.ENTITY_WARDEN_SONIC_BOOM, 3.0f, 1.0f);
        for (double step = 1.0; step <= length; step += 1.0) {
            Location spot = new Location(world,
                    eye.getX() + look.getX() * step,
                    eye.getY() + look.getY() * step,
                    eye.getZ() + look.getZ() * step,
                    0.0f, 0.0f);
            world.spawnParticle(Particle.SONIC_BOOM, spot, 1, 0.0, 0.0, 0.0, 0.0);
        }
        for (Entity entity : holder.getNearbyEntities(BEAM_RANGE, BEAM_RANGE, BEAM_RANGE)) {
            if (!(entity instanceof LivingEntity living) || living.getUniqueId().equals(holder.getUniqueId())) {
                continue;
            }
            Location at = living.getLocation();
            double vx = at.getX() - eye.getX();
            double vy = at.getY() + 0.9 - eye.getY();
            double vz = at.getZ() - eye.getZ();
            double along = vx * look.getX() + vy * look.getY() + vz * look.getZ();
            if (along < 0.0 || along > length) {
                continue;
            }
            double px = vx - look.getX() * along;
            double py = vy - look.getY() * along;
            double pz = vz - look.getZ() * along;
            if (px * px + py * py + pz * pz > BEAM_WIDTH * BEAM_WIDTH) {
                continue;
            }
            TrueDamage.deal(living, BEAM_DAMAGE, holder);
        }
    }
}
