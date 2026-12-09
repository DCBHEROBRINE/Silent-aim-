package me.brineland;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Simple custom-item library: /ei editor|create|give|giveall|take|clear|reload|delete. Data in items.yml. */
public class Items implements CommandExecutor, TabCompleter, Listener {

    static class EG implements InventoryHolder {
        List<String> ids = new ArrayList<>();
        Inventory inv;

        public Inventory getInventory() {
            return inv;
        }
    }

    final JavaPlugin pl;
    final File file;
    final NamespacedKey KEY;
    YamlConfiguration cfg;

    public Items(JavaPlugin pl) {
        this.pl = pl;
        KEY = new NamespacedKey(pl, "ei_id");
        pl.getDataFolder().mkdirs();
        file = new File(pl.getDataFolder(), "items.yml");
        cfg = YamlConfiguration.loadConfiguration(file);
        Bukkit.getPluginManager().registerEvents(this, pl);
        PluginCommand pc = pl.getCommand("ei");
        pc.setExecutor(this);
        pc.setTabCompleter(this);
    }

    void say(CommandSender s, String m) {
        s.sendMessage(Brineland.P + m);
    }

    void save() {
        try {
            cfg.save(file);
        } catch (IOException e) {
            pl.getLogger().warning("Could not save items.yml: " + e.getMessage());
        }
    }

    Set<String> ids() {
        ConfigurationSection s = cfg.getConfigurationSection("items");
        return s == null ? new TreeSet<>() : new TreeSet<>(s.getKeys(false));
    }

    ItemStack make(String id, int amount) {
        ItemStack base = cfg.getItemStack("items." + id);
        if (base == null) return null;
        ItemStack it = base.clone();
        ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, id);
        it.setItemMeta(m);
        it.setAmount(Math.max(1, Math.min(it.getMaxStackSize(), amount)));
        return it;
    }

    String tag(ItemStack it) {
        if (it == null || it.getType() == Material.AIR || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
    }

    void give(Player p, String id, int amount) {
        int left = amount;
        while (left > 0) {
            ItemStack it = make(id, left);
            if (it == null) return;
            left -= it.getAmount();
            p.getInventory().addItem(it).values().forEach(r -> p.getWorld().dropItemNaturally(p.getLocation(), r));
        }
    }

    int remove(Player p, String id, int max) {
        int removed = 0;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length && removed < max; i++) {
            String t = tag(c[i]);
            if (t == null || (id != null && !t.equals(id))) continue;
            int take = Math.min(c[i].getAmount(), max - removed);
            removed += take;
            if (take >= c[i].getAmount()) p.getInventory().setItem(i, null);
            else c[i].setAmount(c[i].getAmount() - take);
        }
        return removed;
    }

    void editor(Player p) {
        List<String> ids = new ArrayList<>(ids());
        EG g = new EG();
        g.inv = Bukkit.createInventory(g, 54, ChatColor.DARK_PURPLE + "Custom items (" + ids.size() + ")");
        for (int i = 0; i < Math.min(54, ids.size()); i++) {
            ItemStack it = make(ids.get(i), 1);
            if (it == null) continue;
            ItemMeta m = it.getItemMeta();
            List<String> lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<>();
            lore.add(ChatColor.GRAY + "id: " + ids.get(i));
            lore.add(ChatColor.GREEN + "Click: get 1  |  Shift-click: get a stack");
            m.setLore(lore);
            it.setItemMeta(m);
            g.inv.setItem(i, it);
            g.ids.add(ids.get(i));
        }
        p.openInventory(g.inv);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof EG) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof EG g)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) return;
        int i = e.getSlot();
        if (i < 0 || i >= g.ids.size() || !p.hasPermission("brineland.ei")) return;
        give(p, g.ids.get(i), e.isShiftClick() ? 64 : 1);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length < 1) return false;
        switch (a[0].toLowerCase()) {
            case "editor":
            case "show":
                if (!(s instanceof Player p)) {
                    say(s, "Players only.");
                    break;
                }
                editor(p);
                break;
            case "create": {
                if (!(s instanceof Player p) || a.length < 2) return false;
                ItemStack h = p.getInventory().getItemInMainHand();
                if (h.getType() == Material.AIR) {
                    say(p, "Hold the item you want to import.");
                    break;
                }
                ItemStack copy = h.clone();
                copy.setAmount(1);
                cfg.set("items." + a[1].toLowerCase().replaceAll("[^a-z0-9_-]", ""), copy);
                save();
                say(p, "Custom item '" + a[1].toLowerCase() + "' saved.");
                break;
            }
            case "delete":
                if (a.length < 2) return false;
                cfg.set("items." + a[1].toLowerCase(), null);
                save();
                say(s, "Deleted '" + a[1] + "'.");
                break;
            case "give": {
                if (a.length < 3) return false;
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) {
                    say(s, "Player not found.");
                    break;
                }
                if (make(a[2].toLowerCase(), 1) == null) {
                    say(s, "No custom item with that id.");
                    break;
                }
                give(t, a[2].toLowerCase(), a.length > 3 ? num(a[3]) : 1);
                say(s, "Gave " + t.getName() + " the item " + a[2] + ".");
                break;
            }
            case "giveall": {
                if (a.length < 2) return false;
                if (make(a[1].toLowerCase(), 1) == null) {
                    say(s, "No custom item with that id.");
                    break;
                }
                for (Player t : Bukkit.getOnlinePlayers()) give(t, a[1].toLowerCase(), a.length > 2 ? num(a[2]) : 1);
                say(s, "Gave the item to everyone online.");
                break;
            }
            case "take": {
                if (a.length < 3) return false;
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) {
                    say(s, "Player not found.");
                    break;
                }
                say(s, "Removed " + remove(t, a[2].toLowerCase(), a.length > 3 ? num(a[3]) : 1) + " item(s).");
                break;
            }
            case "clear": {
                if (a.length < 2) return false;
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) {
                    say(s, "Player not found.");
                    break;
                }
                say(s, "Removed " + remove(t, a.length > 2 ? a[2].toLowerCase() : null, Integer.MAX_VALUE) + " item(s).");
                break;
            }
            case "reload":
                cfg = YamlConfiguration.loadConfiguration(file);
                say(s, "Reloaded " + ids().size() + " custom item(s).");
                break;
            default:
                return false;
        }
        return true;
    }

    int num(String s) {
        try {
            return Math.max(1, Integer.parseInt(s));
        } catch (Exception e) {
            return 1;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> o = new ArrayList<>();
        if (a.length == 1) o.addAll(Tab.of("editor", "show", "create", "give", "giveall", "take", "clear", "reload", "delete"));
        else {
            String sub = a[0].toLowerCase();
            if (a.length == 2 && Set.of("give", "take", "clear").contains(sub)) o.addAll(Tab.players());
            else if (a.length == 2 && Set.of("giveall", "delete").contains(sub)) o.addAll(ids());
            else if (a.length == 3 && Set.of("give", "take", "clear").contains(sub)) o.addAll(ids());
        }
        return Tab.filter(o, a);
    }
}
