package me.brineland;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Built-in NPCs: /npc, /template, /citizens. Data lives in saves.yml. */
public class Npcs implements CommandExecutor, Listener {

    static class Npc {
        int id;
        String name;
        EntityType type;
        Location loc;
        boolean look = true, glow;
        List<String> cmds = new ArrayList<>();
        ItemStack hand;
        UUID entity;
    }

    final JavaPlugin pl;
    final File file;
    final NamespacedKey KEY;
    YamlConfiguration cfg;
    final Map<Integer, Npc> npcs = new HashMap<>();
    final Map<UUID, Integer> sel = new HashMap<>();
    Shops shops; // set by Brineland after Shops is created

    public Npcs(JavaPlugin pl) {
        this.pl = pl;
        KEY = new NamespacedKey(pl, "npc");
        pl.getDataFolder().mkdirs();
        file = new File(pl.getDataFolder(), "saves.yml");
        load();
        Bukkit.getPluginManager().registerEvents(this, pl);
        for (String c : new String[]{"npc", "template", "citizens"}) pl.getCommand(c).setExecutor(this);
        Bukkit.getScheduler().runTask(pl, this::spawnAll);
        Bukkit.getScheduler().runTaskTimer(pl, this::look, 20, 10);
    }

    // ------------------------------------------------------------ helpers
    static EntityType defType() {
        try {
            return EntityType.valueOf("MANNEQUIN");
        } catch (Exception e) {
            return EntityType.VILLAGER;
        }
    }

    static EntityType type(String s) {
        try {
            EntityType t = EntityType.valueOf(s.toUpperCase());
            return t.isSpawnable() && t.isAlive() ? t : null;
        } catch (Exception e) {
            return null;
        }
    }

    void say(CommandSender s, String m) {
        s.sendMessage(Brineland.P + m);
    }

    int num(String s) {
        try {
            return Integer.parseInt(s.replace("#", ""));
        } catch (Exception e) {
            return -1;
        }
    }

    String fmt(Location l) {
        return l.getWorld().getName() + " " + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ();
    }

    Npc sel(Player p) {
        Integer id = sel.get(p.getUniqueId());
        Npc n = id == null ? null : npcs.get(id);
        if (n == null) say(p, "No NPC selected. Use /npc select (look at one) or sneak + right-click an NPC.");
        return n;
    }

    // ------------------------------------------------------------ storage
    void load() {
        cfg = YamlConfiguration.loadConfiguration(file);
        npcs.clear();
        ConfigurationSection s = cfg.getConfigurationSection("npcs");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                String b = "npcs." + k + ".";
                Npc n = new Npc();
                n.id = Integer.parseInt(k);
                n.name = cfg.getString(b + "name", "NPC");
                n.type = EntityType.valueOf(cfg.getString(b + "type", "VILLAGER"));
                n.loc = (Location) cfg.get(b + "loc");
                n.look = cfg.getBoolean(b + "look", true);
                n.glow = cfg.getBoolean(b + "glow");
                n.cmds = new ArrayList<>(cfg.getStringList(b + "cmds"));
                n.hand = cfg.getItemStack(b + "hand");
                String u = cfg.getString(b + "entity");
                if (u != null) n.entity = UUID.fromString(u);
                if (n.loc != null) npcs.put(n.id, n);
            } catch (Exception ex) {
                pl.getLogger().warning("Skipping broken NPC entry '" + k + "' in saves.yml");
            }
        }
    }

    void save() {
        cfg.set("npcs", null);
        for (Npc n : npcs.values()) {
            String b = "npcs." + n.id + ".";
            cfg.set(b + "name", n.name);
            cfg.set(b + "type", n.type.name());
            cfg.set(b + "loc", n.loc);
            cfg.set(b + "look", n.look);
            cfg.set(b + "glow", n.glow);
            cfg.set(b + "cmds", n.cmds);
            cfg.set(b + "hand", n.hand);
            cfg.set(b + "entity", n.entity == null ? null : n.entity.toString());
        }
        try {
            cfg.save(file);
        } catch (IOException e) {
            pl.getLogger().warning("Could not save saves.yml: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------ entities
    Entity find(Npc n) {
        if (n.entity == null || n.loc.getWorld() == null) return null;
        n.loc.getChunk().load();
        return Bukkit.getEntity(n.entity);
    }

    void spawn(Npc n) {
        Entity old = find(n);
        if (old != null) old.remove();
        if (n.loc.getWorld() == null) return;
        Entity e = n.loc.getWorld().spawnEntity(n.loc, n.type);
        n.entity = e.getUniqueId();
        apply(n, e);
    }

    void apply(Npc n, Entity e) {
        e.getPersistentDataContainer().set(KEY, PersistentDataType.INTEGER, n.id);
        e.setCustomName(ChatColor.translateAlternateColorCodes('&', n.name));
        e.setCustomNameVisible(true);
        e.setInvulnerable(true);
        e.setSilent(true);
        e.setPersistent(true);
        e.setGlowing(n.glow);
        if (e instanceof LivingEntity le) {
            le.setAI(false);
            le.setRemoveWhenFarAway(false);
            le.setCollidable(false);
            if (le.getEquipment() != null)
                le.getEquipment().setItemInMainHand(n.hand == null ? new ItemStack(Material.AIR) : n.hand);
        }
    }

    void ensure(Npc n) {
        Entity e = find(n);
        if (e == null || e.isDead()) spawn(n);
        else apply(n, e);
    }

    void spawnAll() {
        for (Npc n : npcs.values()) ensure(n);
        save();
    }

    Npc make(String name, Location loc, EntityType t) {
        Npc n = new Npc();
        int id = 1;
        while (npcs.containsKey(id)) id++;
        n.id = id;
        n.name = name;
        n.loc = loc.clone();
        n.type = t;
        npcs.put(id, n);
        spawn(n);
        save();
        return n;
    }

    void delete(Npc n) {
        Entity e = find(n);
        if (e != null) e.remove();
        npcs.remove(n.id);
        if (shops != null) shops.removeLinked(n.id);
        save();
    }

    int clean() {
        int c = 0;
        for (World w : Bukkit.getWorlds())
            for (Entity e : w.getEntities()) {
                Integer id = e.getPersistentDataContainer().get(KEY, PersistentDataType.INTEGER);
                if (id == null) continue;
                Npc n = npcs.get(id);
                if (n == null || !e.getUniqueId().equals(n.entity)) {
                    e.remove();
                    c++;
                }
            }
        return c;
    }

    void look() {
        for (Npc n : npcs.values()) {
            if (!n.look || n.entity == null) continue;
            Entity e = Bukkit.getEntity(n.entity);
            if (e == null) continue;
            Player best = null;
            double bd = 64;
            for (Player p : e.getWorld().getPlayers()) {
                double d = p.getLocation().distanceSquared(e.getLocation());
                if (d < bd) {
                    bd = d;
                    best = p;
                }
            }
            if (best == null) continue;
            Location f = e.getLocation(), t = best.getEyeLocation();
            double dx = t.getX() - f.getX(), dz = t.getZ() - f.getZ();
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(t.getY() - (f.getY() + 1.6), Math.sqrt(dx * dx + dz * dz)));
            e.setRotation(yaw, pitch);
        }
    }

    // ------------------------------------------------------------ click
    @EventHandler
    public void onClick(PlayerInteractEntityEvent e) {
        Integer id = e.getRightClicked().getPersistentDataContainer().get(KEY, PersistentDataType.INTEGER);
        if (id == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Npc n = npcs.get(id);
        if (n == null) return;
        Player p = e.getPlayer();
        if (p.isSneaking() && p.hasPermission("brineland.admin")) {
            sel.put(p.getUniqueId(), id);
            say(p, "Selected NPC #" + id + " (" + n.name + ").");
            return;
        }
        for (String c : n.cmds) {
            String x = c.replace("{player}", p.getName());
            if (x.startsWith("console:")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), x.substring(8));
            else p.performCommand(x);
        }
        if (shops != null) shops.openForNpc(id, p);
    }

    // ------------------------------------------------------------ commands
    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        switch (c.getName().toLowerCase()) {
            case "npc": return npcCmd(s, a);
            case "template": return templateCmd(s, a);
            default: return citizensCmd(s, a);
        }
    }

    boolean citizensCmd(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        switch (a[0].toLowerCase()) {
            case "save":
                save();
                say(s, "Saved " + npcs.size() + " NPC(s) to saves.yml.");
                break;
            case "reload":
                load();
                spawnAll();
                say(s, "Reloaded saves.yml (" + npcs.size() + " NPCs).");
                break;
            case "clean":
                say(s, "Removed " + clean() + " ghost NPC entity(ies).");
                break;
            default:
                return false;
        }
        return true;
    }

    boolean templateCmd(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        String sub = a[0].toLowerCase();
        if (sub.equals("list")) {
            ConfigurationSection t = cfg.getConfigurationSection("templates");
            say(s, "Templates: " + (t == null || t.getKeys(false).isEmpty() ? "none" : String.join(", ", t.getKeys(false))));
            return true;
        }
        if (a.length < 2) return false;
        String key = a[1].toLowerCase().replaceAll("[^a-z0-9_-]", "");
        String b = "templates." + key + ".";
        if (sub.equals("delete")) {
            cfg.set("templates." + key, null);
            save();
            say(s, "Template deleted.");
            return true;
        }
        if (!(s instanceof Player p)) {
            say(s, "Players only.");
            return true;
        }
        Npc n = sel(p);
        if (n == null) return true;
        if (sub.equals("create")) {
            cfg.set(b + "type", n.type.name());
            cfg.set(b + "look", n.look);
            cfg.set(b + "glow", n.glow);
            cfg.set(b + "cmds", n.cmds);
            cfg.set(b + "hand", n.hand);
            save();
            say(p, "Template '" + key + "' saved from NPC #" + n.id + ".");
        } else if (sub.equals("apply")) {
            if (!cfg.contains("templates." + key)) {
                say(p, "No such template.");
                return true;
            }
            try {
                n.type = EntityType.valueOf(cfg.getString(b + "type"));
            } catch (Exception ignored) {
            }
            n.look = cfg.getBoolean(b + "look", true);
            n.glow = cfg.getBoolean(b + "glow");
            n.cmds = new ArrayList<>(cfg.getStringList(b + "cmds"));
            n.hand = cfg.getItemStack(b + "hand");
            spawn(n);
            save();
            say(p, "Template '" + key + "' applied to NPC #" + n.id + ".");
        } else return false;
        return true;
    }

    boolean npcCmd(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        String sub = a[0].toLowerCase();
        if (sub.equals("list")) {
            if (npcs.isEmpty()) say(s, "No NPCs yet.");
            for (Npc n : new TreeMap<>(npcs).values())
                s.sendMessage(ChatColor.GRAY + " #" + n.id + " " + ChatColor.WHITE + n.name + ChatColor.GRAY + " ["
                        + n.type.name().toLowerCase() + "] " + fmt(n.loc));
            return true;
        }
        if (!(s instanceof Player p)) {
            say(s, "Players only.");
            return true;
        }
        if (sub.equals("create")) {
            if (a.length < 2) return false;
            EntityType t = a.length > 2 ? type(a[2]) : defType();
            if (t == null) {
                say(p, "Unknown or unspawnable mob type.");
                return true;
            }
            Npc n = make(a[1].replace('_', ' '), p.getLocation(), t);
            sel.put(p.getUniqueId(), n.id);
            say(p, "Created NPC #" + n.id + " (" + n.name + "). It is now selected.");
            return true;
        }
        if (sub.equals("select")) {
            Npc n = null;
            if (a.length > 1) n = npcs.get(num(a[1]));
            else {
                RayTraceResult r = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(),
                        10, 0.5, en -> en.getPersistentDataContainer().has(KEY, PersistentDataType.INTEGER));
                if (r != null && r.getHitEntity() != null)
                    n = npcs.get(r.getHitEntity().getPersistentDataContainer().get(KEY, PersistentDataType.INTEGER));
            }
            if (n == null) {
                say(p, "NPC not found. Look at one or use /npc select <id>.");
                return true;
            }
            sel.put(p.getUniqueId(), n.id);
            say(p, "Selected NPC #" + n.id + " (" + n.name + ").");
            return true;
        }
        Npc n = sel(p);
        if (n == null) return true;
        switch (sub) {
            case "remove":
                delete(n);
                sel.remove(p.getUniqueId());
                say(p, "NPC removed.");
                return true;
            case "rename":
                if (a.length < 2) return false;
                n.name = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
                ensure(n);
                break;
            case "tphere": {
                Entity e = find(n);
                n.loc = p.getLocation();
                if (e != null) e.teleport(n.loc);
                else spawn(n);
                break;
            }
            case "tp":
                p.teleport(n.loc);
                return true;
            case "type": {
                if (a.length < 2) return false;
                EntityType t = type(a[1]);
                if (t == null) {
                    say(p, "Unknown or unspawnable mob type.");
                    return true;
                }
                n.type = t;
                spawn(n);
                break;
            }
            case "lookclose":
                n.look = !n.look;
                say(p, "Look-close " + (n.look ? "on." : "off."));
                break;
            case "glow":
                n.glow = !n.glow;
                ensure(n);
                break;
            case "hand": {
                ItemStack h = p.getInventory().getItemInMainHand();
                n.hand = h.getType() == Material.AIR ? null : h.clone();
                ensure(n);
                break;
            }
            case "command": {
                if (a.length < 2) return false;
                if (a[1].equalsIgnoreCase("clear")) n.cmds.clear();
                else if (a[1].equalsIgnoreCase("list")) {
                    for (int i = 0; i < n.cmds.size(); i++) say(p, (i + 1) + ". " + n.cmds.get(i));
                    return true;
                } else if (a[1].equalsIgnoreCase("add") && a.length > 2) {
                    String cmd = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
                    n.cmds.add(cmd.startsWith("/") ? cmd.substring(1) : cmd);
                } else return false;
                break;
            }
            default:
                return false;
        }
        save();
        say(p, "NPC #" + n.id + " updated.");
        return true;
    }
}
