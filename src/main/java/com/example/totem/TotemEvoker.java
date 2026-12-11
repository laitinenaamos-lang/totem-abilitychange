package com.example.totem;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Evoker;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Spellcaster;
import org.bukkit.entity.Vex;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * The Evoker that /totemability1 summons next to the two vindicators.
 *
 * It keeps a purple glowing totem one block above its head and a force field of {@link #FIELD_RADIUS} blocks around
 * itself alive with it. While the totem is whole the evoker cannot be hurt; hitting the totem
 * {@link #HITS_TO_BREAK} times breaks it, the force field falls with it and the evoker dies.
 */
public final class TotemEvoker implements Listener, Runnable {
    public static final double FIELD_RADIUS = 5.0;
    public static final double FIELD_RADIUS_SQUARED = FIELD_RADIUS * FIELD_RADIUS;
    public static final double FOLLOW_DISTANCE = 8.0;
    public static final double TELEPORT_DISTANCE = 32.0;
    public static final int HITS_TO_BREAK = 3;
    /** Two full rows of hearts. */
    public static final double MAX_HEALTH = 40.0;
    public static final double TOTEM_HEIGHT_ABOVE_HEAD = 1.0;
    /** Width and height of a swimming player's hitbox. */
    public static final float HITBOX_SIZE = 0.6f;
    public static final int HIT_GAP_TICKS = 8;
    public static final double TARGET_RANGE = 24.0;

    private final JavaPlugin plugin;
    private final NamespacedKey ownerKey;
    private final NamespacedKey partKey;
    private final HashMap<UUID, Guard> guards = new HashMap<>();

    private static final class Guard {
        final UUID owner;
        final Evoker evoker;
        ItemDisplay totem;
        Interaction hitbox;
        int hits;
        int age;
        int lastHit = -1000;
        long lastAttackStamp = -1L;
        boolean breaking;

        Guard(UUID owner, Evoker evoker) {
            this.owner = owner;
            this.evoker = evoker;
        }
    }

    public TotemEvoker(JavaPlugin plugin) {
        this.plugin = plugin;
        this.ownerKey = new NamespacedKey(plugin, "evoker_owner");
        this.partKey = new NamespacedKey(plugin, "evoker_totem_part");
    }

    // ---------------------------------------------------------------- summoning

    public void summon(Player owner) {
        Guard old = guards.remove(owner.getUniqueId());
        if (old != null) {
            discard(old);
        }
        World world = owner.getWorld();
        Location at = owner.getLocation();
        Location spot = new Location(world, at.getX() + 1.5, at.getY(), at.getZ(), at.getYaw(), at.getPitch());
        String ownerId = owner.getUniqueId().toString();
        Evoker evoker = world.spawn(spot, Evoker.class, e -> {
            e.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, ownerId);
            e.setPersistent(false);
            e.setRemoveWhenFarAway(false);
            e.setCanPickupItems(false);
            AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) {
                max.setBaseValue(MAX_HEALTH);
            }
            e.setHealth(MAX_HEALTH);
            e.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, true, true));
            AttributeInstance range = e.getAttribute(Attribute.FOLLOW_RANGE);
            if (range != null) {
                range.setBaseValue(TARGET_RANGE + 8.0);
            }
        });
        Guard guard = new Guard(owner.getUniqueId(), evoker);
        spawnTotem(guard, ownerId);
        guards.put(owner.getUniqueId(), guard);
        retarget(guard, owner);
    }

    private double totemCenterY(Evoker evoker) {
        return evoker.getLocation().getY() + evoker.getHeight() + TOTEM_HEIGHT_ABOVE_HEAD;
    }

    private void spawnTotem(Guard guard, String ownerId) {
        Evoker evoker = guard.evoker;
        Location base = evoker.getLocation();
        World world = base.getWorld();
        double centerY = totemCenterY(evoker);
        guard.totem = world.spawn(new Location(world, base.getX(), centerY, base.getZ()), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.TOTEM_OF_UNDYING));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.setTeleportDuration(2);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.fromRGB(170, 0, 255));
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f(1.2f, 1.2f, 1.2f), new AxisAngle4f()));
            d.getPersistentDataContainer().set(partKey, PersistentDataType.STRING, ownerId);
        });
        guard.hitbox = world.spawn(new Location(world, base.getX(), centerY - HITBOX_SIZE / 2.0, base.getZ()), Interaction.class, i -> {
            i.setInteractionWidth(HITBOX_SIZE);
            i.setInteractionHeight(HITBOX_SIZE);
            i.setResponsive(true);
            i.setPersistent(false);
            i.getPersistentDataContainer().set(partKey, PersistentDataType.STRING, ownerId);
        });
    }

    // ---------------------------------------------------------------- per-tick upkeep

    @Override
    public void run() {
        Iterator<Map.Entry<UUID, Guard>> it = guards.entrySet().iterator();
        while (it.hasNext()) {
            Guard guard = it.next().getValue();
            Player owner = Bukkit.getPlayer(guard.owner);
            if (!guard.evoker.isValid()) {
                // the evoker is gone (killed by an admin, the void...): its totem and field go with it
                if (guard.totem != null && guard.totem.isValid() && !guard.breaking) {
                    beaconDeactivate(guard.totem.getLocation());
                }
                removeParts(guard);
                it.remove();
                continue;
            }
            if (owner == null || !owner.isOnline() || owner.isDead()) {
                discard(guard);
                it.remove();
                continue;
            }
            guard.age++;
            upkeep(guard, owner);
        }
    }

    private void upkeep(Guard guard, Player owner) {
        Evoker evoker = guard.evoker;

        // always chanting: the arms stay up
        evoker.setSpell(Spellcaster.Spell.SUMMON_VEX);

        // the totem and its hitbox hover one block above the head and follow it
        Location at = evoker.getLocation();
        double centerY = totemCenterY(evoker);
        World world = at.getWorld();
        if (guard.totem != null && guard.totem.isValid()) {
            guard.totem.teleport(new Location(world, at.getX(), centerY, at.getZ()));
        }
        if (guard.hitbox != null && guard.hitbox.isValid()) {
            guard.hitbox.teleport(new Location(world, at.getX(), centerY - HITBOX_SIZE / 2.0, at.getZ()));
            pollHitboxAttack(guard);
        }

        freezeProjectiles(evoker, owner);

        if (guard.age % 3 == 0) {
            drawField(evoker, guard.age);
        }
        if (guard.age % 10 == 0) {
            follow(evoker, owner);
            retarget(guard, owner);
        }
    }

    /** Fallback in case the attack event does not fire for the hitbox: its last recorded attack counts as a hit. */
    private void pollHitboxAttack(Guard guard) {
        Interaction.PreviousInteraction last = guard.hitbox.getLastAttack();
        if (last == null || last.getTimestamp() == guard.lastAttackStamp) {
            return;
        }
        guard.lastAttackStamp = last.getTimestamp();
        Player attacker = last.getPlayer() == null ? null : last.getPlayer().getPlayer();
        if (attacker != null) {
            registerHit(guard, attacker);
        }
    }

    private void follow(Evoker evoker, Player owner) {
        Location from = evoker.getLocation();
        Location to = owner.getLocation();
        if (!from.getWorld().equals(to.getWorld()) || from.distanceSquared(to) > TELEPORT_DISTANCE * TELEPORT_DISTANCE) {
            evoker.teleport(to.clone().add(1.5, 0.0, 0.0));
            return;
        }
        if (from.distanceSquared(to) > FOLLOW_DISTANCE * FOLLOW_DISTANCE) {
            evoker.getPathfinder().moveTo(to, 1.2);
        }
    }

    private void retarget(Guard guard, Player owner) {
        Evoker evoker = guard.evoker;
        Location at = evoker.getLocation();
        Player best = null;
        double bestDistance = TARGET_RANGE * TARGET_RANGE;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getUniqueId().equals(owner.getUniqueId()) || player.isDead()) {
                continue;
            }
            GameMode mode = player.getGameMode();
            if (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) {
                continue;
            }
            Location where = player.getLocation();
            if (!where.getWorld().equals(at.getWorld())) {
                continue;
            }
            double distance = where.distanceSquared(at);
            if (distance < bestDistance) {
                best = player;
                bestDistance = distance;
            }
        }
        evoker.setTarget(best);
    }

    // ---------------------------------------------------------------- force field

    private void drawField(Evoker evoker, int age) {
        Location c = evoker.getLocation().add(0.0, 1.0, 0.0);
        World world = c.getWorld();
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(150, 50, 230), 1.2f);
        int points = 72;
        double golden = Math.PI * (3.0 - Math.sqrt(5.0));
        double spin = age * 0.03;
        for (int i = 0; i < points; i++) {
            double y = 1.0 - (i / (double) (points - 1)) * 2.0;
            double ring = Math.sqrt(Math.max(0.0, 1.0 - y * y));
            double theta = golden * i + spin;
            world.spawnParticle(Particle.DUST,
                    c.getX() + Math.cos(theta) * ring * FIELD_RADIUS,
                    c.getY() + y * FIELD_RADIUS,
                    c.getZ() + Math.sin(theta) * ring * FIELD_RADIUS,
                    1, 0.0, 0.0, 0.0, 0.0, dust);
        }
    }

    /** Freezes every projectile (except the owner's) that enters the field, like the holder's own bubble does. */
    private void freezeProjectiles(Evoker evoker, Player owner) {
        Location at = evoker.getLocation();
        double cx = at.getX();
        double cy = at.getY() + 1.0;
        double cz = at.getZ();
        for (Entity entity : evoker.getNearbyEntities(FIELD_RADIUS + 8.0, FIELD_RADIUS + 8.0, FIELD_RADIUS + 8.0)) {
            if (!(entity instanceof Projectile projectile) || !isAffected(projectile) || isOwners(projectile, owner)) {
                continue;
            }
            Location loc = projectile.getLocation();
            Vector v = projectile.getVelocity();
            double px = loc.getX() - cx;
            double py = loc.getY() - cy;
            double pz = loc.getZ() - cz;
            if (px * px + py * py + pz * pz <= FIELD_RADIUS_SQUARED) {
                hold(projectile);
                continue;
            }
            double a = v.lengthSquared();
            if (a < 1.0E-9) {
                continue;
            }
            double b = 2.0 * (v.getX() * px + v.getY() * py + v.getZ() * pz);
            double c = px * px + py * py + pz * pz - FIELD_RADIUS_SQUARED;
            double disc = b * b - 4.0 * a * c;
            if (disc < 0.0) {
                continue;
            }
            double t = (-b - Math.sqrt(disc)) / (2.0 * a);
            if (t < 0.0 || t > 1.0) {
                continue;
            }
            double entry = Math.min(1.0, t + 0.02);
            projectile.teleport(new Location(loc.getWorld(),
                    loc.getX() + v.getX() * entry, loc.getY() + v.getY() * entry, loc.getZ() + v.getZ() * entry,
                    loc.getYaw(), loc.getPitch()));
            hold(projectile);
        }
    }

    private void hold(Projectile projectile) {
        projectile.setVelocity(new Vector(0.0, -ProjectileShield.SLOW_FALL, 0.0));
    }

    private boolean isAffected(Projectile projectile) {
        return !(projectile instanceof FishHook) && !(projectile instanceof Firework);
    }

    private boolean isOwners(Projectile projectile, Player owner) {
        ProjectileSource shooter = projectile.getShooter();
        return shooter instanceof Player p && p.getUniqueId().equals(owner.getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof Projectile projectile) || !isAffected(projectile)) {
            return;
        }
        Location loc = projectile.getLocation();
        for (Guard guard : guards.values()) {
            Location at = guard.evoker.getLocation();
            if (!at.getWorld().equals(loc.getWorld())) {
                continue;
            }
            double dx = loc.getX() - at.getX();
            double dy = loc.getY() - (at.getY() + 1.0);
            double dz = loc.getZ() - at.getZ();
            if (dx * dx + dy * dy + dz * dz > FIELD_RADIUS_SQUARED) {
                continue;
            }
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player p && p.getUniqueId().equals(guard.owner)) {
                continue;
            }
            hold(projectile);
            return;
        }
    }

    // ---------------------------------------------------------------- hits

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAttack(PrePlayerAttackEntityEvent event) {
        Entity target = event.getAttackedEntity();
        Player attacker = event.getPlayer();
        if (target instanceof Interaction) {
            String ownerId = target.getPersistentDataContainer().get(partKey, PersistentDataType.STRING);
            if (ownerId == null) {
                return;
            }
            event.setCancelled(true); // no normal hit sound
            Guard guard = guards.get(UUID.fromString(ownerId));
            if (guard != null) {
                registerHit(guard, attacker);
            }
            return;
        }
        if (target instanceof Evoker evoker && evoker.getPersistentDataContainer().has(ownerKey, PersistentDataType.STRING)) {
            Guard guard = guardOf(evoker);
            if (guard == null || guard.breaking) {
                return;
            }
            event.setCancelled(true); // the evoker itself cannot be hurt: no normal hit sound, just an anvil
            anvil(evoker);
        }
    }

    private void registerHit(Guard guard, Player attacker) {
        if (guard.breaking || attacker.getUniqueId().equals(guard.owner)) {
            return;
        }
        if (guard.age - guard.lastHit < HIT_GAP_TICKS) {
            return;
        }
        guard.lastHit = guard.age;
        guard.hits++;
        Location totem = guard.totem.getLocation();
        World world = totem.getWorld();
        world.playSound(totem, Sound.ENTITY_PLAYER_HURT, SoundCategory.HOSTILE, 1.0f, 1.3f);
        world.playSound(totem, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.HOSTILE, 1.0f, 1.0f);
        anvil(guard.evoker);
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, totem, 15, 0.2, 0.2, 0.2, 0.2);
        if (guard.hits >= HITS_TO_BREAK) {
            breakTotem(guard, attacker);
        } else {
            attacker.sendActionBar(Component.text("The totem cracks (" + guard.hits + "/" + HITS_TO_BREAK + ")", NamedTextColor.LIGHT_PURPLE));
        }
    }

    private void anvil(Evoker evoker) {
        evoker.getWorld().playSound(evoker.getLocation(), Sound.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 0.7f, 1.0f);
    }

    /** The beacon powering down: played straight to every player near the totem so nothing drowns it out. */
    private void beaconDeactivate(Location at) {
        World world = at.getWorld();
        for (Player player : world.getPlayers()) {
            if (player.getLocation().distanceSquared(at) <= 48.0 * 48.0) {
                player.playSound(at, Sound.BLOCK_BEACON_DEACTIVATE, SoundCategory.MASTER, 3.0f, 1.0f);
            }
        }
    }

    private void breakTotem(Guard guard, Player attacker) {
        guard.breaking = true;
        Location totem = guard.totem.getLocation();
        World world = totem.getWorld();
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, totem, 80, 0.4, 0.4, 0.4, 0.5);
        world.playSound(totem, Sound.ITEM_TOTEM_USE, SoundCategory.HOSTILE, 1.0f, 1.0f);
        world.playSound(totem, Sound.BLOCK_GLASS_BREAK, SoundCategory.HOSTILE, 2.0f, 0.7f);
        beaconDeactivate(totem);
        // the field breaks with the totem: one last burst along its edge
        Location c = guard.evoker.getLocation().add(0.0, 1.0, 0.0);
        for (int i = 0; i < 90; i++) {
            double y = 1.0 - (i / 89.0) * 2.0;
            double ring = Math.sqrt(Math.max(0.0, 1.0 - y * y));
            double theta = i * Math.PI * (3.0 - Math.sqrt(5.0));
            world.spawnParticle(Particle.END_ROD, c.getX() + Math.cos(theta) * ring * FIELD_RADIUS,
                    c.getY() + y * FIELD_RADIUS, c.getZ() + Math.sin(theta) * ring * FIELD_RADIUS, 1, 0.1, 0.1, 0.1, 0.05);
        }
        removeParts(guard);
        guards.remove(guard.owner);
        guard.evoker.damage(100000.0, attacker); // the evoker dies with the totem
        if (guard.evoker.isValid()) {
            guard.evoker.setHealth(0.0);
        }
    }

    // ---------------------------------------------------------------- protection

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Evoker evoker)) {
            return;
        }
        Guard guard = guardOf(evoker);
        if (guard == null || guard.breaking) {
            return;
        }
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.VOID || cause == EntityDamageEvent.DamageCause.KILL) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        Entity source = event.getEntity();
        Entity target = event.getTarget();
        if (target == null) {
            return;
        }
        String ownerId = source.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (ownerId != null) {
            if (target.getUniqueId().toString().equals(ownerId)) {
                event.setCancelled(true);
            }
            return;
        }
        if (source instanceof Vex && isOwnersEvokerNear(source, target.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHurtOwner(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        Entity damager = event.getDamager();
        if (damager instanceof EvokerFangs fangs && fangs.getOwner() instanceof Evoker evoker) {
            String ownerId = evoker.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
            if (ownerId != null && victim.getUniqueId().toString().equals(ownerId)) {
                event.setCancelled(true);
            }
            return;
        }
        if (damager instanceof Vex && isOwnersEvokerNear(damager, victim.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    private boolean isOwnersEvokerNear(Entity vex, UUID player) {
        Guard guard = guards.get(player);
        if (guard == null || !guard.evoker.isValid()) {
            return false;
        }
        Location a = guard.evoker.getLocation();
        Location b = vex.getLocation();
        return a.getWorld().equals(b.getWorld()) && a.distanceSquared(b) < 40.0 * 40.0;
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.getPersistentDataContainer().has(ownerKey, PersistentDataType.STRING)) {
            return;
        }
        event.getDrops().clear(); // no totems, nothing
        event.setDroppedExp(0);
    }

    // ---------------------------------------------------------------- cleanup

    private Guard guardOf(Evoker evoker) {
        String ownerId = evoker.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (ownerId == null) {
            return null;
        }
        Guard guard = guards.get(UUID.fromString(ownerId));
        return guard != null && guard.evoker.equals(evoker) ? guard : null;
    }

    private void removeParts(Guard guard) {
        if (guard.totem != null && guard.totem.isValid()) {
            guard.totem.remove();
        }
        if (guard.hitbox != null && guard.hitbox.isValid()) {
            guard.hitbox.remove();
        }
    }

    /** Removes the evoker and its totem without any death. */
    private void discard(Guard guard) {
        removeParts(guard);
        if (guard.evoker.isValid()) {
            guard.evoker.remove();
        }
    }

    public void shutdown() {
        for (Guard guard : new ArrayList<>(guards.values())) {
            discard(guard);
        }
        guards.clear();
    }
}
