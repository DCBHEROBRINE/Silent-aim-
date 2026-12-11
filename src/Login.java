package me.brineland;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.potion.*;
import org.bukkit.scheduler.BukkitTask;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.*;

/**
 * Login / Register system with darkness overlay.
 * Commands: /login <password>, /register <password> <confirm>, /changepassword <old> <new> <confirm>
 */
public class Login implements Listener {

    final Brineland pl;
    final File file;
    YamlConfiguration cfg;
    // players who haven't authenticated yet this session
    final Set<UUID> pending = ConcurrentHashMap.newKeySet();
    final Map<UUID, float[]> originalSpeeds = new HashMap<>();
    final Map<UUID, Integer> failures = new HashMap<>();
    final Map<UUID, Long> lockedUntil = new HashMap<>();
    // scheduled tasks that remind players to log in
    final Map<UUID, BukkitTask> reminders = new HashMap<>();

    public Login(Brineland pl) {
        this.pl = pl;
        file = new File(pl.getDataFolder(), "auth.yml");
        cfg = YamlConfiguration.loadConfiguration(file);
        Bukkit.getPluginManager().registerEvents(this, pl);
        for (String c : new String[]{"login", "register", "changepassword"}) {
            PluginCommand pc = pl.getCommand(c);
            if (pc == null) return; // safety
            pc.setExecutor(this::onCmd);
        }
    }

    // ── Password storage ────────────────────────────────────────────────────
    boolean hasAccount(UUID uuid) {
        return cfg.getString("players." + uuid + ".hash") != null;
    }

    boolean checkPassword(UUID uuid, String pw) {
        return PasswordHash.verify(pw, cfg.getString("players." + uuid + ".hash"));
    }

    boolean savePassword(UUID uuid, String pw) {
        String key = "players." + uuid + ".hash";
        String previous = cfg.getString(key);
        try {
            cfg.set(key, PasswordHash.create(pw));
            cfg.save(file);
            return true;
        } catch (Exception ex) {
            cfg.set(key, previous);
            pl.getLogger().severe("Could not save authentication data: " + ex.getMessage());
            return false;
        }
    }

    boolean locked(Player player) {
        long remaining = lockedUntil.getOrDefault(player.getUniqueId(), 0L) - System.currentTimeMillis();
        if (remaining <= 0) return false;
        player.sendMessage(ChatColor.RED + "Too many attempts. Try again later.");
        return true;
    }

    void failed(Player player) {
        UUID id = player.getUniqueId();
        if (failures.merge(id, 1, Integer::sum) >= 5) {
            failures.remove(id);
            lockedUntil.put(id, System.currentTimeMillis() + 60_000L);
        }
    }

    // ── login state ───────────────────────────────────────────────────────────

    boolean isAuthenticated(Player p) {
        return !pending.contains(p.getUniqueId());
    }

    void freezePlayer(Player p) {
        pending.add(p.getUniqueId());
        originalSpeeds.putIfAbsent(p.getUniqueId(), new float[]{p.getWalkSpeed(), p.getFlySpeed()});
        // darkness + blindness so the world is hidden until they log in
        p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 999999, 1, false, false, false));
        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 999999, 1, false, false, false));
        p.setWalkSpeed(0f);
        p.setFlySpeed(0.001f);
        // schedule a reminder every 5 seconds
        BukkitTask t = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (!p.isOnline()) return;
            if (hasAccount(p.getUniqueId()))
                p.sendMessage(ChatColor.RED + "▶  Please type " + ChatColor.GOLD + "/login <password>" + ChatColor.RED + " to authenticate.");
            else
                p.sendMessage(ChatColor.RED + "▶  New player! Type " + ChatColor.GOLD + "/register <password> <confirm>" + ChatColor.RED + " to create an account.");
        }, 0, 100);
        reminders.put(p.getUniqueId(), t);
    }

    void unfreezePlayer(Player p) {
        pending.remove(p.getUniqueId());
        p.removePotionEffect(PotionEffectType.DARKNESS);
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        float[] speeds = originalSpeeds.remove(p.getUniqueId());
        if (speeds != null) { p.setWalkSpeed(speeds[0]); p.setFlySpeed(speeds[1]); }
        failures.remove(p.getUniqueId());
        lockedUntil.remove(p.getUniqueId());
        BukkitTask t = reminders.remove(p.getUniqueId());
        if (t != null) t.cancel();
        p.sendMessage(ChatColor.GREEN + "✔  Authenticated! Welcome back, " + p.getName() + "!");
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
    }

    // ── events ────────────────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        freezePlayer(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent e) {
        pending.remove(e.getPlayer().getUniqueId());
        float[] speeds = originalSpeeds.remove(e.getPlayer().getUniqueId());
        if (speeds != null) { e.getPlayer().setWalkSpeed(speeds[0]); e.getPlayer().setFlySpeed(speeds[1]); }
        e.getPlayer().removePotionEffect(PotionEffectType.DARKNESS);
        e.getPlayer().removePotionEffect(PotionEffectType.BLINDNESS);
        BukkitTask t = reminders.remove(e.getPlayer().getUniqueId());
        if (t != null) t.cancel();
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (pending.contains(e.getPlayer().getUniqueId()))
            e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        if (pending.contains(e.getPlayer().getUniqueId()))
            e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteract(org.bukkit.event.player.PlayerInteractEvent e) {
        if (pending.contains(e.getPlayer().getUniqueId()))
            e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInventory(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && pending.contains(p.getUniqueId()))
            e.setCancelled(true);
    }

    // block command use while pending, except auth commands
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCmd(PlayerCommandPreprocessEvent e) {
        if (!pending.contains(e.getPlayer().getUniqueId())) return;
        String cmd = e.getMessage().toLowerCase().split(" ")[0];
        if (cmd.equals("/login") || cmd.equals("/register") || cmd.equals("/changepassword")) return;
        e.setCancelled(true);
        e.getPlayer().sendMessage(ChatColor.RED + "You must log in first!");
    }

    // ── command handler ───────────────────────────────────────────────────────

    boolean onCmd(CommandSender s, Command c, String lbl, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        switch (c.getName().toLowerCase()) {
            case "login" -> {
                if (!pending.contains(p.getUniqueId())) { p.sendMessage(ChatColor.YELLOW + "Already logged in."); return true; }
                if (!hasAccount(p.getUniqueId())) { p.sendMessage(ChatColor.RED + "No account found. Use /register <password> <confirm>."); return true; }
                if (a.length < 1) { p.sendMessage(ChatColor.RED + "Usage: /login <password>"); return true; }
                if (locked(p)) return true;
                if (checkPassword(p.getUniqueId(), a[0])) {
                    String oldHash = cfg.getString("players." + p.getUniqueId() + ".hash");
                    if (PasswordHash.needsUpgrade(oldHash) && !savePassword(p.getUniqueId(), a[0])) {
                        p.sendMessage(ChatColor.RED + "Could not update your account; contact an admin."); return true;
                    }
                    unfreezePlayer(p);
                } else { failed(p); p.sendMessage(ChatColor.RED + "✗  Wrong password!"); }
            }
            case "register" -> {
                if (!pending.contains(p.getUniqueId())) { p.sendMessage(ChatColor.YELLOW + "Already logged in."); return true; }
                if (hasAccount(p.getUniqueId())) { p.sendMessage(ChatColor.RED + "Account already exists. Use /login <password>."); return true; }
                if (a.length < 2) { p.sendMessage(ChatColor.RED + "Usage: /register <password> <confirm>"); return true; }
                if (!a[0].equals(a[1])) { p.sendMessage(ChatColor.RED + "✗  Passwords don't match!"); return true; }
                if (a[0].length() < 8 || a[0].length() > 128) { p.sendMessage(ChatColor.RED + "Password must be 8–128 characters."); return true; }
                if (!savePassword(p.getUniqueId(), a[0])) { p.sendMessage(ChatColor.RED + "Could not save account; contact an admin."); return true; }
                p.sendMessage(ChatColor.GREEN + "✔  Account created!");
                unfreezePlayer(p);
            }
            case "changepassword" -> {
                if (pending.contains(p.getUniqueId())) { p.sendMessage(ChatColor.RED + "Log in first."); return true; }
                if (!hasAccount(p.getUniqueId())) { p.sendMessage(ChatColor.RED + "No account found."); return true; }
                if (a.length < 3) { p.sendMessage(ChatColor.RED + "Usage: /changepassword <old> <new> <confirm>"); return true; }
                if (locked(p)) return true;
                if (!checkPassword(p.getUniqueId(), a[0])) { failed(p); p.sendMessage(ChatColor.RED + "✗  Old password is wrong."); return true; }
                if (!a[1].equals(a[2])) { p.sendMessage(ChatColor.RED + "✗  New passwords don't match!"); return true; }
                if (a[1].length() < 8 || a[1].length() > 128) { p.sendMessage(ChatColor.RED + "Password must be 8–128 characters."); return true; }
                if (!savePassword(p.getUniqueId(), a[1])) { p.sendMessage(ChatColor.RED + "Could not save password; contact an admin."); return true; }
                failures.remove(p.getUniqueId());
                p.sendMessage(ChatColor.GREEN + "✔  Password changed successfully!");
            }
        }
        return true;
    }
}
