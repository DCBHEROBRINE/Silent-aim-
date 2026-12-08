package me.brineland;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Skin changer + back cosmetic ("cape") for Brineland. */
public class Cosmetics implements Listener, CommandExecutor {

    static final String[] COLORS = {"WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY",
            "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"};

    static class CG implements InventoryHolder {
        String type;
        List<String> data = new ArrayList<>();
        Inventory inv;

        public Inventory getInventory() {
            return inv;
        }
    }

    private final JavaPlugin pl;
    private final File file;
    private final YamlConfiguration cfg;
    private final Map<UUID, BlockDisplay> capes = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public Cosmetics(JavaPlugin pl) {
        this.pl = pl;
        pl.getDataFolder().mkdirs();
        file = new File(pl.getDataFolder(), "cosmetics.yml");
        cfg = YamlConfiguration.loadConfiguration(file);
        Bukkit.getPluginManager().registerEvents(this, pl);
        pl.getCommand("skin").setExecutor(this);
        pl.getCommand("cape").setExecutor(this);
        Bukkit.getScheduler().runTaskTimer(pl, this::tickCapes, 1, 1);
    }

    // ------------------------------------------------------------ helpers
    void say(Player p, String m) {
        p.sendMessage(Brineland.P + m);
    }

    void save() {
        try {
            cfg.save(file);
        } catch (IOException e) {
            pl.getLogger().warning("Could not save cosmetics.yml: " + e.getMessage());
        }
    }

    ProfileProperty tex(PlayerProfile pr) {
        for (ProfileProperty pp : pr.getProperties()) if (pp.getName().equals("textures")) return pp;
        return null;
    }

    // ------------------------------------------------------------ skins
    void skinByName(Player p, String name) {
        long now = System.currentTimeMillis();
        if (cooldown.getOrDefault(p.getUniqueId(), 0L) > now) {
            say(p, "Please wait a few seconds before changing skin again.");
            return;
        }
        cooldown.put(p.getUniqueId(), now + 10000);
        say(p, "Looking up the skin of '" + name + "'...");
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
            ProfileProperty found = null;
            try {
                PlayerProfile pr = Bukkit.createProfile(name);
                if (pr.complete(true)) found = tex(pr);
            } catch (Exception ignored) {
            }
            final ProfileProperty result = found;
            Bukkit.getScheduler().runTask(pl, () -> {
                if (result == null) {
                    say(p, "No skin found for '" + name + "'. Use a real Minecraft username.");
                    return;
                }
                applySkin(p, result, true);
                say(p, "Skin changed to " + name + "'s skin. Others see it now; rejoin to see it on yourself.");
            });
        });
    }

    void applySkin(Player p, ProfileProperty tx, boolean store) {
        String u = p.getUniqueId().toString();
        if (store) {
            if (!cfg.contains("orig." + u)) {
                ProfileProperty o = tex(p.getPlayerProfile());
                cfg.set("orig." + u + ".v", o == null ? "" : o.getValue());
                cfg.set("orig." + u + ".s", o == null ? null : o.getSignature());
            }
            cfg.set("skins." + u + ".v", tx.getValue());
            cfg.set("skins." + u + ".s", tx.getSignature());
            save();
        }
        PlayerProfile pr = p.getPlayerProfile();
        pr.setProperty(tx);
        p.setPlayerProfile(pr);
        refresh(p);
    }

    void resetSkin(Player p) {
        String u = p.getUniqueId().toString();
        if (!cfg.contains("skins." + u)) {
            say(p, "You are not using a custom skin.");
            return;
        }
        String v = cfg.getString("orig." + u + ".v");
        String sig = cfg.getString("orig." + u + ".s");
        cfg.set("skins." + u, null);
        cfg.set("orig." + u, null);
        save();
        if (v != null && !v.isEmpty()) {
            applySkin(p, new ProfileProperty("textures", v, sig), false);
        } else {
            PlayerProfile pr = p.getPlayerProfile();
            pr.removeProperty("textures");
            p.setPlayerProfile(pr);
            refresh(p);
        }
        say(p, "Your original skin is back. Rejoin to see it on yourself.");
    }

    /** Re-sends the player to everyone else so they see the new skin. */
    void refresh(Player p) {
        for (Player o : Bukkit.getOnlinePlayers()) if (o != p) o.hidePlayer(pl, p);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            for (Player o : Bukkit.getOnlinePlayers()) if (o != p) o.showPlayer(pl, p);
        }, 3L);
    }

    // ------------------------------------------------------------ capes
    Material capeMat(String color) {
        return Material.matchMaterial(color.toUpperCase() + "_CONCRETE");
    }

    BlockDisplay plate(Player p, Material m) {
        return p.getWorld().spawn(p.getLocation(), BlockDisplay.class, e -> {
            e.setBlock(m.createBlockData());
            e.setPersistent(false);
            e.setTeleportDuration(2);
            e.setTransformation(new Transformation(new Vector3f(-0.3f, 0.55f, -0.2f), new AxisAngle4f(),
                    new Vector3f(0.6f, 0.9f, 0.06f), new AxisAngle4f()));
        });
    }

    void setCape(Player p, String color, boolean store) {
        Material m = capeMat(color);
        if (m == null) {
            say(p, "Unknown color. Colors: " + String.join(", ", COLORS).toLowerCase());
            return;
        }
        removeCape(p);
        capes.put(p.getUniqueId(), plate(p, m));
        if (store) {
            cfg.set("capes." + p.getUniqueId(), color.toUpperCase());
            save();
        }
    }

    void removeCape(Player p) {
        BlockDisplay d = capes.remove(p.getUniqueId());
        if (d != null) d.remove();
    }

    void tickCapes() {
        Iterator<Map.Entry<UUID, BlockDisplay>> it = capes.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, BlockDisplay> en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            BlockDisplay d = en.getValue();
            if (p == null || !p.isOnline() || p.isDead() || d.isDead()) {
                d.remove();
                it.remove();
                continue;
            }
            if (!d.getWorld().equals(p.getWorld())) {
                Material m = d.getBlock().getMaterial();
                d.remove();
                en.setValue(plate(p, m));
                continue;
            }
            Location l = p.getLocation();
            l.setPitch(0);
            d.teleport(l);
        }
    }

    // ------------------------------------------------------------ GUIs
    void openSkinGui(Player p) {
        CG g = new CG();
        g.type = "skin";
        g.inv = Bukkit.createInventory(g, 54, ChatColor.DARK_AQUA + "Skins - click a player to copy");
        int i = 0;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (i >= 45) break;
            ItemStack it = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta sm = (SkullMeta) it.getItemMeta();
            sm.setOwningPlayer(o);
            sm.setDisplayName(ChatColor.AQUA + o.getName());
            it.setItemMeta(sm);
            g.inv.setItem(i++, it);
            g.data.add(o.getUniqueId().toString());
        }
        ItemStack r = new ItemStack(Material.BARRIER);
        ItemMeta rm = r.getItemMeta();
        rm.setDisplayName(ChatColor.RED + "Reset to my own skin");
        r.setItemMeta(rm);
        g.inv.setItem(49, r);
        p.openInventory(g.inv);
    }

    void openCapeGui(Player p) {
        CG g = new CG();
        g.type = "cape";
        g.inv = Bukkit.createInventory(g, 27, ChatColor.DARK_PURPLE + "Choose your back cape");
        for (int i = 0; i < COLORS.length; i++) {
            Material m = capeMat(COLORS[i]);
            ItemStack it = new ItemStack(m != null ? m : Material.PAPER);
            ItemMeta im = it.getItemMeta();
            im.setDisplayName(ChatColor.AQUA + COLORS[i].toLowerCase().replace('_', ' ') + " cape");
            it.setItemMeta(im);
            g.inv.setItem(i, it);
            g.data.add(COLORS[i]);
        }
        ItemStack r = new ItemStack(Material.BARRIER);
        ItemMeta rm = r.getItemMeta();
        rm.setDisplayName(ChatColor.RED + "Remove cape");
        r.setItemMeta(rm);
        g.inv.setItem(22, r);
        p.openInventory(g.inv);
    }

    // ------------------------------------------------------------ commands
    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player p)) {
            s.sendMessage(Brineland.P + "Players only.");
            return true;
        }
        if (c.getName().equalsIgnoreCase("skin")) {
            if (a.length == 0 || a[0].equalsIgnoreCase("gui")) openSkinGui(p);
            else if (a[0].equalsIgnoreCase("reset")) resetSkin(p);
            else skinByName(p, a[0]);
        } else {
            if (a.length == 0 || a[0].equalsIgnoreCase("gui")) openCapeGui(p);
            else if (a[0].equalsIgnoreCase("off")) {
                removeCape(p);
                cfg.set("capes." + p.getUniqueId(), null);
                save();
                say(p, "Cape removed.");
            } else {
                setCape(p, a[0].replace('-', '_'), true);
                if (capes.containsKey(p.getUniqueId())) say(p, "Cape equipped!");
            }
        }
        return true;
    }

    // ------------------------------------------------------------ events
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        String u = p.getUniqueId().toString();
        String v = cfg.getString("skins." + u + ".v");
        if (v != null && !v.isEmpty()) {
            PlayerProfile pr = p.getPlayerProfile();
            pr.setProperty(new ProfileProperty("textures", v, cfg.getString("skins." + u + ".s")));
            p.setPlayerProfile(pr);
            Bukkit.getScheduler().runTaskLater(pl, () -> refresh(p), 20L);
        }
        String cape = cfg.getString("capes." + u);
        if (cape != null) Bukkit.getScheduler().runTaskLater(pl, () -> setCape(p, cape, false), 30L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        String cape = cfg.getString("capes." + p.getUniqueId());
        if (cape != null) Bukkit.getScheduler().runTaskLater(pl, () -> setCape(p, cape, false), 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        removeCape(e.getPlayer());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof CG) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof CG g)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getInventory()) return;
        int i = e.getSlot();
        if (g.type.equals("skin")) {
            if (i == 49) {
                p.closeInventory();
                resetSkin(p);
                return;
            }
            if (i < 0 || i >= g.data.size()) return;
            p.closeInventory();
            Player t = Bukkit.getPlayer(UUID.fromString(g.data.get(i)));
            if (t == null) {
                say(p, "That player is offline.");
                return;
            }
            ProfileProperty tx = tex(t.getPlayerProfile());
            if (tx == null) {
                say(p, t.getName() + " has no skin data.");
                return;
            }
            applySkin(p, tx, true);
            say(p, "You now use " + t.getName() + "'s skin. Others see it now; rejoin to see it on yourself.");
        } else {
            if (i == 22) {
                p.closeInventory();
                removeCape(p);
                cfg.set("capes." + p.getUniqueId(), null);
                save();
                say(p, "Cape removed.");
                return;
            }
            if (i < 0 || i >= g.data.size()) return;
            p.closeInventory();
            setCape(p, g.data.get(i), true);
            say(p, "Cape equipped!");
        }
    }
}
