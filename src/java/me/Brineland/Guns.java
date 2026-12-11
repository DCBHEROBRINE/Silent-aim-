package me.brineland;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wild west guns. Guns are named sticks, bullets are named buttons.
 * Left click = shoot, right click = reload (needs bullets in your inventory).
 * Also: placeable minigun turret, and zombies are replaced by bandits (melee) and outlaws (revolver).
 */
public class Guns implements CommandExecutor, TabCompleter, Listener {

    /** Players whose bullet is dealing damage right now (the anti-cheat must not call that "reach"). */
    static final Set<UUID> SHOOTING = ConcurrentHashMap.newKeySet();

    static class Gun {
        final String id, name, color, ammo;
        final int mag, reloadTicks, cdMs, pellets, burst;
        final double dmg, spread, range;

        Gun(String id, String name, String color, String ammo, int mag, int reloadTicks, int cdMs, double dmg,
            int pellets, double spread, double range, int burst) {
            this.id = id;
            this.name = name;
            this.color = color;
            this.ammo = ammo;
            this.mag = mag;
            this.reloadTicks = reloadTicks;
            this.cdMs = cdMs;
            this.dmg = dmg;
            this.pellets = pellets;
            this.spread = spread;
            this.range = range;
            this.burst = burst;
        }
    }

    static class Ammo {
        final String id, name, color;
        final Material mat;

        Ammo(String id, String name, String color, Material mat) {
            this.id = id;
            this.name = name;
            this.color = color;
            this.mat = mat;
        }
    }

    static class Menu implements InventoryHolder {
        Inventory inv;

        public Inventory getInventory() {
            return inv;
        }
    }

    static final Map<String, Gun> GUNS = new LinkedHashMap<>();
    static final Map<String, Ammo> AMMO = new LinkedHashMap<>();

    static void gun(String id, String name, String color, String ammo, int mag, int reload, int cd, double dmg, int pellets,
                    double spread, double range, int burst) {
        GUNS.put(id, new Gun(id, name, color, ammo, mag, reload, cd, dmg, pellets, spread, range, burst));
    }

    static void ammo(String id, String name, String color, Material mat) {
        AMMO.put(id, new Ammo(id, name, color, mat));
    }

    static {
        //   id         name             colour  ammo       mag reload cd(ms) dmg  pel spread range burst
        gun("revolver", "Revolver", "\u00a76", "revolver", 6, 50, 450, 7.0, 1, 0.010, 70, 1);
        gun("shotgun", "Shotgun", "\u00a7c", "shell", 6, 70, 900, 2.4, 8, 0.090, 24, 1);
        gun("ak47", "AK-47", "\u00a7e", "rifle", 30, 60, 500, 4.5, 1, 0.025, 80, 3);
        gun("mp5", "MP5", "\u00a7b", "smg", 32, 45, 330, 3.0, 1, 0.035, 45, 3);
        gun("assault", "Assault Rifle", "\u00a7a", "assault", 25, 55, 420, 4.0, 1, 0.015, 90, 3);
        gun("sniper", "Sniper Rifle", "\u00a75", "sniper", 5, 80, 1500, 17.0, 1, 0.0, 160, 1);
        ammo("revolver", "Revolver Bullet", "\u00a76", Material.STONE_BUTTON);
        ammo("shell", "Shotgun Shell", "\u00a7c", Material.CRIMSON_BUTTON);
        ammo("rifle", "7.62 Rifle Bullet", "\u00a7e", Material.POLISHED_BLACKSTONE_BUTTON);
        ammo("smg", "9mm Bullet", "\u00a7b", Material.OAK_BUTTON);
        ammo("assault", "5.56 Rifle Bullet", "\u00a7a", Material.BIRCH_BUTTON);
        ammo("sniper", ".50 Sniper Round", "\u00a75", Material.WARPED_BUTTON);
        ammo("belt", "Minigun Belt (20 rounds)", "\u00a74", Material.BAMBOO_BUTTON);
    }

    final JavaPlugin pl;
    final Random rnd = new Random();
    final NamespacedKey K_GUN, K_LOADED, K_AMMO, K_TURRET_ITEM, K_TURRET, K_SEAT, K_ROLE;

    final Map<UUID, Long> nextShot = new HashMap<>();
    final Map<UUID, Long> reloadToken = new HashMap<>();
    final Map<UUID, Integer> reloadSlot = new HashMap<>();
    long tokenCounter = 0;
    boolean models; // use the custom item models from the resource pack

    // turret
    final Map<UUID, UUID> riders = new HashMap<>(); // player -> turret armor stand
    final Map<UUID, Double> heat = new HashMap<>();
    final Map<UUID, Integer> belt = new HashMap<>();
    final Map<UUID, Long> turretNext = new HashMap<>();
    final Map<UUID, Long> overheated = new HashMap<>();

    // outlaws
    final Set<UUID> outlaws = ConcurrentHashMap.newKeySet();
    final Map<UUID, Long> outNext = new HashMap<>();
    final Map<UUID, Integer> outShots = new HashMap<>();

    public Guns(JavaPlugin pl) {
        this.pl = pl;
        K_GUN = new NamespacedKey(pl, "gun");
        K_LOADED = new NamespacedKey(pl, "loaded");
        K_AMMO = new NamespacedKey(pl, "ammotype");
        K_TURRET_ITEM = new NamespacedKey(pl, "turretitem");
        K_TURRET = new NamespacedKey(pl, "turret");
        K_SEAT = new NamespacedKey(pl, "turretseat");
        K_ROLE = new NamespacedKey(pl, "role");
        pl.getConfig().addDefault("guns.resource-pack-models", false);
        pl.getConfig().options().copyDefaults(true);
        pl.saveConfig();
        models = pl.getConfig().getBoolean("guns.resource-pack-models", false);
        Bukkit.getPluginManager().registerEvents(this, pl);
        for (String c : new String[]{"guns", "ammo"}) {
            PluginCommand pc = pl.getCommand(c);
            if (pc != null) {
                pc.setExecutor(this);
                pc.setTabCompleter(this);
            }
        }
        Bukkit.getScheduler().runTaskTimer(pl, this::turretTick, 20, 2);
        Bukkit.getScheduler().runTaskTimer(pl, this::outlawTick, 40, 10);
        for (World w : Bukkit.getWorlds())
            for (Entity en : w.getEntities()) trackOutlaw(en);
    }

    void shutdown() {
        for (UUID u : new ArrayList<>(riders.keySet())) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.leaveVehicle();
        }
        riders.clear();
    }

    // ------------------------------------------------------------ items
    String bar(int loaded, int max) {
        int n = 10, f = max <= 0 ? 0 : Math.round(10f * loaded / max);
        StringBuilder sb = new StringBuilder("\u00a78[");
        for (int i = 0; i < n; i++) sb.append(i < f ? "\u00a7a|" : "\u00a77|");
        return sb.append("\u00a78]").toString();
    }

    void model(ItemMeta m, String name) {
        if (models) m.setItemModel(NamespacedKey.fromString("brineland:" + name));
    }

    void refresh(ItemStack it, Gun g, int loaded, String status) {
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(K_LOADED, PersistentDataType.INTEGER, loaded);
        m.setDisplayName(g.color + "\u00a7l" + g.name);
        m.setLore(List.of(
                "\u00a77Ammo: \u00a7f" + loaded + "\u00a77/\u00a7f" + g.mag + " " + bar(loaded, g.mag),
                "\u00a77Status: " + status,
                "\u00a77Uses: " + AMMO.get(g.ammo).color + AMMO.get(g.ammo).name + "s",
                "\u00a78Left click: shoot  |  Right click: reload"));
        it.setItemMeta(m);
    }

    String statusOf(int loaded) {
        return loaded <= 0 ? "\u00a7cEMPTY - reload" : "\u00a7aReady";
    }

    public ItemStack makeGun(String id) {
        Gun g = GUNS.get(id);
        if (g == null) return null;
        ItemStack it = new ItemStack(Material.STICK);
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(K_GUN, PersistentDataType.STRING, g.id);
        model(m, g.id);
        it.setItemMeta(m);
        refresh(it, g, g.mag, statusOf(g.mag));
        return it;
    }

    public ItemStack makeAmmo(String id, int amount) {
        Ammo a = AMMO.get(id);
        if (a == null) return null;
        ItemStack it = new ItemStack(a.mat, Math.max(1, Math.min(64, amount)));
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(a.color + a.name);
        m.setLore(List.of("\u00a77Ammunition. Right click a gun to reload.", "\u00a78Can't be placed."));
        m.getPersistentDataContainer().set(K_AMMO, PersistentDataType.STRING, a.id);
        model(m, "ammo_" + a.id);
        it.setItemMeta(m);
        return it;
    }

    public ItemStack makeTurret() {
        ItemStack it = new ItemStack(Material.DISPENSER);
        ItemMeta m = it.getItemMeta();
        m.setDisplayName("\u00a74\u00a7lMinigun Turret");
        m.setLore(List.of("\u00a77Right click the ground to place it.", "\u00a77Right click the turret to man it,",
                "\u00a77left click to fire. Needs \u00a74Minigun Belts\u00a77.", "\u00a77Sneak + right click: pick it up."));
        m.getPersistentDataContainer().set(K_TURRET_ITEM, PersistentDataType.BYTE, (byte) 1);
        model(m, "turret");
        it.setItemMeta(m);
        return it;
    }

    Gun gunOf(ItemStack it) {
        if (it == null || it.getType() != Material.STICK || !it.hasItemMeta()) return null;
        String id = it.getItemMeta().getPersistentDataContainer().get(K_GUN, PersistentDataType.STRING);
        return id == null ? null : GUNS.get(id);
    }

    String ammoOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(K_AMMO, PersistentDataType.STRING);
    }

    boolean isTurretItem(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(K_TURRET_ITEM, PersistentDataType.BYTE);
    }

    int loaded(ItemStack it) {
        Integer l = it.getItemMeta().getPersistentDataContainer().get(K_LOADED, PersistentDataType.INTEGER);
        return l == null ? 0 : l;
    }

    int count(Player p, String ammoId) {
        int c = 0;
        for (ItemStack i : p.getInventory().getContents()) if (i != null && ammoId.equals(ammoOf(i))) c += i.getAmount();
        return c;
    }

    int take(Player p, String ammoId, int max) {
        int got = 0;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length && got < max; i++) {
            if (c[i] == null || !ammoId.equals(ammoOf(c[i]))) continue;
            int t = Math.min(c[i].getAmount(), max - got);
            got += t;
            if (t >= c[i].getAmount()) p.getInventory().setItem(i, null);
            else {
                ItemStack rest = c[i].clone();
                rest.setAmount(c[i].getAmount() - t);
                p.getInventory().setItem(i, rest);
            }
        }
        return got;
    }

    void hud(Player p, String legacy) {
        p.sendActionBar(LegacyComponentSerializer.legacySection().deserialize(legacy));
    }

    boolean loggedIn(Player p) {
        Auth a = ((Brineland) pl).auth;
        return a == null || a.loggedIn(p);
    }

    // ------------------------------------------------------------ shooting
    void tracer(World w, Location eye, Vector end) {
        Vector d = end.clone().subtract(eye.toVector());
        double len = d.length();
        if (len < 1.5) return;
        Vector step = d.clone().normalize().multiply(2.5);
        Location l = eye.clone().add(d.clone().normalize().multiply(1.2));
        int n = (int) Math.min(70, len / 2.5);
        for (int i = 0; i < n; i++) {
            w.spawnParticle(Particle.CRIT, l, 1, 0, 0, 0, 0);
            l.add(step);
        }
    }

    void hit(Entity shooter, LivingEntity target, double dmg) {
        UUID id = shooter.getUniqueId();
        boolean pl2 = shooter instanceof Player;
        if (pl2) SHOOTING.add(id);
        try {
            target.setNoDamageTicks(0); // bursts must not be eaten by invulnerability frames
            target.damage(dmg, shooter);
        } finally {
            if (pl2) SHOOTING.remove(id);
        }
    }

    /** One bullet. Hitscan: stops at the first solid block or living thing. */
    void ray(Entity shooter, Location eye, Vector dir, double range, double dmg, double headMul, boolean falloff) {
        World w = eye.getWorld();
        RayTraceResult r = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.12,
                en -> en != shooter && en instanceof LivingEntity le && !(en instanceof ArmorStand) && !le.isDead()
                        && !(en instanceof Player pp && pp.getGameMode() == GameMode.SPECTATOR));
        Vector end = r == null ? eye.toVector().add(dir.clone().multiply(range)) : r.getHitPosition();
        if (r != null && r.getHitEntity() instanceof LivingEntity le) {
            double d = dmg;
            if (falloff) d *= Math.max(0.3, 1.0 - eye.toVector().distance(end) / range);
            if (end.getY() >= le.getEyeLocation().getY() - 0.22) {
                d *= headMul;
                w.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 8, 0.1, 0.1, 0.1, 0.2);
            }
            hit(shooter, le, d);
        }
        tracer(w, eye, end);
    }

    void fireOnce(Player p, Gun g) {
        if (!p.isOnline() || p.isDead()) return;
        Location eye = p.getEyeLocation();
        double spread = g.spread * (p.isSneaking() ? 0.5 : 1.0);
        for (int i = 0; i < g.pellets; i++) {
            Vector dir = eye.getDirection().clone();
            if (spread > 0)
                dir.add(new Vector(rnd.nextGaussian() * spread, rnd.nextGaussian() * spread, rnd.nextGaussian() * spread)).normalize();
            ray(p, eye, dir, g.range, g.dmg, g.id.equals("sniper") ? 2.0 : 1.5, g.pellets > 1);
        }
        World w = eye.getWorld();
        Location muzzle = eye.clone().add(eye.getDirection().multiply(1.2)).add(0, -0.15, 0);
        w.spawnParticle(Particle.FLAME, muzzle, 3, 0.04, 0.04, 0.04, 0.01);
        w.spawnParticle(Particle.CLOUD, muzzle, 2, 0.05, 0.05, 0.05, 0.01);
        switch (g.id) {
            case "shotgun":
            case "sniper":
                w.playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, g.id.equals("sniper") ? 1.6f : 1.2f);
                break;
            case "revolver":
                w.playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.9f);
                break;
            default:
                w.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.1f, 1.3f);
                break;
        }
    }

    void shoot(Player p, ItemStack it, Gun g) {
        if (!loggedIn(p)) return;
        UUID u = p.getUniqueId();
        long now = System.currentTimeMillis();
        if (reloadToken.containsKey(u)) {
            hud(p, "\u00a7eReloading...");
            return;
        }
        if (nextShot.getOrDefault(u, 0L) > now) return;
        int loaded = loaded(it);
        if (loaded <= 0) {
            nextShot.put(u, now + 350);
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1.6f);
            hud(p, g.color + g.name + " \u00a7c- EMPTY. \u00a77Right click to reload (" + AMMO.get(g.ammo).name + "s).");
            return;
        }
        nextShot.put(u, now + g.cdMs);
        int rounds = Math.min(g.burst, loaded);
        for (int i = 0; i < rounds; i++) {
            if (i == 0) fireOnce(p, g);
            else Bukkit.getScheduler().runTaskLater(pl, () -> fireOnce(p, g), i * 2L);
        }
        loaded -= rounds;
        refresh(it, g, loaded, statusOf(loaded));
        hud(p, g.color + g.name + " " + bar(loaded, g.mag) + " \u00a7f" + loaded + "\u00a77/" + g.mag + "  " + statusOf(loaded));
    }

    void reload(Player p, ItemStack it, Gun g) {
        if (!loggedIn(p)) return;
        UUID u = p.getUniqueId();
        if (reloadToken.containsKey(u)) return;
        int loaded = loaded(it);
        if (loaded >= g.mag) {
            hud(p, g.color + g.name + " \u00a77- magazine is full.");
            return;
        }
        Ammo a = AMMO.get(g.ammo);
        if (count(p, g.ammo) <= 0) {
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1.2f);
            hud(p, "\u00a7cNo " + a.name + "s in your inventory!");
            return;
        }
        final int slot = p.getInventory().getHeldItemSlot();
        final long token = ++tokenCounter;
        reloadToken.put(u, token);
        reloadSlot.put(u, slot);
        refresh(it, g, loaded, "\u00a7eReloading...");
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_OPEN, 0.8f, 1.5f);
        hud(p, g.color + g.name + " \u00a7e- reloading...");
        Bukkit.getScheduler().runTaskLater(pl, () -> finishReload(p, g, slot, token), g.reloadTicks);
    }

    void finishReload(Player p, Gun g, int slot, long token) {
        UUID u = p.getUniqueId();
        Long cur = reloadToken.get(u);
        if (cur == null || cur != token) return; // cancelled
        reloadToken.remove(u);
        reloadSlot.remove(u);
        if (!p.isOnline()) return;
        ItemStack it = p.getInventory().getItem(slot);
        if (gunOf(it) != g) return;
        int loaded = loaded(it);
        loaded += take(p, g.ammo, g.mag - loaded);
        refresh(it, g, loaded, statusOf(loaded));
        p.getInventory().setItem(slot, it);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1.0f, 1.2f);
        if (p.getInventory().getHeldItemSlot() == slot)
            hud(p, g.color + g.name + " " + bar(loaded, g.mag) + " \u00a7f" + loaded + "\u00a77/" + g.mag + "  \u00a7aReloaded");
    }

    void cancelReload(Player p) {
        UUID u = p.getUniqueId();
        if (reloadToken.remove(u) == null) return;
        Integer slot = reloadSlot.remove(u);
        if (slot == null) return;
        ItemStack it = p.getInventory().getItem(slot);
        Gun g = gunOf(it);
        if (g != null) {
            refresh(it, g, loaded(it), statusOf(loaded(it)));
            p.getInventory().setItem(slot, it);
        }
    }

    // ------------------------------------------------------------ events: guns
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        Action ac = e.getAction();
        if (e.getHand() != EquipmentSlot.HAND || ac == Action.PHYSICAL) return;
        // manning a turret: left click fires
        if (riders.containsKey(p.getUniqueId())) {
            if (ac == Action.LEFT_CLICK_AIR || ac == Action.LEFT_CLICK_BLOCK) {
                e.setCancelled(true);
                fireTurret(p);
            }
            return;
        }
        ItemStack it = p.getInventory().getItemInMainHand();
        if (isTurretItem(it)) {
            e.setCancelled(true);
            if (ac == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null && loggedIn(p)) {
                Block b = e.getClickedBlock().getRelative(e.getBlockFace());
                if (b.getType().isAir() || b.isPassable()) {
                    placeTurret(p, b);
                    if (p.getGameMode() != GameMode.CREATIVE) it.setAmount(it.getAmount() - 1);
                }
            }
            return;
        }
        Gun g = gunOf(it);
        if (g == null) return;
        e.setCancelled(true);
        if (ac == Action.LEFT_CLICK_AIR || ac == Action.LEFT_CLICK_BLOCK) shoot(p, it, g);
        else reload(p, it, g);
    }

    /** Hitting something with the gun in your hand shoots instead of poking with a stick. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        Player p = e.getPlayer();
        ItemStack it = p.getInventory().getItemInMainHand();
        Gun g = gunOf(it);
        if (g == null) return;
        e.setCancelled(true);
        shoot(p, it, g);
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent e) {
        Integer slot = reloadSlot.get(e.getPlayer().getUniqueId());
        if (slot != null && slot != e.getNewSlot()) cancelReload(e.getPlayer());
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (reloadToken.containsKey(e.getPlayer().getUniqueId())) cancelReload(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent e) {
        ItemStack it = e.getItemInHand();
        if (ammoOf(it) != null || isTurretItem(it)) e.setCancelled(true); // bullets are buttons, don't place them
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID u = p.getUniqueId();
        cancelReload(p);
        riders.remove(u);
        heat.remove(u);
        belt.remove(u);
        nextShot.remove(u);
        turretNext.remove(u);
        overheated.remove(u);
    }

    // ------------------------------------------------------------ minigun turret
    void placeTurret(Player p, Block at) {
        Location base = at.getLocation().add(0.5, 0, 0.5);
        float yaw = p.getLocation().getYaw();
        World w = base.getWorld();
        // the dispenser head sits ~1.45 blocks above an armor stand's feet
        Location gl = base.clone().add(0, -1.40, 0);
        gl.setYaw(yaw);
        Vector back = p.getLocation().getDirection().setY(0).normalize().multiply(-0.9);
        Location sl = base.clone().add(back).add(0, -0.2, 0);
        ArmorStand seat = w.spawn(sl, ArmorStand.class, as -> {
            as.setVisible(false);
            as.setGravity(false);
            as.setMarker(true);
            as.setInvulnerable(true);
            as.setSilent(true);
        });
        ArmorStand gun = w.spawn(gl, ArmorStand.class, as -> {
            as.setVisible(false);
            as.setGravity(false);
            as.setInvulnerable(true);
            as.setSilent(true);
            as.setBasePlate(false);
            as.getEquipment().setHelmet(new ItemStack(Material.DISPENSER));
            as.getPersistentDataContainer().set(K_TURRET, PersistentDataType.STRING, p.getUniqueId().toString());
        });
        seat.getPersistentDataContainer().set(K_SEAT, PersistentDataType.STRING, gun.getUniqueId().toString());
        gun.getPersistentDataContainer().set(K_SEAT, PersistentDataType.STRING, seat.getUniqueId().toString());
        w.playSound(base, Sound.BLOCK_ANVIL_PLACE, 1f, 1.2f);
        hud(p, "\u00a76Turret placed. \u00a77Right click it to man it.");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTurretClick(PlayerInteractAtEntityEvent e) {
        if (!(e.getRightClicked() instanceof ArmorStand gun)) return;
        String owner = gun.getPersistentDataContainer().get(K_TURRET, PersistentDataType.STRING);
        if (owner == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (e.getHand() != EquipmentSlot.HAND || !loggedIn(p)) return;
        String seatId = gun.getPersistentDataContainer().get(K_SEAT, PersistentDataType.STRING);
        Entity seat = seatId == null ? null : Bukkit.getEntity(UUID.fromString(seatId));
        if (p.isSneaking()) { // pick up
            if (!p.getUniqueId().toString().equals(owner) && !p.hasPermission("brineland.admin")) {
                hud(p, "\u00a7cThis is not your turret.");
                return;
            }
            if (seat != null) {
                seat.eject();
                seat.remove();
            }
            gun.remove();
            p.getInventory().addItem(makeTurret()).values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
            return;
        }
        if (seat == null || !seat.getPassengers().isEmpty()) {
            hud(p, "\u00a7cThis turret is in use.");
            return;
        }
        seat.addPassenger(p);
        riders.put(p.getUniqueId(), gun.getUniqueId());
        hud(p, "\u00a74MINIGUN \u00a77- aim with the mouse, left click to fire, sneak to leave.");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTurretStand(PlayerArmorStandManipulateEvent e) {
        String t = e.getRightClicked().getPersistentDataContainer().get(K_TURRET, PersistentDataType.STRING);
        if (t != null) e.setCancelled(true);
    }

    void fireTurret(Player p) {
        UUID u = p.getUniqueId();
        long now = System.currentTimeMillis();
        if (overheated.getOrDefault(u, 0L) > now) {
            hud(p, "\u00a7cOVERHEATED - wait for it to cool down");
            return;
        }
        if (turretNext.getOrDefault(u, 0L) > now) return;
        turretNext.put(u, now + 700);
        final int rounds = 12;
        for (int i = 0; i < rounds; i++) Bukkit.getScheduler().runTaskLater(pl, () -> turretRound(p), i);
    }

    void turretRound(Player p) {
        UUID u = p.getUniqueId();
        if (!p.isOnline() || !riders.containsKey(u) || overheated.getOrDefault(u, 0L) > System.currentTimeMillis()) return;
        int b = belt.getOrDefault(u, 0);
        if (b <= 0) {
            if (take(p, "belt", 1) <= 0) {
                hud(p, "\u00a7cNo Minigun Belts! Get some with /ammo belt");
                return;
            }
            b = 20;
        }
        belt.put(u, b - 1);
        double h = heat.merge(u, 1.0, Double::sum);
        if (h >= 70) {
            overheated.put(u, System.currentTimeMillis() + 4000);
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 1f, 1f);
            return;
        }
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().clone().add(new Vector(rnd.nextGaussian() * 0.035, rnd.nextGaussian() * 0.035,
                rnd.nextGaussian() * 0.035)).normalize();
        ray(p, eye, dir, 60, 2.6, 1.3, false);
        p.getWorld().playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.9f, 0.7f);
    }

    void turretTick() {
        for (Iterator<Map.Entry<UUID, UUID>> it = riders.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, UUID> en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            Entity gun = Bukkit.getEntity(en.getValue());
            if (p == null || !p.isOnline() || !p.isInsideVehicle() || gun == null || gun.isDead()) {
                it.remove();
                continue;
            }
            Location pl2 = p.getLocation();
            gun.setRotation(pl2.getYaw(), 0);
            if (gun instanceof ArmorStand as) {
                double pitch = Math.max(-45, Math.min(45, pl2.getPitch()));
                as.setHeadPose(new EulerAngle(Math.toRadians(pitch), 0, 0));
            }
            double h = heat.getOrDefault(en.getKey(), 0.0);
            long now = System.currentTimeMillis();
            boolean hot = overheated.getOrDefault(en.getKey(), 0L) > now;
            if (h > 0) heat.put(en.getKey(), Math.max(0, h - (hot ? 1.5 : 0.8)));
            int hh = (int) Math.min(10, Math.round(h / 7.0));
            hud(p, "\u00a74MINIGUN " + "\u00a7c" + "|".repeat(hh) + "\u00a77" + "|".repeat(10 - hh)
                    + (hot ? " \u00a7cOVERHEATED" : "") + " \u00a77Belt: \u00a7f" + (belt.getOrDefault(en.getKey(), 0) + count(p, "belt") * 20) + " rounds");
        }
        for (Iterator<Map.Entry<UUID, Double>> it = heat.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Double> en = it.next();
            if (!riders.containsKey(en.getKey())) {
                double v = en.getValue() - 1.2;
                if (v <= 0) it.remove();
                else en.setValue(v);
            }
        }
    }

    // ------------------------------------------------------------ bandits and outlaws (instead of zombies)
    ItemStack leather(Material m, int rgb) {
        ItemStack it = new ItemStack(m);
        LeatherArmorMeta lm = (LeatherArmorMeta) it.getItemMeta();
        lm.setColor(Color.fromRGB(rgb));
        it.setItemMeta(lm);
        return it;
    }

    void dress(Zombie z, boolean outlaw) {
        z.setBaby(false);
        z.setShouldBurnInDay(false);
        z.setCanPickupItems(false);
        z.setCustomName(outlaw ? "\u00a74Outlaw" : "\u00a76Bandit");
        z.setCustomNameVisible(false);
        z.getPersistentDataContainer().set(K_ROLE, PersistentDataType.STRING, outlaw ? "outlaw" : "bandit");
        EntityEquipment eq = z.getEquipment();
        if (eq == null) return;
        eq.setHelmet(leather(Material.LEATHER_HELMET, outlaw ? 0x1c1c1c : 0x5a3a1c)); // the hat
        eq.setChestplate(leather(Material.LEATHER_CHESTPLATE, outlaw ? 0x2b2b2b : 0x7a5a38));
        eq.setLeggings(leather(Material.LEATHER_LEGGINGS, 0x3a2a1a));
        eq.setBoots(leather(Material.LEATHER_BOOTS, 0x241810));
        if (outlaw) {
            ItemStack rev = makeGun("revolver");
            eq.setItemInMainHand(rev);
        } else eq.setItemInMainHand(new ItemStack(rnd.nextInt(3) == 0 ? Material.IRON_PICKAXE : Material.STONE_SWORD));
        eq.setHelmetDropChance(0f);
        eq.setChestplateDropChance(0f);
        eq.setLeggingsDropChance(0f);
        eq.setBootsDropChance(0f);
        eq.setItemInMainHandDropChance(0f);
        if (outlaw) outlaws.add(z.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (!(e.getEntity() instanceof Zombie z) || z instanceof Drowned || z instanceof PigZombie) return;
        if (z.getPersistentDataContainer().has(K_ROLE, PersistentDataType.STRING)) return;
        dress(z, rnd.nextInt(100) < 35);
    }

    void trackOutlaw(Entity en) {
        if ("outlaw".equals(en.getPersistentDataContainer().get(K_ROLE, PersistentDataType.STRING))) outlaws.add(en.getUniqueId());
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) trackOutlaw(en);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        String role = e.getEntity().getPersistentDataContainer().get(K_ROLE, PersistentDataType.STRING);
        if (role == null) return;
        outlaws.remove(e.getEntity().getUniqueId());
        e.getDrops().clear();
        if (rnd.nextInt(100) < 60) e.getDrops().add(makeAmmo("revolver", 1 + rnd.nextInt(4)));
        if (rnd.nextInt(100) < 25) e.getDrops().add(makeAmmo("shell", 1 + rnd.nextInt(3)));
        if (rnd.nextInt(100) < 20) e.getDrops().add(makeAmmo("rifle", 2 + rnd.nextInt(6)));
        if (rnd.nextInt(100) < 50) e.getDrops().add(new ItemStack(Material.GOLD_NUGGET, 1 + rnd.nextInt(5)));
        if (rnd.nextInt(100) < 8) e.getDrops().add(new ItemStack(Material.GOLD_INGOT, 1));
        if (role.equals("outlaw") && rnd.nextInt(100) < 4) e.getDrops().add(makeGun("revolver"));
    }

    void outlawTick() {
        long now = System.currentTimeMillis();
        for (Iterator<UUID> it = outlaws.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Entity en = Bukkit.getEntity(id);
            if (en == null) continue; // chunk unloaded, keep it
            if (en.isDead() || !en.isValid()) {
                it.remove();
                outNext.remove(id);
                outShots.remove(id);
                continue;
            }
            if (!(en instanceof Mob m) || !(m.getTarget() instanceof Player t)) continue;
            if (t.getGameMode() == GameMode.CREATIVE || t.getGameMode() == GameMode.SPECTATOR || t.isDead()) continue;
            if (outNext.getOrDefault(id, 0L) > now) continue;
            double dist = m.getLocation().distance(t.getLocation());
            if (dist > 26 || dist < 2.5 || !m.hasLineOfSight(t)) continue;
            int shots = outShots.merge(id, 1, Integer::sum);
            boolean reload = shots >= 6;
            if (reload) outShots.put(id, 0);
            outNext.put(id, now + (reload ? 4200 : 1300));
            Location eye = m.getEyeLocation();
            World w = eye.getWorld();
            Vector dir = t.getEyeLocation().subtract(0, 0.4, 0).toVector().subtract(eye.toVector()).normalize();
            w.spawnParticle(Particle.FLAME, eye.clone().add(dir.clone().multiply(1.0)), 3, 0.03, 0.03, 0.03, 0.01);
            tracer(w, eye, t.getEyeLocation().toVector());
            w.playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.9f);
            double chance = Math.max(0.25, Math.min(0.8, 0.85 - dist * 0.02));
            if (rnd.nextDouble() < chance) {
                t.setNoDamageTicks(0);
                t.damage(5.0, m);
            }
        }
    }

    // ------------------------------------------------------------ commands + menu
    void give(CommandSender s, Player to, ItemStack it) {
        if (it == null) return;
        to.getInventory().addItem(it).values().forEach(i -> to.getWorld().dropItemNaturally(to.getLocation(), i));
    }

    void say(CommandSender s, String m) {
        s.sendMessage(Brineland.P + m);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equalsIgnoreCase("ammo")) {
            if (!(s instanceof Player p)) {
                say(s, "Players only.");
                return true;
            }
            if (a.length == 0) {
                say(p, "Ammo types: " + String.join(", ", AMMO.keySet()) + ". Use /ammo <type> [amount]");
                return true;
            }
            int n = a.length > 1 ? parse(a[1]) : 32;
            ItemStack it = makeAmmo(a[0].toLowerCase(), n);
            if (it == null) {
                say(p, "Unknown ammo. Types: " + String.join(", ", AMMO.keySet()));
                return true;
            }
            give(p, p, it);
            say(p, "Here are your " + it.getAmount() + "x " + AMMO.get(a[0].toLowerCase()).name + ".");
            return true;
        }
        if (a.length == 0) {
            if (!(s instanceof Player p)) {
                say(s, "Use /guns list");
                return true;
            }
            openMenu(p);
            return true;
        }
        String sub = a[0].toLowerCase();
        Player target = s instanceof Player pp ? pp : null;
        switch (sub) {
            case "list":
                say(s, "Guns: " + String.join(", ", GUNS.keySet()) + " | Ammo: " + String.join(", ", AMMO.keySet()) + " | turret");
                return true;
            case "give": {
                if (a.length < 2) return false;
                if (a.length > 2) target = Bukkit.getPlayerExact(a[2]);
                ItemStack it = makeGun(a[1].toLowerCase());
                if (it == null || target == null) {
                    say(s, it == null ? "Unknown gun. Guns: " + String.join(", ", GUNS.keySet()) : "Player not found.");
                    return true;
                }
                give(s, target, it);
                say(s, "Gave a " + GUNS.get(a[1].toLowerCase()).name + " to " + target.getName() + ".");
                return true;
            }
            case "ammo": {
                if (a.length < 2) return false;
                int n = a.length > 2 ? parse(a[2]) : 32;
                if (a.length > 3) target = Bukkit.getPlayerExact(a[3]);
                ItemStack it = makeAmmo(a[1].toLowerCase(), n);
                if (it == null || target == null) {
                    say(s, it == null ? "Unknown ammo." : "Player not found.");
                    return true;
                }
                give(s, target, it);
                say(s, "Gave ammo to " + target.getName() + ".");
                return true;
            }
            case "turret": {
                if (a.length > 1) target = Bukkit.getPlayerExact(a[1]);
                if (target == null) {
                    say(s, "Player not found.");
                    return true;
                }
                give(s, target, makeTurret());
                say(s, "Gave a minigun turret to " + target.getName() + ". Don't forget /ammo belt.");
                return true;
            }
            default:
                return false;
        }
    }

    int parse(String s) {
        try {
            return Math.max(1, Math.min(64, Integer.parseInt(s)));
        } catch (NumberFormatException e) {
            return 32;
        }
    }

    void openMenu(Player p) {
        Menu m = new Menu();
        m.inv = Bukkit.createInventory(m, 45, "\u00a76\u00a7lWild West Armory");
        int slot = 10;
        for (Gun g : GUNS.values()) {
            ItemStack it = makeGun(g.id);
            m.inv.setItem(slot++, it);
        }
        m.inv.setItem(16, makeTurret());
        slot = 28;
        for (Ammo am : AMMO.values()) m.inv.setItem(slot++, makeAmmo(am.id, 1));
        p.openInventory(m.inv);
        say(p, "Click a gun or turret to take it. Click ammo for 16 (shift-click for 64).");
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) return;
        ItemStack it = e.getCurrentItem();
        if (it == null || it.getType() == Material.AIR || !p.hasPermission("brineland.guns")) return;
        ItemStack give;
        String am = ammoOf(it);
        if (am != null) give = makeAmmo(am, e.isShiftClick() ? 64 : 16);
        else if (isTurretItem(it)) give = makeTurret();
        else {
            Gun g = gunOf(it);
            give = g == null ? null : makeGun(g.id);
        }
        if (give != null) give(p, p, give);
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> o = new ArrayList<>();
        if (c.getName().equalsIgnoreCase("ammo")) {
            if (a.length == 1) o.addAll(AMMO.keySet());
            else if (a.length == 2) o.addAll(Arrays.asList("16", "32", "64"));
        } else if (a.length == 1) o.addAll(Tab.of("list", "give", "ammo", "turret"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("give")) o.addAll(GUNS.keySet());
        else if (a.length == 2 && a[0].equalsIgnoreCase("ammo")) o.addAll(AMMO.keySet());
        else if ((a.length == 3 && a[0].equalsIgnoreCase("give")) || (a.length == 2 && a[0].equalsIgnoreCase("turret"))
                || (a.length == 4 && a[0].equalsIgnoreCase("ammo"))) o.addAll(Tab.players());
        return Tab.filter(o, a);
    }
}
