package me.brineland;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Login system: /register, /login, /changepassword, /logout and the admin command /auth.
 * Until a player logs in they are frozen, invulnerable, in darkness and cannot chat, use commands, build or open
 * inventories. Passwords are never stored: only a salted PBKDF2-HMAC-SHA256 hash in plugins/Brineland/auth.yml.
 */
public class Auth implements CommandExecutor, TabCompleter, Listener {

    static final int ITERATIONS = 210_000;
    static final Set<String> ALLOWED_CMDS = Set.of("login", "l", "log", "register", "reg");
    static final SecureRandom RNG = new SecureRandom();

    final JavaPlugin pl;
    final File file;
    YamlConfiguration cfg;
    final Set<UUID> pending = ConcurrentHashMap.newKeySet();
    final Map<UUID, Long> since = new ConcurrentHashMap<>();
    final Map<UUID, Integer> fails = new ConcurrentHashMap<>();
    final Map<String, Long> locks = new ConcurrentHashMap<>();
    final Set<UUID> busy = ConcurrentHashMap.newKeySet(); // a hash is being computed for this player

    public Auth(JavaPlugin pl) {
        this.pl = pl;
        pl.getDataFolder().mkdirs();
        file = new File(pl.getDataFolder(), "auth.yml");
        load();
        Bukkit.getPluginManager().registerEvents(this, pl);
        for (String c : new String[]{"login", "register", "changepassword", "logout", "auth"}) {
            PluginCommand pc = pl.getCommand(c);
            if (pc != null) {
                pc.setExecutor(this);
                pc.setTabCompleter(this);
            }
        }
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 40, 40);
        for (Player p : Bukkit.getOnlinePlayers()) lock(p); // after a reload everybody must log in again
    }

    // ------------------------------------------------------------ settings and storage
    void load() {
        cfg = YamlConfiguration.loadConfiguration(file);
        cfg.addDefault("settings.enabled", true);
        cfg.addDefault("settings.min-length", 6);
        cfg.addDefault("settings.max-length", 64);
        cfg.addDefault("settings.timeout-seconds", 90);
        cfg.addDefault("settings.max-attempts", 4);
        cfg.addDefault("settings.lockout-minutes", 5);
        cfg.addDefault("settings.session-minutes", 0); // 0 = always ask. >0 = auto login from the same IP
        cfg.addDefault("settings.darkness", true);
        cfg.addDefault("settings.blindness", false);
        cfg.options().copyDefaults(true);
        write(cfg.saveToString());
    }

    synchronized void write(String data) {
        try {
            Files.writeString(file.toPath(), data);
        } catch (IOException e) {
            pl.getLogger().warning("Could not save auth.yml: " + e.getMessage());
        }
    }

    void save() {
        final String data = cfg.saveToString();
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> write(data));
    }

    void shutdown() {
        write(cfg.saveToString());
    }

    int num(String key) {
        return cfg.getInt("settings." + key);
    }

    boolean enabled() {
        return cfg.getBoolean("settings.enabled", true);
    }

    boolean registered(UUID u) {
        return cfg.getString("users." + u + ".hash") != null;
    }

    public boolean loggedIn(Player p) {
        return !enabled() || !pending.contains(p.getUniqueId());
    }

    String ip(Player p) {
        return p.getAddress() == null || p.getAddress().getAddress() == null ? "?" : p.getAddress().getAddress().getHostAddress();
    }

    void say(CommandSender s, String m) {
        s.sendMessage(Brineland.P + m);
    }

    // ------------------------------------------------------------ hashing (always off the main thread)
    static byte[] pbkdf2(String pw, byte[] salt, int iter) {
        PBEKeySpec spec = new PBEKeySpec(pw.toCharArray(), salt, iter, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        } finally {
            spec.clearPassword();
        }
    }

    static String hash(String pw) {
        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        return "pbkdf2$" + ITERATIONS + "$" + Base64.getEncoder().encodeToString(salt) + "$"
                + Base64.getEncoder().encodeToString(pbkdf2(pw, salt, ITERATIONS));
    }

    static boolean verify(String pw, String stored) {
        try {
            String[] p = stored.split("\\$");
            if (p.length != 4 || !p[0].equals("pbkdf2")) return false;
            byte[] want = Base64.getDecoder().decode(p[3]);
            byte[] got = pbkdf2(pw, Base64.getDecoder().decode(p[2]), Integer.parseInt(p[1]));
            return MessageDigest.isEqual(want, got);
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------ locking a player until login
    void lock(Player p) {
        if (!enabled()) return;
        pending.add(p.getUniqueId());
        since.put(p.getUniqueId(), System.currentTimeMillis());
        if (cfg.getBoolean("settings.darkness", true))
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        if (cfg.getBoolean("settings.blindness", false))
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        remind(p);
    }

    void unlock(Player p) {
        pending.remove(p.getUniqueId());
        since.remove(p.getUniqueId());
        fails.remove(p.getUniqueId());
        p.removePotionEffect(PotionEffectType.DARKNESS);
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        p.clearTitle();
    }

    void remind(Player p) {
        boolean reg = registered(p.getUniqueId());
        Component t = Component.text(reg ? "Login required" : "Register to play", NamedTextColor.RED);
        Component sub = Component.text(reg ? "/login <password>" : "/register <password> <password>", NamedTextColor.GRAY);
        p.showTitle(Title.title(t, sub, Title.Times.times(Duration.ZERO, Duration.ofSeconds(6), Duration.ZERO)));
        say(p, reg ? "Welcome back! Log in with /login <password>." : "Welcome! Create your account with /register <password> <password again>.");
    }

    void loginOk(Player p, String why) {
        unlock(p);
        String u = p.getUniqueId().toString();
        cfg.set("users." + u + ".name", p.getName());
        cfg.set("users." + u + ".ip", ip(p));
        cfg.set("users." + u + ".last", System.currentTimeMillis());
        save();
        say(p, why);
    }

    void tick() {
        long now = System.currentTimeMillis();
        int timeout = num("timeout-seconds");
        for (UUID u : pending) {
            Player p = Bukkit.getPlayer(u);
            if (p == null) {
                pending.remove(u);
                continue;
            }
            long start = since.getOrDefault(u, now);
            if (timeout > 0 && now - start > timeout * 1000L) {
                p.kick(Component.text("You did not log in in time."));
                continue;
            }
            remind(p);
        }
        locks.values().removeIf(t -> t < now);
    }

    // ------------------------------------------------------------ join / quit
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!enabled()) return;
        String u = p.getUniqueId().toString();
        int session = num("session-minutes");
        if (session > 0 && registered(p.getUniqueId()) && ip(p).equals(cfg.getString("users." + u + ".ip"))
                && System.currentTimeMillis() - cfg.getLong("users." + u + ".last") < session * 60_000L) {
            cfg.set("users." + u + ".last", System.currentTimeMillis());
            say(p, "Logged in automatically (same connection as last time).");
            return;
        }
        lock(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        if (!pending.contains(u)) { // remember the time so a quick reconnect can use the session
            cfg.set("users." + u + ".ip", ip(e.getPlayer()));
            cfg.set("users." + u + ".last", System.currentTimeMillis());
            if (registered(u)) save();
        }
        pending.remove(u);
        since.remove(u);
        fails.remove(u);
        busy.remove(u);
    }

    // ------------------------------------------------------------ everything is blocked until login
    boolean blocked(Player p) {
        return enabled() && pending.contains(p.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMove(PlayerMoveEvent e) {
        if (!blocked(e.getPlayer()) || e.getTo() == null) return;
        if (e.getFrom().getX() != e.getTo().getX() || e.getFrom().getY() != e.getTo().getY()
                || e.getFrom().getZ() != e.getTo().getZ()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        if (!blocked(e.getPlayer())) return;
        e.setCancelled(true);
        say(e.getPlayer(), "Log in first.");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!blocked(e.getPlayer())) return;
        String m = e.getMessage().toLowerCase();
        if (m.startsWith("/")) m = m.substring(1);
        String cmd = m.split(" ")[0];
        if (cmd.startsWith("brineland:")) cmd = cmd.substring(10);
        if (ALLOWED_CMDS.contains(cmd)) return;
        e.setCancelled(true);
        say(e.getPlayer(), "Log in first.");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && blocked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onConsume(PlayerItemConsumeEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (blocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvOpen(InventoryOpenEvent e) {
        if (e.getPlayer() instanceof Player p && blocked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && blocked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && blocked(p)) e.setCancelled(true); // nobody can hurt a player who is logging in
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHit(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p && blocked(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTarget(EntityTargetLivingEntityEvent e) {
        if (e.getTarget() instanceof Player p && blocked(p)) e.setCancelled(true);
    }

    // ------------------------------------------------------------ commands
    String checkPassword(Player p, String pw) {
        if (pw.length() < num("min-length")) return "Password too short (minimum " + num("min-length") + " characters).";
        if (pw.length() > num("max-length")) return "Password too long (maximum " + num("max-length") + " characters).";
        if (pw.equalsIgnoreCase(p.getName())) return "Your password can't be your name.";
        return null;
    }

    boolean locked(Player p) {
        long now = System.currentTimeMillis();
        Long a = locks.get("ip:" + ip(p)), b = locks.get("u:" + p.getUniqueId());
        if ((a != null && a > now) || (b != null && b > now)) {
            say(p, "Too many wrong passwords. Try again in a few minutes.");
            return true;
        }
        return false;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String name = c.getName().toLowerCase();
        if (name.equals("auth")) return admin(s, a);
        if (!(s instanceof Player p)) {
            say(s, "Players only.");
            return true;
        }
        if (!enabled()) {
            say(p, "The login system is switched off.");
            return true;
        }
        UUID u = p.getUniqueId();
        switch (name) {
            case "register": {
                if (registered(u)) {
                    say(p, "You already have an account. Use /login <password>.");
                    return true;
                }
                if (a.length != 2) {
                    say(p, "Use /register <password> <password again>");
                    return true;
                }
                if (!a[0].equals(a[1])) {
                    say(p, "The two passwords are not the same.");
                    return true;
                }
                String bad = checkPassword(p, a[0]);
                if (bad != null) {
                    say(p, bad);
                    return true;
                }
                if (!busy.add(u)) return true;
                final String pw = a[0];
                Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
                    final String h = hash(pw);
                    Bukkit.getScheduler().runTask(pl, () -> {
                        busy.remove(u);
                        if (!p.isOnline()) return;
                        cfg.set("users." + u + ".hash", h);
                        loginOk(p, "Account created. Remember your password! Change it any time with /changepassword.");
                    });
                });
                return true;
            }
            case "login": {
                if (!registered(u)) {
                    say(p, "You have no account yet. Use /register <password> <password again>.");
                    return true;
                }
                if (loggedIn(p)) {
                    say(p, "You are already logged in.");
                    return true;
                }
                if (a.length != 1) {
                    say(p, "Use /login <password>");
                    return true;
                }
                if (locked(p) || !busy.add(u)) return true;
                final String pw = a[0], stored = cfg.getString("users." + u + ".hash");
                Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
                    final boolean ok = verify(pw, stored);
                    Bukkit.getScheduler().runTask(pl, () -> {
                        busy.remove(u);
                        if (!p.isOnline()) return;
                        if (ok) {
                            loginOk(p, "Logged in. Welcome back, partner!");
                            return;
                        }
                        int f = fails.merge(u, 1, Integer::sum);
                        if (f >= num("max-attempts")) {
                            long until = System.currentTimeMillis() + num("lockout-minutes") * 60_000L;
                            locks.put("ip:" + ip(p), until);
                            locks.put("u:" + u, until);
                            fails.remove(u);
                            pl.getLogger().warning(p.getName() + " (" + ip(p) + ") failed to log in " + f + " times, locked out.");
                            p.kick(Component.text("Too many wrong passwords. Try again later."));
                        } else say(p, "Wrong password (" + f + "/" + num("max-attempts") + ").");
                    });
                });
                return true;
            }
            case "changepassword": {
                if (!loggedIn(p) || !registered(u)) {
                    say(p, "Log in first.");
                    return true;
                }
                if (a.length != 2) {
                    say(p, "Use /changepassword <old password> <new password>");
                    return true;
                }
                String bad = checkPassword(p, a[1]);
                if (bad != null) {
                    say(p, bad);
                    return true;
                }
                if (locked(p) || !busy.add(u)) return true;
                final String oldPw = a[0], newPw = a[1], stored = cfg.getString("users." + u + ".hash");
                Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
                    final boolean ok = verify(oldPw, stored);
                    final String h = ok ? hash(newPw) : null;
                    Bukkit.getScheduler().runTask(pl, () -> {
                        busy.remove(u);
                        if (!p.isOnline()) return;
                        if (!ok) {
                            int f = fails.merge(u, 1, Integer::sum);
                            if (f >= num("max-attempts")) {
                                locks.put("u:" + u, System.currentTimeMillis() + num("lockout-minutes") * 60_000L);
                                fails.remove(u);
                            }
                            say(p, "Your old password is wrong.");
                            return;
                        }
                        cfg.set("users." + u + ".hash", h);
                        save();
                        say(p, "Password changed.");
                    });
                });
                return true;
            }
            default: { // logout
                if (!loggedIn(p)) {
                    say(p, "You are not logged in.");
                    return true;
                }
                cfg.set("users." + u + ".last", 0L); // no automatic login after an explicit logout
                save();
                lock(p);
                return true;
            }
        }
    }

    boolean admin(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        String sub = a[0].toLowerCase();
        if (sub.equals("reload")) {
            load();
            say(s, "auth.yml reloaded.");
            return true;
        }
        if (a.length < 2) return false;
        OfflinePlayer o = Bukkit.getPlayerExact(a[1]);
        if (o == null) o = Bukkit.getOfflinePlayerIfCached(a[1]);
        if (o == null) {
            say(s, "Unknown player (they must have joined before).");
            return true;
        }
        UUID u = o.getUniqueId();
        switch (sub) {
            case "unregister":
                cfg.set("users." + u, null);
                save();
                if (o.getPlayer() != null) lock(o.getPlayer());
                say(s, a[1] + " has no account any more and must /register again.");
                return true;
            case "setpass": {
                if (a.length < 3) return false;
                final String pw = a[2];
                if (pw.length() < num("min-length")) {
                    say(s, "Password too short.");
                    return true;
                }
                Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
                    final String h = hash(pw);
                    Bukkit.getScheduler().runTask(pl, () -> {
                        cfg.set("users." + u + ".hash", h);
                        save();
                        say(s, "New password set for " + a[1] + ".");
                    });
                });
                return true;
            }
            case "forcelogin":
                if (o.getPlayer() == null) {
                    say(s, "They are not online.");
                    return true;
                }
                loginOk(o.getPlayer(), "An admin logged you in.");
                say(s, a[1] + " is logged in.");
                return true;
            case "info":
                say(s, a[1] + ": " + (registered(u) ? "registered" : "no account") + ", "
                        + (o.getPlayer() == null ? "offline" : (loggedIn(o.getPlayer()) ? "logged in" : "waiting for login")));
                return true;
            default:
                return false;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> o = new ArrayList<>();
        if (c.getName().equalsIgnoreCase("auth")) {
            if (a.length == 1) o.addAll(Tab.of("unregister", "setpass", "forcelogin", "info", "reload"));
            else if (a.length == 2) o.addAll(Tab.players());
        }
        return Tab.filter(o, a);
    }
}
