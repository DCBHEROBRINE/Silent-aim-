package com.brineland.wildwest;

import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

/** Small, permission-checked chest menus; no pretend controls. */
final class ServerMenus implements Listener, TabExecutor {
    private final WildWestPlugin plugin;
    private final Map<UUID,UUID> replies=new HashMap<>();
    private static final class Menu implements InventoryHolder {
        private Inventory inv; final boolean admin;
        Menu(boolean admin) {this.admin=admin;}
        @Override public Inventory getInventory(){return inv;}
    }
    ServerMenus(WildWestPlugin plugin) {this.plugin=plugin;Bukkit.getPluginManager().registerEvents(this,plugin);}
    private ItemStack item(Material material,String title,List<String> lore) {
        ItemStack item=new ItemStack(material); ItemMeta meta=item.getItemMeta();
        meta.setDisplayName(title); meta.setLore(lore); item.setItemMeta(meta); return item;
    }
    private void open(Player p,boolean admin) {
        Menu holder=new Menu(admin); Inventory inv=Bukkit.createInventory(holder,27,admin?"Brineland Admin":"Server Rules"); holder.inv=inv;
        if(admin) {
            inv.setItem(10,item(Material.SUNFLOWER,"§eSet day",List.of("§7Change your world's time")));
            inv.setItem(11,item(Material.WATER_BUCKET,"§bClear weather",List.of("§7Change your world's weather")));
            inv.setItem(13,item(Material.ZOMBIE_HEAD,"§6Toggle outlaws",List.of("§7Enabled: "+plugin.getConfig().getBoolean("bandits.enabled",true))));
            inv.setItem(15,item(Material.OAK_PLANKS,"§6Toggle automatic structures",List.of("§7Enabled: "+plugin.getConfig().getBoolean("structures.auto-scatter",true),"§cBackup first; claims are not checked")));
        } else {
            List<String> rules=plugin.getConfig().getStringList("rules");
            if(rules.isEmpty()) rules=List.of("Be respectful.","Do not cheat or grief.","Follow staff instructions.");
            for(int i=0;i<Math.min(26,rules.size());i++) inv.setItem(i,item(Material.PAPER,"§eRule "+(i+1),List.of("§f"+rules.get(i))));
            inv.setItem(26,item(Material.BARRIER,"§cClose",List.of()));
        }
        p.openInventory(inv);
    }
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args) {
        if(!(sender instanceof Player p)) {sender.sendMessage("Players only.");return true;}
        switch(cmd.getName().toLowerCase(Locale.ROOT)) {
            case "admin" -> {if(!p.hasPermission("brineland.admin")) {p.sendMessage("§cNo permission.");return true;} open(p,true);}
            case "rules" -> open(p,false);
            case "craft" -> p.openWorkbench(null,true);
            case "enderchest" -> p.openInventory(p.getEnderChest());
            case "msg", "reply" -> {
                boolean isReply=cmd.getName().equalsIgnoreCase("reply");
                int start=isReply?0:1;
                if(args.length<=start) {p.sendMessage(isReply?"§e/reply <message>":"§e/msg <player> <message>");return true;}
                UUID id=replies.get(p.getUniqueId());
                Player target=isReply?(id==null?null:Bukkit.getPlayer(id)):Bukkit.getPlayerExact(args[0]);
                if(target==null || target.equals(p) || target.hasMetadata("NPC")) {p.sendMessage("§cPlayer unavailable.");return true;}
                String text=String.join(" ",Arrays.copyOfRange(args,start,args.length));
                p.sendMessage("§7[To "+target.getName()+"] §f"+text);target.sendMessage("§7[From "+p.getName()+"] §f"+text);
                replies.put(p.getUniqueId(),target.getUniqueId());replies.put(target.getUniqueId(),p.getUniqueId());
            }
            default -> {return false;}
        }
        return true;
    }
    @EventHandler public void click(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        if(e.getClickedInventory()!=e.getView().getTopInventory() || !(e.getWhoClicked() instanceof Player p)) return;
        if(!menu.admin) {if(e.getRawSlot()==26) p.closeInventory();return;}
        if(!p.hasPermission("brineland.admin")) {p.closeInventory();return;}
        switch(e.getRawSlot()) {
            case 10 -> {p.getWorld().setTime(1000);p.sendMessage("§aTime set to day.");}
            case 11 -> {p.getWorld().setStorm(false);p.getWorld().setThundering(false);p.sendMessage("§aWeather cleared.");}
            case 13 -> toggle("bandits.enabled");
            case 15 -> toggle("structures.auto-scatter");
            default -> {return;}
        }
        open(p,true);
    }
    private void toggle(String path) {plugin.getConfig().set(path,!plugin.getConfig().getBoolean(path,true));plugin.saveConfig();}
    @EventHandler public void quit(org.bukkit.event.player.PlayerQuitEvent e) {
        UUID id=e.getPlayer().getUniqueId(); replies.remove(id); replies.values().removeIf(id::equals);
    }
    @EventHandler public void drag(InventoryDragEvent e) {if(e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);}
    @Override public List<String> onTabComplete(CommandSender s,Command c,String a,String[] args){return List.of();}
}
