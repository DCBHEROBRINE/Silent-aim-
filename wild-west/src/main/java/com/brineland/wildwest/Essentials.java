package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import java.io.*;
import java.util.*;
import java.util.logging.Level;

/** Small, persistent home/spawn/warp system and expiring teleport requests. */
final class Essentials implements TabExecutor, Listener {
    private final WildWestPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID,Request> requests=new HashMap<>();
    private record Request(UUID sender,long expires) {}
    private static final class WarpMenu implements InventoryHolder {
        Inventory inv; final Map<Integer,String> names=new HashMap<>();
        @Override public Inventory getInventory(){return inv;}
    }
    private void openWarps(Player p) {
        WarpMenu holder=new WarpMenu(); holder.inv=Bukkit.createInventory(holder,54,"Server Warps"); int i=0;
        for(String name:keys("warps").stream().sorted().toList()) {
            if(i>=54) break;
            ItemStack item=new ItemStack(Material.COMPASS); ItemMeta meta=item.getItemMeta();
            meta.setDisplayName("§e"+name); meta.setLore(List.of("§7Click to teleport")); item.setItemMeta(meta);
            holder.names.put(i,name); holder.inv.setItem(i++,item);
        }
        if(keys("warps").size()>54) p.sendMessage("§eShowing 54 warps; use /warps for the full list.");
        p.openInventory(holder.inv);
    }
    @EventHandler public void onWarpClick(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof WarpMenu menu)) return;
        e.setCancelled(true);
        if(e.getClickedInventory()!=e.getView().getTopInventory() || !(e.getWhoClicked() instanceof Player p)) return;
        if(!p.hasPermission("brineland.essentials.warp")) {p.closeInventory();return;}
        String name=menu.names.get(e.getRawSlot());
        if(name!=null) {p.closeInventory();tp(p,data.getLocation("warps."+name));}
    }
    @EventHandler public void onWarpDrag(InventoryDragEvent e) {if(e.getView().getTopInventory().getHolder() instanceof WarpMenu) e.setCancelled(true);}
    Essentials(WildWestPlugin plugin) {
        this.plugin=plugin; file=new File(plugin.getDataFolder(),"essentials-data.yml");
        data=YamlConfiguration.loadConfiguration(file);
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }
    private void save() {
        try {data.save(file);} catch(IOException e) {plugin.getLogger().log(Level.SEVERE,"Could not save essentials data",e);}
    }
    private String playerKey(Player p) {return "players."+p.getUniqueId();}
    private static String name(String value) {return value.toLowerCase(Locale.ROOT);}
    private static boolean validName(String value) {return value.matches("[a-zA-Z0-9_-]{1,24}");}
    private boolean tp(Player p, Location dest) {
        if(dest==null || dest.getWorld()==null) {p.sendMessage("§cLocation not found or its world is not loaded."); return false;}
        if(!p.teleport(dest)) {p.sendMessage("§cTeleport was cancelled."); return false;} return true;
    }
    private Set<String> keys(String path) {var section=data.getConfigurationSection(path); return section==null?Set.of():section.getKeys(false);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void onTeleport(PlayerTeleportEvent e) {
        if(e.getTo()!=null && !e.getFrom().equals(e.getTo())) data.set(playerKey(e.getPlayer())+".back",e.getFrom());
    }
    @EventHandler(priority=EventPriority.MONITOR) public void onDeath(PlayerDeathEvent e) {data.set(playerKey(e.getEntity())+".back",e.getEntity().getLocation());}
    @EventHandler public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) {
        UUID id=e.getPlayer().getUniqueId(); requests.remove(id); requests.values().removeIf(r->r.sender.equals(id)); save();
    }
    void shutdown() {requests.clear(); save();}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        String c=command.getName().toLowerCase(Locale.ROOT);
        if(!(sender instanceof Player p)) {sender.sendMessage("This command is for players."); return true;}
        if(!p.hasPermission("brineland.essentials."+c)) {p.sendMessage("§cNo permission."); return true;}
        String base=playerKey(p); String key;
        switch(c) {
            case "setspawn" -> {data.set("spawn",p.getLocation()); save(); p.sendMessage("§aSpawn saved.");}
            case "spawn" -> {if(tp(p,data.getLocation("spawn"))) p.sendMessage("§aTeleported to spawn.");}
            case "sethome" -> {
                key=args.length==0?"home":name(args[0]); if(args.length>1 || !validName(key)) {p.sendMessage("§cUsage: /sethome [name] (letters, numbers, - or _)"); break;}
                String prefix=base+".homes"; int limit=Math.max(1,plugin.getConfig().getInt("essentials.max-homes",3));
                if(!data.contains(prefix+"."+key) && keys(prefix).size()>=limit) {p.sendMessage("§cHome limit reached ("+limit+")."); break;}
                data.set(prefix+"."+key,p.getLocation()); save(); p.sendMessage("§aHome '"+key+"' saved.");
            }
            case "home" -> {key=args.length==0?"home":name(args[0]); if(args.length>1 || !validName(key)) {p.sendMessage("§cUsage: /home [name]"); break;} tp(p,data.getLocation(base+".homes."+key));}
            case "delhome" -> {key=args.length==0?"home":name(args[0]); String path=base+".homes."+key; if(args.length>1 || !validName(key) || !data.contains(path)) {p.sendMessage("§cHome not found."); break;} data.set(path,null); save(); p.sendMessage("§aHome deleted.");}
            case "homes" -> {var list=keys(base+".homes"); p.sendMessage(list.isEmpty()?"§eNo homes saved.":"§eHomes: "+String.join(", ",list));}
            case "setwarp" -> {if(args.length!=1 || !validName(args[0])) {p.sendMessage("§cUsage: /setwarp <name>"); break;} key=name(args[0]); data.set("warps."+key,p.getLocation()); save(); p.sendMessage("§aWarp saved: "+key);}
            case "warp" -> {if(args.length==0) {openWarps(p);break;} if(args.length!=1 || !validName(args[0])) {p.sendMessage("§cUsage: /warp [name]"); break;} tp(p,data.getLocation("warps."+name(args[0])));}
            case "delwarp" -> {if(args.length!=1 || !validName(args[0]) || !data.contains("warps."+name(args[0]))) {p.sendMessage("§cWarp not found."); break;} data.set("warps."+name(args[0]),null); save(); p.sendMessage("§aWarp deleted.");}
            case "warps" -> {var list=keys("warps"); p.sendMessage(list.isEmpty()?"§eNo warps saved.":"§eWarps: "+String.join(", ",list));}
            case "back" -> tp(p,data.getLocation(base+".back"));
            case "tpa" -> {
                if(args.length!=1) {p.sendMessage("§cUsage: /tpa <player>"); break;}
                Player target=Bukkit.getPlayerExact(args[0]); if(target==null || target.equals(p)) {p.sendMessage("§cChoose another online player."); break;}
                Request existing=requests.get(target.getUniqueId()); long now=System.currentTimeMillis();
                if(existing!=null && existing.expires>now) {p.sendMessage("§cThat player already has a pending request."); break;}
                int seconds=Math.max(10,Math.min(300,plugin.getConfig().getInt("essentials.tpa-expiry-seconds",60)));
                requests.put(target.getUniqueId(),new Request(p.getUniqueId(),now+seconds*1000L));
                p.sendMessage("§aRequest sent to "+target.getName()+"."); target.sendMessage("§e"+p.getName()+" requests to teleport to you. /tpaccept or /tpdeny ("+seconds+"s)");
            }
            case "tpaccept", "tpdeny" -> {
                Request req=requests.remove(p.getUniqueId()); if(req==null || req.expires<System.currentTimeMillis()) {p.sendMessage("§cNo active request."); break;}
                Player requester=Bukkit.getPlayer(req.sender); if(requester==null) {p.sendMessage("§cRequester is offline."); break;}
                if(c.equals("tpdeny")) {p.sendMessage("§eRequest denied."); requester.sendMessage("§c"+p.getName()+" denied your request.");}
                else if(tp(requester,p.getLocation())) {p.sendMessage("§aRequest accepted."); requester.sendMessage("§aTeleported to "+p.getName()+".");}
            }
            default -> {return false;}
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
        if(!(sender instanceof Player p) || args.length!=1) return List.of();
        String c=command.getName().toLowerCase(Locale.ROOT); Collection<String> choices=switch(c) {
            case "home","delhome" -> keys(playerKey(p)+".homes");
            case "warp","delwarp" -> keys("warps");
            case "tpa" -> Bukkit.getOnlinePlayers().stream().filter(x->!x.equals(p)).map(Player::getName).toList();
            default -> List.of();
        };
        String prefix=args[0].toLowerCase(Locale.ROOT); return choices.stream().filter(s->s.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted().toList();
    }
}
