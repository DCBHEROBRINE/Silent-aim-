package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import java.util.*;

/** Small optional structures. Strict checks avoid replacing existing blocks above ground. */
final class WestStructures implements Listener, TabExecutor {
    private final WildWestPlugin plugin;
    private final WestWorlds worlds;
    private static final List<String> TYPES=List.of("camp", "shack", "ranch");
    WestStructures(WildWestPlugin plugin, WestWorlds worlds) {
        this.plugin=plugin; this.worlds=worlds;
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }
    private static boolean natural(Material material) {
        return switch(material) {
            case SAND, RED_SAND, GRASS_BLOCK, DIRT, COARSE_DIRT, PODZOL, ROOTED_DIRT,
                 GRAVEL, STONE, SANDSTONE, RED_SANDSTONE, TERRACOTTA,
                 WHITE_TERRACOTTA, ORANGE_TERRACOTTA, YELLOW_TERRACOTTA,
                 BROWN_TERRACOTTA, RED_TERRACOTTA, LIGHT_GRAY_TERRACOTTA -> true;
            default -> false;
        };
    }
    @EventHandler(ignoreCancelled=true) public void onChunk(ChunkLoadEvent event) {
        if(!event.isNewChunk() || !plugin.getConfig().getBoolean("structures.auto-scatter",false) || !worlds.isWestWorld(event.getWorld())) return;
        World w=event.getWorld(); int cx=event.getChunk().getX(), cz=event.getChunk().getZ();
        int chance=Math.max(20,plugin.getConfig().getInt("structures.one-in-chunks",150));
        Random random=new Random(w.getSeed() ^ (cx*341873128712L) ^ (cz*132897987541L) ^ 0x57e57L);
        if(random.nextInt(chance)!=0) return;
        String type=TYPES.get(random.nextInt(TYPES.size()));
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(!w.isChunkLoaded(cx,cz)) return;
            int x=(cx<<4)+8,z=(cz<<4)+8,y=w.getHighestBlockYAt(x,z);
            place(w,x,y,z,type);
        },20);
    }
    // Ground must be level, natural and dry; all blocks above it must be empty.
    // Never generate/load neighbouring chunks in order to place a structure.
    private boolean clear(World w,int x,int y,int z) {
        if(y< w.getMinHeight() || y+7>=w.getMaxHeight()) return false;
        for(int dx=-5;dx<=5;dx++) for(int dz=-5;dz<=5;dz++) {
            int bx=x+dx,bz=z+dz;
            if(!w.isChunkLoaded(bx>>4,bz>>4) || !natural(w.getBlockAt(bx,y,bz).getType())) return false;
            for(int dy=1;dy<=6;dy++) if(!w.getBlockAt(bx,y+dy,bz).getType().isAir()) return false;
        }
        return true;
    }
    private void block(World w,int x,int y,int z,Material type) { w.getBlockAt(x,y,z).setType(type,false); }
    boolean place(World w,int x,int y,int z,String type) {
        if(!TYPES.contains(type) || !worlds.isWestWorld(w) || !clear(w,x,y,z)) return false;
        if(type.equals("camp")) {
            block(w,x,y+1,z,Material.CAMPFIRE);
            // Two simple open-sided tents and a hidden supply chest.
            for(int side:new int[]{-1,1}) for(int dx=1;dx<=3;dx++) for(int dz=-2;dz<=1;dz++) {
                int px=x+side*dx;
                if(dx==1 || dx==3) block(w,px,y+1,z+dz,Material.ORANGE_TERRACOTTA);
                block(w,px,y+2,z+dz,Material.BROWN_TERRACOTTA);
            }
            block(w,x+1,y+1,z+3,Material.CHEST);
            if(w.getBlockAt(x+1,y+1,z+3).getState() instanceof Chest chest) {
                chest.getBlockInventory().addItem(new ItemStack(Material.BREAD,3),new ItemStack(Material.IRON_NUGGET,8),new ItemStack(Material.GUNPOWDER,3));
                chest.update();
            }
        } else if(type.equals("shack")) {
            hut(w,x,y,z,true);
        } else {
            // Pasture with an open entrance and a compact, open-front stable.
            for(int dx=-5;dx<=5;dx++) for(int dz=-5;dz<=5;dz++)
                if((Math.abs(dx)==5 || Math.abs(dz)==5) && !(dz==5 && Math.abs(dx)<=1)) block(w,x+dx,y+1,z+dz,Material.OAK_FENCE);
            for(int dx=-3;dx<=3;dx++) for(int dz=-4;dz<=-1;dz++) {
                if(dz==-4 || Math.abs(dx)==3) for(int h=1;h<=3;h++) block(w,x+dx,y+h,z+dz,Material.OAK_PLANKS);
                block(w,x+dx,y+4,z+dz,Material.SPRUCE_PLANKS);
            }
        }
        return true;
    }
    private void hut(World w,int x,int y,int z,boolean ruined) {
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            block(w,x+dx,y+1,z+dz,Material.SPRUCE_PLANKS);
            if(Math.abs(dx)==3 || Math.abs(dz)==3) for(int h=2;h<=4;h++) {
                if(dz==3 && dx==0 && h<=3) continue;
                if(ruined && dx==3 && dz==0 && h>=3) continue;
                block(w,x+dx,y+h,z+dz,Material.OAK_PLANKS);
            }
            if(!(ruined && dx>=1 && dz<=0)) block(w,x+dx,y+5,z+dz,Material.SPRUCE_PLANKS);
        }
        block(w,x+1,y+2,z-1,Material.CHEST);
        if(w.getBlockAt(x+1,y+2,z-1).getState() instanceof Chest c) {
            c.getBlockInventory().addItem(new ItemStack(Material.BREAD,2),new ItemStack(Material.IRON_INGOT,2)); c.update();
        }
    }
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args) {
        if(!sender.hasPermission("brineland.structures.admin")) {sender.sendMessage("§cNo permission."); return true;}
        if(!(sender instanceof Player p)) {sender.sendMessage("Only a player can choose a location.");return true;}
        if(args.length!=1 || !TYPES.contains(args[0].toLowerCase(Locale.ROOT))) {sender.sendMessage("§e/westbuild <camp|shack|ranch> — look at flat natural ground first.");return true;}
        Block target=p.getTargetBlockExact(16);
        if(target==null) {p.sendMessage("§cLook at a nearby natural ground block.");return true;}
        if(place(target.getWorld(),target.getX(),target.getY(),target.getZ(),args[0].toLowerCase(Locale.ROOT))) p.sendMessage("§aPlaced "+args[0]+".");
        else p.sendMessage("§cNo placement: requires a flat 11x11 natural, empty, loaded area in the main world.");
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args) {
        if(args.length!=1 || !sender.hasPermission("brineland.structures.admin")) return List.of();
        return TYPES.stream().filter(x->x.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
