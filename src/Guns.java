package me.brineland;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.*;
import org.bukkit.persistence.*;
import org.bukkit.potion.*;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Cowboy Guns system.
 *
 * Guns are sticks with custom names.  Bullets are stone_button items.
 * Right-click to fire (auto-reload from inventory if bullets available).
 * Guns: AK47, MP5, SHOTGUN, SNIPER, REVOLVER, ASSAULT_RIFLE, MINIGUN, TURRET
 *
 * Commands:
 *   /givegun <player> <gun>          – give a gun
 *   /givebullets <player> <amount>   – give bullets
 *   /deployturret                    – place a stationary minigun turret
 */
public class Guns implements Listener {

    // ── Gun definition ────────────────────────────────────────────────────────
    enum GunType {
        AK47          ("§6§lAK-47",           18, 180, 1, 1.4f, 60, false, false),
        MP5           ("§b§lMP-5",            6,  120, 1, 1.0f, 30, false, false),
        SHOTGUN       ("§c§lShotgun",         35, 400, 6, 0.8f, 8,  false, false),
        SNIPER        ("§f§lSniper Rifle",    120,900, 1, 2.5f, 5,  false, false),
        REVOLVER      ("§e§lRevolver",        40, 600, 1, 1.0f, 6,  false, false),
        ASSAULT_RIFLE ("§a§lAssault Rifle",   22, 200, 1, 1.5f, 30, false, false),
        MINIGUN       ("§4§lMinigun",         12, 60,  1, 2.5f, 200,true,  false),
        TURRET        ("§4§lTurret Minigun",  12, 60,  1, 2.5f, 999,true,  true);

        final String displayName;
        final double damage;        // per bullet
        final double range;         // blocks
        final int pellets;          // bullets per shot (shotgun)
        final float spread;         // spread radius at range 1
        final int magSize;
        final boolean fullAuto;
        final boolean isTurret;

        GunType(String dn, double dmg, double range, int pellets, float spread, int mag, boolean auto, boolean turret) {
            displayName = dn; damage = dmg; this.range = range;
            this.pellets = pellets; this.spread = spread; magSize = mag;
            fullAuto = auto; isTurret = turret;
        }
    }

    final Brineland pl;
    final NamespacedKey KEY_GUN, KEY_AMMO, KEY_TURRET;
    // current ammo in gun (runtime only, stored in PDC on item)
    final Map<UUID, BukkitTask> autoFireTasks = new HashMap<>();
    // placed turrets: entity uuid -> owner uuid
    final Map<UUID, UUID> turrets = new HashMap<>();

    public Guns(Brineland pl) {
        this.pl = pl;
        KEY_GUN    = new NamespacedKey(pl, "gun_type");
        KEY_AMMO   = new NamespacedKey(pl, "gun_ammo");
        KEY_TURRET = new NamespacedKey(pl, "turret");
        Bukkit.getPluginManager().registerEvents(this, pl);
        for (String c : new String[]{"givegun", "givebullets", "deployturret"}) {
            PluginCommand pc = pl.getCommand(c);
            if (pc == null) continue;
            pc.setExecutor(this::onCmd);
            pc.setTabCompleter(this::onTab);
        }
        // full-auto tick (20/s)
        Bukkit.getScheduler().runTaskTimer(pl, this::tickAutoFire, 1, 1);
        // turret tick (every 10 ticks)
        Bukkit.getScheduler().runTaskTimer(pl, this::tickTurrets, 1, 10);
        Bukkit.getScheduler().runTask(pl, () -> Bukkit.getWorlds().forEach(w -> w.getEntities().forEach(this::restoreTurret)));
    }

    // ── Item builders ─────────────────────────────────────────────────────────

    public ItemStack makeGun(GunType t) {
        ItemStack it = new ItemStack(Material.STICK);
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(t.displayName);
        m.getPersistentDataContainer().set(KEY_GUN,  PersistentDataType.STRING,  t.name());
        m.getPersistentDataContainer().set(KEY_AMMO, PersistentDataType.INTEGER, 0);
        List<String> lore = new ArrayList<>();
        lore.add("§7Damage: §c" + t.damage);
        lore.add("§7Range:  §e" + (int)t.range + " blocks");
        lore.add("§7Ammo:   §a0/" + t.magSize);
        lore.add("§7Left-click to shoot; right-click to reload");
        lore.add("§7Have §6Bullet §7items to reload");
        if (t.fullAuto) lore.add("§c⚡ Rapid-fire: click to shoot");
        m.setLore(lore);
        m.addEnchant(Enchantment.UNBREAKING, 1, true);
        m.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
        it.setItemMeta(m);
        return it;
    }

    public ItemStack makeBullets(int amount) {
        ItemStack it = new ItemStack(Material.STONE_BUTTON, Math.min(64, amount));
        ItemMeta m = it.getItemMeta();
        m.setDisplayName("§6Bullet");
        m.setLore(List.of("§7Used as ammunition for all guns."));
        it.setItemMeta(m);
        return it;
    }

    // ── PDC helpers ───────────────────────────────────────────────────────────

    GunType gunType(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        String s = it.getItemMeta().getPersistentDataContainer().get(KEY_GUN, PersistentDataType.STRING);
        if (s == null) return null;
        try { return GunType.valueOf(s); } catch (Exception e) { return null; }
    }

    int getAmmo(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return 0;
        Integer v = it.getItemMeta().getPersistentDataContainer().get(KEY_AMMO, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    void setAmmo(ItemStack it, int ammo) {
        if (it == null || !it.hasItemMeta()) return;
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(KEY_AMMO, PersistentDataType.INTEGER, ammo);
        GunType t = gunType(it);
        if (t != null) {
            List<String> lore = new ArrayList<>(m.getLore() == null ? new ArrayList<>() : m.getLore());
            for (int i = 0; i < lore.size(); i++) {
                if (lore.get(i).startsWith("§7Ammo:")) { lore.set(i, "§7Ammo:   §a" + ammo + "/" + t.magSize); break; }
            }
            m.setLore(lore);
        }
        it.setItemMeta(m);
    }

    boolean isBulletItem(ItemStack it) {
        if (it == null || it.getType() != Material.STONE_BUTTON || !it.hasItemMeta()) return false;
        return "§6Bullet".equals(it.getItemMeta().getDisplayName());
    }

    // ── Bullet consumption & reload ───────────────────────────────────────────

    int countBullets(Player p) {
        int total = 0;
        for (ItemStack it : p.getInventory().getContents())
            if (isBulletItem(it)) total += it.getAmount();
        return total;
    }

    /** Remove up to `count` bullets from inventory. Returns how many were removed. */
    int consumeBullets(Player p, int count) {
        int remaining = count;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length && remaining > 0; i++) {
            if (!isBulletItem(c[i])) continue;
            int take = Math.min(c[i].getAmount(), remaining);
            remaining -= take;
            if (take >= c[i].getAmount()) p.getInventory().setItem(i, null);
            else c[i].setAmount(c[i].getAmount() - take);
        }
        return count - remaining;
    }

    /** Reload gun in hand up to full mag from player bullets. Returns new ammo count or -1 if failed. */
    int reload(Player p) {
        ItemStack gun = p.getInventory().getItemInMainHand();
        GunType t = gunType(gun);
        if (t == null) return -1;
        int cur = getAmmo(gun);
        int needed = t.magSize - cur;
        if (needed <= 0) return cur;
        int taken = consumeBullets(p, needed);
        int newAmmo = cur + taken;
        setAmmo(gun, newAmmo);
        p.getInventory().setItemInMainHand(gun);
        p.sendMessage("§aReloaded! Ammo: §e" + newAmmo + "§7/§e" + t.magSize);
        p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_DISPENSE, 1f, 1.5f);
        return newAmmo;
    }

    // ── Shooting ──────────────────────────────────────────────────────────────

    void shoot(Player p) {
        ItemStack gun = p.getInventory().getItemInMainHand();
        GunType t = gunType(gun);
        if (t == null) return;

        int ammo = getAmmo(gun);
        if (ammo <= 0) {
            p.sendMessage("§cNo loaded ammo. Right-click with bullets to reload.");
            p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 1f, 1f);
            return;
        }

        // consume 1 ammo per shot
        setAmmo(gun, ammo - 1);
        p.getInventory().setItemInMainHand(gun);

        // fire pellets
        Random rnd = new Random();
        for (int i = 0; i < t.pellets; i++) {
            Vector dir = p.getEyeLocation().getDirection().clone();
            if (t.spread > 0 && t.pellets > 1) {
                dir.add(new Vector(
                    (rnd.nextDouble()-0.5) * t.spread,
                    (rnd.nextDouble()-0.5) * t.spread,
                    (rnd.nextDouble()-0.5) * t.spread));
                dir.normalize();
            }
            fireBullet(p, dir, t);
        }

        // sound & muzzle flash
        Sound snd = switch (t) {
            case SNIPER        -> Sound.ENTITY_FIREWORK_ROCKET_LAUNCH;
            case SHOTGUN       -> Sound.ENTITY_GENERIC_EXPLODE;
            case MINIGUN, TURRET -> Sound.BLOCK_PISTON_EXTEND;
            default            -> Sound.ENTITY_ARROW_SHOOT;
        };
        float vol = t == GunType.SNIPER ? 2f : 1f;
        p.getWorld().playSound(p.getLocation(), snd, vol, 1.3f);
        p.getWorld().spawnParticle(Particle.LARGE_SMOKE, p.getEyeLocation().add(dir(p).multiply(1.5)), 4, 0.1, 0.1, 0.1, 0.02);
    }

    void fireBullet(Player shooter, Vector dir, GunType t) {
        Location origin = shooter.getEyeLocation();
        RayTraceResult hit = shooter.getWorld().rayTrace(
            origin, dir, t.range,
            org.bukkit.FluidCollisionMode.NEVER, true, 0.3,
            e -> e != shooter && !(e instanceof ArmorStand)
        );

        // bullet trail
        double dist = hit != null ? hit.getHitPosition().distance(origin.toVector()) : t.range;
        spawnBulletTrail(shooter.getWorld(), origin, dir, Math.min(dist, t.range));

        if (hit == null) return;
        Entity ent = hit.getHitEntity();
        if (ent instanceof LivingEntity le) {
            le.damage(t.damage, shooter);
            // knockback
            Vector kb = dir.clone().multiply(0.3);
            le.setVelocity(le.getVelocity().add(kb));
            le.getWorld().spawnParticle(Particle.CRIT, le.getLocation().add(0, 1, 0), 8, 0.3, 0.3, 0.3, 0.1);
        } else {
            // hit block: show spark
            Location bl = hit.getHitPosition().toLocation(shooter.getWorld());
            shooter.getWorld().spawnParticle(Particle.CRIT, bl, 5, 0.1, 0.1, 0.1, 0.05);
        }
    }

    void spawnBulletTrail(World w, Location start, Vector dir, double dist) {
        int steps = Math.min(120, (int)dist);
        for (int i = 1; i <= steps; i++) {
            Location pt = start.clone().add(dir.clone().multiply(dist * i / Math.max(steps, 1)));
            w.spawnParticle(Particle.END_ROD, pt, 1, 0, 0, 0, 0);
        }
    }

    Vector dir(Player p) { return p.getEyeLocation().getDirection(); }

    // ── Full-auto tick ─────────────────────────────────────────────────────────
    final Set<UUID> autoFirePlayers = new HashSet<>();

    void tickAutoFire() {
        for (UUID uid : new HashSet<>(autoFirePlayers)) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null || !p.isOnline()) { autoFirePlayers.remove(uid); continue; }
            GunType t = gunType(p.getInventory().getItemInMainHand());
            if (t == null || !t.fullAuto) { autoFirePlayers.remove(uid); continue; }
            shoot(p);
        }
    }

    // ── Turret tick ────────────────────────────────────────────────────────────

    void tickTurrets() {
        for (Iterator<Map.Entry<UUID, UUID>> it = turrets.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Entity ent = Bukkit.getEntity(e.getKey());
            if (ent == null || ent.isDead()) { it.remove(); continue; }
            int storedAmmo = ent.getPersistentDataContainer().getOrDefault(KEY_AMMO, PersistentDataType.INTEGER, 0);
            if (storedAmmo <= 0) continue;
            Player owner = Bukkit.getPlayer(e.getValue());
            // find nearest hostile within 20 blocks
            LivingEntity target = null; double best = 400;
            for (Entity nearby : ent.getNearbyEntities(20, 10, 20)) {
                if (!(nearby instanceof Monster m)) continue;
                double d = ent.getLocation().distanceSquared(nearby.getLocation());
                if (d < best) { best = d; target = (LivingEntity) nearby; }
            }
            if (target == null) continue;
            Vector dir = target.getLocation().add(0,1,0).subtract(ent.getLocation().add(0,1.5,0)).toVector().normalize();
            GunType t = GunType.TURRET;
            fireBulletTurret(ent.getLocation().add(0, 1.5, 0), dir, t, owner);
            ent.getPersistentDataContainer().set(KEY_AMMO, PersistentDataType.INTEGER, storedAmmo - 1);
        }
    }

    void fireBulletTurret(Location origin, Vector dir, GunType t, Player shooter) {
        RayTraceResult hit = origin.getWorld().rayTrace(
            origin, dir, t.range, org.bukkit.FluidCollisionMode.NEVER, true, 0.3,
            e -> !(e instanceof ArmorStand) && (shooter == null || !e.equals(shooter))
        );
        spawnBulletTrail(origin.getWorld(), origin, dir, t.range);
        if (hit == null) return;
        Entity ent = hit.getHitEntity();
        if (ent instanceof LivingEntity le) le.damage(t.damage);
    }

    // ── Events ────────────────────────────────────────────────────────────────

    final Map<UUID, Long> shotCooldown = new HashMap<>();

    void triggerShot(Player p) {
        long now = System.currentTimeMillis();
        if (shotCooldown.getOrDefault(p.getUniqueId(), 0L) > now) return;
        GunType type = gunType(p.getInventory().getItemInMainHand());
        if (type == null) return;
        shotCooldown.put(p.getUniqueId(), now + (type == GunType.MINIGUN ? 150L : 300L));
        shoot(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGunClick(PlayerInteractEvent e) {
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (gunType(p.getInventory().getItemInMainHand()) == null) return;
        Action action = e.getAction();
        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            e.setCancelled(true);
            reload(p);
        } else if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            e.setCancelled(true);
            triggerShot(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGunMelee(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || gunType(p.getInventory().getItemInMainHand()) == null) return;
        e.setCancelled(true);
        triggerShot(p);
    }

    @EventHandler
    public void onDropItem(PlayerDropItemEvent e) {
        // stop full-auto on Q press as "stop firing" shortcut
        autoFirePlayers.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onSwap(PlayerItemHeldEvent e) {
        autoFirePlayers.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        autoFirePlayers.remove(e.getPlayer().getUniqueId());
        shotCooldown.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onTurretReload(PlayerInteractEntityEvent e) {
        Entity entity = e.getRightClicked();
        String owner = entity.getPersistentDataContainer().get(KEY_TURRET, PersistentDataType.STRING);
        if (owner == null || !owner.equals(e.getPlayer().getUniqueId().toString())) return;
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        e.setCancelled(true);
        int current = entity.getPersistentDataContainer().getOrDefault(KEY_AMMO, PersistentDataType.INTEGER, 0);
        int added = consumeBullets(e.getPlayer(), Math.max(0, 200 - current));
        entity.getPersistentDataContainer().set(KEY_AMMO, PersistentDataType.INTEGER, current + added);
        e.getPlayer().sendMessage("§aTurret ammo: " + (current + added) + "/200");
    }

    @EventHandler(ignoreCancelled = true)
    public void onTurretRemove(EntityDamageByEntityEvent e) {
        Entity entity = e.getEntity();
        String owner = entity.getPersistentDataContainer().get(KEY_TURRET, PersistentDataType.STRING);
        if (owner == null || !(e.getDamager() instanceof Player p)) return;
        e.setCancelled(true);
        if (!owner.equals(p.getUniqueId().toString()) || !p.isSneaking()) return;
        int ammo = entity.getPersistentDataContainer().getOrDefault(KEY_AMMO, PersistentDataType.INTEGER, 0);
        for (int i = 0; i < ammo; i += 64) p.getInventory().addItem(makeBullets(Math.min(64, ammo - i)))
                .values().forEach(item -> p.getWorld().dropItemNaturally(p.getLocation(), item));
        turrets.remove(entity.getUniqueId());
        entity.remove();
        p.sendMessage("§aTurret removed; remaining ammunition returned.");
    }

    void restoreTurret(Entity entity) {
        String owner = entity.getPersistentDataContainer().get(KEY_TURRET, PersistentDataType.STRING);
        if (owner == null) return;
        try { turrets.put(entity.getUniqueId(), UUID.fromString(owner)); }
        catch (IllegalArgumentException ignored) { pl.getLogger().warning("Invalid turret owner on " + entity.getUniqueId()); }
    }

    @EventHandler
    public void onEntitiesLoad(org.bukkit.event.world.EntitiesLoadEvent e) {
        for (Entity entity : e.getEntities()) restoreTurret(entity);
    }

    // ── Commands ──────────────────────────────────────────────────────────────

    boolean onCmd(CommandSender s, Command c, String lbl, String[] a) {
        switch (c.getName().toLowerCase()) {
            case "givegun" -> {
                if (!s.hasPermission("brineland.guns")) { s.sendMessage("§cNo permission."); return true; }
                Player t = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : (s instanceof Player p ? p : null);
                if (t == null) { s.sendMessage("§cPlayer not found."); return true; }
                if (a.length < 2) {
                    s.sendMessage("§cUsage: /givegun <player> <" + String.join("|", Arrays.stream(GunType.values()).map(g->g.name().toLowerCase()).toList()) + ">");
                    return true;
                }
                GunType gt;
                try { gt = GunType.valueOf(a[1].toUpperCase()); }
                catch (Exception ex) { s.sendMessage("§cUnknown gun. Options: " + Arrays.stream(GunType.values()).map(g->g.name().toLowerCase()).toList()); return true; }
                t.getInventory().addItem(makeGun(gt));
                s.sendMessage("§aGave " + gt.displayName + " §ato " + t.getName());
                t.sendMessage("§aYou received a " + gt.displayName + "§a!");
            }
            case "givebullets" -> {
                if (!s.hasPermission("brineland.guns")) { s.sendMessage("§cNo permission."); return true; }
                Player t = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : (s instanceof Player p ? p : null);
                if (t == null) { s.sendMessage("§cPlayer not found."); return true; }
                int amt;
                try { amt = a.length > 1 ? Integer.parseInt(a[1]) : 64; }
                catch (NumberFormatException ex) { s.sendMessage("§cAmount must be a whole number."); return true; }
                if (amt < 1 || amt > 2304) { s.sendMessage("§cAmount must be between 1 and 2304."); return true; }
                for (int i = 0; i < amt; i += 64)
                    t.getInventory().addItem(makeBullets(Math.min(64, amt - i))).values().forEach(item -> t.getWorld().dropItemNaturally(t.getLocation(), item));
                s.sendMessage("§aGave §6" + amt + " bullets §ato " + t.getName());
            }
            case "deployturret" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
                if (!p.hasPermission("brineland.guns")) { s.sendMessage("§cNo permission."); return true; }
                int turretAmmo = consumeBullets(p, 64);
                if (turretAmmo == 0) { p.sendMessage("§cCarry bullets to deploy a turret."); return true; }
                Location loc = p.getTargetBlockExact(5) != null
                    ? p.getTargetBlockExact(5).getLocation().add(0.5, 1, 0.5)
                    : p.getLocation();
                ArmorStand stand = p.getWorld().spawn(loc, ArmorStand.class, as -> {
                    as.setCustomName("§4§lTURRET");
                    as.setCustomNameVisible(true);
                    as.setInvulnerable(true);
                    as.setPersistent(true);
                    as.setVisible(true);
                    as.setHelmet(new ItemStack(Material.DISPENSER));
                    as.getEquipment().setItemInMainHand(makeGun(GunType.TURRET));
                    as.getPersistentDataContainer().set(KEY_TURRET, PersistentDataType.STRING, p.getUniqueId().toString());
                    as.getPersistentDataContainer().set(KEY_AMMO, PersistentDataType.INTEGER, turretAmmo);
                });
                turrets.put(stand.getUniqueId(), p.getUniqueId());
                p.sendMessage("§aTurret deployed with " + turretAmmo + " rounds. Right-click it with bullets to reload.");
            }
        }
        return true;
    }

    List<String> onTab(CommandSender s, Command c, String lbl, String[] a) {
        if (c.getName().equalsIgnoreCase("givegun") && a.length == 2)
            return Arrays.stream(GunType.values()).map(g->g.name().toLowerCase()).toList();
        return Collections.emptyList();
    }
}
