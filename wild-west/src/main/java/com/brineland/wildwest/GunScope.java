package com.brineland.wildwest;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;

/** Optional no-mod FOV approximation. Actual FOV depends on client settings. */
final class GunScope implements Listener,TabExecutor {
    private record Speeds(float before,float applied) {}
    private final Map<UUID,Speeds> active=new HashMap<>(); private final WildWestPlugin plugin;
    GunScope(WildWestPlugin plugin){this.plugin=plugin;Bukkit.getPluginManager().registerEvents(this,plugin);}
    private void off(Player p) {
        Speeds s=active.remove(p.getUniqueId());
        if(s!=null && Math.abs(p.getWalkSpeed()-s.applied())<0.00001f) p.setWalkSpeed(s.before());
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(!(sender instanceof Player p)){sender.sendMessage("Players only.");return true;}
        if(active.containsKey(p.getUniqueId())) {off(p);p.sendMessage("§eScope off.");return true;}
        WildWestPlugin.Gun gun=plugin.gunInHand(p);
        if(gun!=WildWestPlugin.Gun.SNIPER && gun!=WildWestPlugin.Gun.ASSAULT_RIFLE && gun!=WildWestPlugin.Gun.AK47) {
            p.sendMessage("§eHold a sniper, assault rifle or AK-47 to use /scope.");return true;
        }
        float speed=(float)plugin.getConfig().getDouble("guns.scope-walk-speed",0.04);
        if(!Float.isFinite(speed)) speed=0.04f;
        speed=Math.max(0.01f,Math.min(0.2f,speed));
        active.put(p.getUniqueId(),new Speeds(p.getWalkSpeed(),speed));p.setWalkSpeed(speed);
        p.sendMessage("§aScope on: reduced movement and client FOV. Use /scope again to turn off.");return true;
    }
    @EventHandler public void held(PlayerItemHeldEvent e){off(e.getPlayer());}
    @EventHandler public void swap(PlayerSwapHandItemsEvent e){off(e.getPlayer());}
    @EventHandler public void quit(PlayerQuitEvent e){off(e.getPlayer());}
    @EventHandler public void death(PlayerDeathEvent e){off(e.getEntity());}
    void shutdown(){for(Player p:Bukkit.getOnlinePlayers()) off(p);active.clear();}
    @Override public List<String> onTabComplete(CommandSender s,Command c,String a,String[] args){return List.of();}
}
