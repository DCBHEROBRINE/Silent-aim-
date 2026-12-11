package me.brineland;

import org.bukkit.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * BanditSpawner — replaces vanilla zombies with Bandits and Outlaws.
 * Bandits wield a Revolver (stick with custom name) in their main hand.
 * Outlaws have tougher stats and additional armor.
 */
public class BanditSpawner implements Listener {

    final Brineland pl;
    final Guns guns;
    final Random rnd = new Random();
    final NamespacedKey banditKey;

    static final String[] BANDIT_NAMES  = {"§c§lBandit",  "§c§lDesert Bandit", "§c§lRaider"};
    static final String[] OUTLAW_NAMES  = {"§4§lOutlaw",  "§4§lDead-Eye",      "§4§lWanted Man"};

    public BanditSpawner(Brineland pl, Guns guns) {
        this.pl  = pl;
        this.guns = guns;
        this.banditKey = new NamespacedKey(pl, "cowboy_bandit");
        Bukkit.getPluginManager().registerEvents(this, pl);
        Bukkit.getScheduler().runTaskTimer(pl, this::tickBandits, 40, 30);
    }

    // ── Event: convert zombie spawns ──────────────────────────────────────────

    // Modify natural zombies in place. Spawning a replacement zombie here recursively
    // triggers the spawn event forever and can crash the server.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL &&
            e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CHUNK_GEN) return;
        if (!(e.getEntity() instanceof Zombie mob)) return;
        if (mob instanceof ZombieVillager || mob instanceof Drowned || mob instanceof Husk) return;
        boolean isOutlaw = rnd.nextInt(5) == 0;
        mob.setCustomName(isOutlaw ? OUTLAW_NAMES[rnd.nextInt(OUTLAW_NAMES.length)]
                                  : BANDIT_NAMES[rnd.nextInt(BANDIT_NAMES.length)]);
        mob.setCustomNameVisible(true);
        mob.getPersistentDataContainer().set(banditKey, PersistentDataType.BYTE, (byte) 1);
        if (isOutlaw) {
            mob.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).setBaseValue(40);
            mob.setHealth(40);
            mob.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).setBaseValue(0.28);
            equipOutlaw(mob);
        } else {
            equipBandit(mob);
        }
    }

    // A zombie holding a stick does not shoot by itself. Fire at its current target
    // only with line of sight, while preserving normal server damage events.
    void tickBandits() {
        for (World world : Bukkit.getWorlds()) {
            for (Zombie z : world.getEntitiesByClass(Zombie.class)) {
                if (!z.getPersistentDataContainer().has(banditKey, PersistentDataType.BYTE)) continue;
                if (!(z.getTarget() instanceof Player target) || !target.isValid() ||
                    z.getWorld() != target.getWorld() || z.getLocation().distanceSquared(target.getLocation()) > 24 * 24 ||
                    !z.hasLineOfSight(target)) continue;
                Location from = z.getEyeLocation();
                Vector direction = target.getEyeLocation().toVector().subtract(from.toVector()).normalize();
                RayTraceResult hit = world.rayTrace(from, direction, 24, FluidCollisionMode.NEVER, true, 0.3,
                        entity -> entity != z && entity instanceof LivingEntity);
                if (hit != null && hit.getHitEntity() == target) {
                    target.damage(4.0, z);
                    world.playSound(from, Sound.ENTITY_ARROW_SHOOT, 1f, 0.8f);
                    world.spawnParticle(Particle.CRIT, target.getLocation().add(0, 1, 0), 4, 0.2, 0.2, 0.2, 0.0);
                }
            }
        }
    }

    void equipBandit(Zombie z) {
        // Give revolver (stick)
        ItemStack revolver = guns.makeGun(Guns.GunType.REVOLVER);
        z.getEquipment().setItemInMainHand(revolver);
        z.getEquipment().setItemInMainHandDropChance(0.05f);
        // cowboy hat = brown leather helmet
        z.getEquipment().setHelmet(dyedHelmet(Color.fromRGB(101, 67, 33)));
        z.getEquipment().setHelmetDropChance(0.03f);
    }

    void equipOutlaw(Zombie z) {
        // Give revolver
        ItemStack revolver = guns.makeGun(Guns.GunType.REVOLVER);
        z.getEquipment().setItemInMainHand(revolver);
        z.getEquipment().setItemInMainHandDropChance(0.1f);
        // full leather armor dyed dark
        z.getEquipment().setHelmet(dyedHelmet(Color.fromRGB(60, 30, 10)));
        z.getEquipment().setChestplate(dyedArmor(Material.LEATHER_CHESTPLATE, Color.fromRGB(60, 30, 10)));
        z.getEquipment().setLeggings(dyedArmor(Material.LEATHER_LEGGINGS, Color.fromRGB(60, 30, 10)));
        z.getEquipment().setBoots(dyedArmor(Material.LEATHER_BOOTS, Color.fromRGB(60, 30, 10)));
        z.getEquipment().setHelmetDropChance(0.05f);
    }

    ItemStack dyedHelmet(Color color) {
        return dyedArmor(Material.LEATHER_HELMET, color);
    }

    ItemStack dyedArmor(Material mat, Color color) {
        ItemStack it = new ItemStack(mat);
        LeatherArmorMeta m = (LeatherArmorMeta) it.getItemMeta();
        m.setColor(color);
        it.setItemMeta(m);
        return it;
    }

    // ── Event: bandit death drops bullets ─────────────────────────────────────

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof Zombie z)) return;
        String name = z.getCustomName();
        if (name == null) return;
        boolean isBandit = false;
        for (String n : BANDIT_NAMES)  if (name.equals(n)) { isBandit = true; break; }
        for (String n : OUTLAW_NAMES)  if (name.equals(n)) { isBandit = true; break; }
        if (!isBandit) return;
        // drop 2-6 bullets
        int bullets = 2 + rnd.nextInt(5);
        e.getDrops().add(guns.makeBullets(bullets));
        // small chance of dropping weapon
        if (rnd.nextInt(10) == 0) e.getDrops().add(guns.makeGun(Guns.GunType.REVOLVER));
    }
}
