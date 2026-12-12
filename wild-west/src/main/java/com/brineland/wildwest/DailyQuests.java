package com.brineland.wildwest;

import java.io.File;
import java.sql.*;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Five daily kill objectives. UTC day and one persisted claim per player/quest. */
final class DailyQuests implements Listener,TabExecutor {
    enum Quest {
        ZOMBIES("Desert patrol", "Defeat zombies or husks",5,Material.ZOMBIE_HEAD,Material.BREAD,12),
        SKELETONS("Bone collector","Defeat skeletons",5,Material.SKELETON_SKULL,Material.IRON_INGOT,5),
        OUTLAWS("Wanted dead","Defeat armed bandits or outlaws",8,Material.CROSSBOW,Material.GOLD_INGOT,6),
        HOSTILES("Town defender","Defeat hostile monsters",15,Material.IRON_SWORD,Material.EMERALD,4),
        PIGLINS("Golden desperados","Defeat piglins or zombified piglins",4,Material.GOLD_INGOT,Material.DIAMOND,2);
        final String title,description; final int goal; final Material icon,reward; final int count;
        Quest(String title,String description,int goal,Material icon,Material reward,int count) {
            this.title=title;this.description=description;this.goal=goal;this.icon=icon;this.reward=reward;this.count=count;
        }
        boolean matches(LivingEntity entity,NamespacedKey bandit) {
            return switch(this) {
                case ZOMBIES -> entity.getType()==EntityType.ZOMBIE || entity.getType()==EntityType.HUSK;
                case SKELETONS -> entity.getType()==EntityType.SKELETON;
                case OUTLAWS -> entity.getPersistentDataContainer().has(bandit,PersistentDataType.BYTE);
                case HOSTILES -> entity instanceof Monster;
                case PIGLINS -> entity.getType()==EntityType.PIGLIN || entity.getType()==EntityType.ZOMBIFIED_PIGLIN;
            };
        }
    }
    private static final class Menu implements InventoryHolder {
        Inventory inventory; @Override public Inventory getInventory(){return inventory;}
    }
    private final WildWestPlugin plugin; private final NamespacedKey bandit; private final Connection db;
    DailyQuests(WildWestPlugin plugin) throws SQLException {
        this.plugin=plugin; this.bandit=new NamespacedKey(plugin,"bandit");
        this.db=DriverManager.getConnection("jdbc:sqlite:"+new File(plugin.getDataFolder(),"daily-quests.db").getAbsolutePath());
        try(Statement stmt=db.createStatement()) {
            stmt.execute("PRAGMA busy_timeout=1000");
            stmt.execute("CREATE TABLE IF NOT EXISTS daily_quests (player TEXT NOT NULL, day TEXT NOT NULL, quest TEXT NOT NULL, progress INTEGER NOT NULL DEFAULT 0, claimed INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(player,day,quest))");
        }
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }
    private String day(){return LocalDate.now(ZoneOffset.UTC).toString();}
    int progress(UUID player,Quest q) throws SQLException {
        try(PreparedStatement s=db.prepareStatement("SELECT progress FROM daily_quests WHERE player=? AND day=? AND quest=?")) {
            s.setString(1,player.toString());s.setString(2,day());s.setString(3,q.name());
            try(ResultSet r=s.executeQuery()){return r.next()?r.getInt(1):0;}
        }
    }
    boolean claimed(UUID player,Quest q) throws SQLException {
        try(PreparedStatement s=db.prepareStatement("SELECT claimed FROM daily_quests WHERE player=? AND day=? AND quest=?")) {
            s.setString(1,player.toString());s.setString(2,day());s.setString(3,q.name());
            try(ResultSet r=s.executeQuery()){return r.next() && r.getInt(1)==1;}
        }
    }
    void advance(UUID player,Quest q) throws SQLException {
        try(PreparedStatement s=db.prepareStatement("INSERT INTO daily_quests(player,day,quest,progress,claimed) VALUES(?,?,?,1,0) ON CONFLICT(player,day,quest) DO UPDATE SET progress=MIN(progress+1,?) WHERE claimed=0")) {
            s.setString(1,player.toString());s.setString(2,day());s.setString(3,q.name());s.setInt(4,q.goal);s.executeUpdate();
        }
    }
    boolean claim(Player p,Quest q) throws SQLException {
        try(PreparedStatement s=db.prepareStatement("UPDATE daily_quests SET claimed=1 WHERE player=? AND day=? AND quest=? AND progress>=? AND claimed=0")) {
            s.setString(1,p.getUniqueId().toString());s.setString(2,day());s.setString(3,q.name());s.setInt(4,q.goal);
            if(s.executeUpdate()!=1) return false;
        }
        // Claim saved before grant: prevents duplication, but a crash here may lose the reward.
        ItemStack reward=new ItemStack(q.reward,q.count);
        p.getInventory().addItem(reward).values().forEach(item->p.getWorld().dropItemNaturally(p.getLocation(),item));
        p.sendMessage("§aQuest reward: "+q.count+" "+q.reward.name()+"."); return true;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void onDeath(EntityDeathEvent event) {
        LivingEntity victim=event.getEntity();Player killer=victim.getKiller();
        if(killer==null || victim.hasMetadata("NPC") || victim instanceof Player) return;
        for(Quest q:Quest.values()) if(q.matches(victim,bandit)) try {advance(killer.getUniqueId(),q);}
        catch(SQLException ex){plugin.getLogger().log(Level.SEVERE,"Could not save daily quest progress",ex);break;}
    }
    private void open(Player p) {
        Menu holder=new Menu();holder.inventory=Bukkit.createInventory(holder,9,"Daily quests (UTC)");int slot=0;
        try {
            for(Quest q:Quest.values()) {
                ItemStack icon=new ItemStack(q.icon); ItemMeta meta=icon.getItemMeta();meta.setDisplayName("§6"+q.title);
                int n=progress(p.getUniqueId(),q); boolean done=claimed(p.getUniqueId(),q);
                meta.setLore(List.of("§7"+q.description,"§eProgress: "+n+"/"+q.goal,"§aReward: "+q.count+" "+q.reward.name(),done?"§8Already claimed":n>=q.goal?"§aClick to claim":"§7Keep going!"));
                icon.setItemMeta(meta);holder.inventory.setItem(slot++,icon);
            }
            p.openInventory(holder.inventory);
        } catch(SQLException ex){plugin.getLogger().log(Level.SEVERE,"Could not load daily quests",ex);p.sendMessage("§cQuest storage is unavailable.");}
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(!(sender instanceof Player p)){sender.sendMessage("Players only.");return true;}
        open(p);return true;
    }
    @EventHandler public void click(InventoryClickEvent event) {
        if(!(event.getView().getTopInventory().getHolder() instanceof Menu)) return;
        event.setCancelled(true);
        if(event.getClickedInventory()!=event.getView().getTopInventory() || !(event.getWhoClicked() instanceof Player p) || !p.hasPermission("brineland.quests")) return;
        int slot=event.getRawSlot();if(slot<0 || slot>=Quest.values().length)return;
        try {if(!claim(p,Quest.values()[slot])) p.sendMessage("§eNot complete or already claimed.");open(p);}
        catch(SQLException ex){plugin.getLogger().log(Level.SEVERE,"Could not claim daily quest",ex);p.sendMessage("§cQuest storage is unavailable.");}
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    @Override public List<String> onTabComplete(CommandSender s,Command c,String l,String[] a){return List.of();}
    void shutdown(){try{db.close();}catch(SQLException e){plugin.getLogger().log(Level.WARNING,"Could not close quest database",e);}}
}
