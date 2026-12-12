package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;

/** Small optional structures. Strict checks avoid replacing existing blocks above ground. */
final class WestStructures implements Listener, TabExecutor {
    private final WildWestPlugin plugin;
    private final WestWorlds worlds;
    private final NamespacedKey checkedKey;
    private static final List<String> TYPES=List.of("camp", "shack", "ranch", "trading_post", "frontier_village");
    WestStructures(WildWestPlugin plugin, WestWorlds worlds) {
        this.plugin=plugin; this.worlds=worlds; this.checkedKey=new NamespacedKey(plugin,"structure_checked");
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
        if(!plugin.getConfig().getBoolean("structures.auto-scatter",true) || !worlds.isWestWorld(event.getWorld())) return;
        if(!event.isNewChunk() && !plugin.getConfig().getBoolean("structures.existing-chunks",true)) return;
        World w=event.getWorld(); int cx=event.getChunk().getX(), cz=event.getChunk().getZ();
        int chance=Math.max(20,plugin.getConfig().getInt("structures.one-in-chunks",40));
        int x=(cx<<4)+8,z=(cz<<4)+8;
        int minDist=Math.max(0,Math.min(100000,plugin.getConfig().getInt("structures.minimum-spawn-distance",256)));
        Location spawn=w.getSpawnLocation(); double dx=(double)x-spawn.getBlockX(), dz=(double)z-spawn.getBlockZ();
        if(dx*dx+dz*dz<(double)minDist*minDist) return;
        Random random=new Random(w.getSeed() ^ (cx*341873128712L) ^ (cz*132897987541L) ^ 0x57e57L);
        if(random.nextInt(chance)!=0) return;
        String type=TYPES.get(random.nextInt(TYPES.size()));
        // Run later, not inside the chunk load event. Never load/generate chunks here.
        Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(!plugin.getConfig().getBoolean("structures.auto-scatter",true) || !w.isChunkLoaded(cx,cz)) return;
            Chunk chunk=w.getChunkAt(cx,cz);
            var data=chunk.getPersistentDataContainer();
            if(data.has(checkedKey,PersistentDataType.BYTE)) return;
            data.set(checkedKey,PersistentDataType.BYTE,(byte)1);
            int y=w.getHighestBlockYAt(x,z);
            if(!place(w,x,y,z,type)) place(w,x,y+1,z,type);
        },20);
    }
    // Ground must be natural and nearly level; all blocks above it must be empty.
    // Never generate/load neighbouring chunks in order to place a structure.
    private boolean clear(World w,int x,int y,int z) {return clear(w,x,y,z,5);}
    private boolean clear(World w,int x,int y,int z,int radius) {
        if(y< w.getMinHeight() || y+7>=w.getMaxHeight()) return false;
        for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
            int bx=x+dx,bz=z+dz;
            if(!w.isChunkLoaded(bx>>4,bz>>4)) return false;
            Material surface=w.getBlockAt(bx,y,bz).getType();
            if(!natural(surface) && !(surface.isAir() && y>w.getMinHeight() && natural(w.getBlockAt(bx,y-1,bz).getType()))) return false;
            for(int dy=1;dy<=6;dy++) if(!w.getBlockAt(bx,y+dy,bz).getType().isAir()) return false;
        }
        return true;
    }
    private void block(World w,int x,int y,int z,Material type) { w.getBlockAt(x,y,z).setType(type,false); }
    boolean place(World w,int x,int y,int z,String type) {
        if(!TYPES.contains(type) || !worlds.isWestWorld(w)) return false;
        if(type.equals("frontier_village")) return village(w,x,y,z);
        if(!clear(w,x,y,z)) return false;
        // Fill only one-block air depressions, using their existing natural material.
        for(int dx=-5;dx<=5;dx++) for(int dz=-5;dz<=5;dz++) {
            Block floor=w.getBlockAt(x+dx,y,z+dz);
            if(floor.getType().isAir()) floor.setType(w.getBlockAt(x+dx,y-1,z+dz).getType(),false);
        }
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
        } else if(type.equals("trading_post")) {
            // Covered counter, open front and simple chai-stall seating.
            for(int dx=-3;dx<=3;dx++) for(int dz=-2;dz<=2;dz++) {
                if(dz==-2 || Math.abs(dx)==3) for(int h=1;h<=3;h++) block(w,x+dx,y+h,z+dz,Material.OAK_PLANKS);
                block(w,x+dx,y+4,z+dz,Material.SPRUCE_PLANKS);
            }
            for(int dx=-2;dx<=2;dx++) block(w,x+dx,y+1,z+1,Material.OAK_FENCE);
            block(w,x-1,y+1,z+3,Material.OAK_STAIRS); block(w,x+1,y+1,z+3,Material.OAK_STAIRS);
            block(w,x,y+1,z+4,Material.CAULDRON);
            block(w,x,y+1,z-1,Material.CHEST);
            if(w.getBlockAt(x,y+1,z-1).getState() instanceof Chest c) {
                c.getBlockInventory().addItem(new ItemStack(Material.BREAD,3),new ItemStack(Material.COCOA_BEANS,3)); c.update();
            }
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
    private boolean village(World w,int x,int y,int z) {
        // 31x31 area; no forced chunk loads or overwriting blocks above natural terrain.
        if(!clear(w,x,y,z,15)) return false;
        for(int dx=-15;dx<=15;dx++) for(int dz=-15;dz<=15;dz++) {
            Block surface=w.getBlockAt(x+dx,y,z+dz);
            if(surface.getType().isAir()) surface.setType(w.getBlockAt(x+dx,y-1,z+dz).getType(),false);
            if(Math.abs(dx)<=1 || Math.abs(dz)<=1) block(w,x+dx,y+1,z+dz,Material.COARSE_DIRT);
        }
        Random random=new Random(w.getSeed() ^ ((long)x*341873128712L) ^ ((long)z*132897987541L));
        Material[] walls={Material.OAK_PLANKS,Material.BIRCH_PLANKS,Material.ACACIA_PLANKS,Material.MANGROVE_PLANKS,
                Material.BAMBOO_PLANKS,Material.PALE_OAK_PLANKS,Material.WARPED_PLANKS,Material.BRICKS,
                Material.POLISHED_GRANITE,Material.WAXED_EXPOSED_COPPER,Material.TUFF_BRICKS,Material.PRISMARINE_BRICKS,Material.CHERRY_PLANKS};
        Material[] roofs={Material.SPRUCE_PLANKS,Material.OAK_PLANKS,Material.MANGROVE_PLANKS,Material.DEEPSLATE_BRICKS};
        String[] jobs={"Sheriff office","Saloon","General store","Common house"};
        int i=0;
        for(int dx:new int[]{-8,8}) for(int dz:new int[]{-8,8}) {
            townBuilding(w,x+dx,y,z+dz,walls[random.nextInt(walls.length)],roofs[random.nextInt(roofs.length)],jobs[i++]);
        }
        return true;
    }
    private void townBuilding(World w,int x,int y,int z,Material wall,Material roof,String job) {
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            block(w,x+dx,y+1,z+dz,Material.SPRUCE_PLANKS);
            if(Math.abs(dx)==3 || Math.abs(dz)==3) for(int h=2;h<=4;h++) {
                if(dz==3 && dx==0 && h<=3) continue;
                block(w,x+dx,y+h,z+dz,wall);
            }
            block(w,x+dx,y+5,z+dz,roof);
        }
        block(w,x-3,y+3,z,Material.GLASS_PANE);block(w,x+3,y+3,z,Material.GLASS_PANE);
        block(w,x,y+4,z,Material.LANTERN);
        block(w,x-2,y+2,z-2,Material.CRAFTING_TABLE);block(w,x+2,y+2,z-2,Material.BARREL);
        block(w,x-1,y+2,z-2,Material.FURNACE);block(w,x+1,y+2,z-2,Material.BOOKSHELF);
        block(w,x+2,y+2,z+2,Material.OAK_SIGN);
        if(w.getBlockAt(x+2,y+2,z+2).getState() instanceof Sign sign) {
            sign.setLine(0,"Wild West");sign.setLine(1,job);sign.update();
        }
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
        if(args.length==2 && args[0].equalsIgnoreCase("scatter")) {
            String mode=args[1].toLowerCase(Locale.ROOT);
            if(!List.of("new","existing","off").contains(mode)) {sender.sendMessage("§e/westbuild scatter <new|existing|off>");return true;}
            plugin.getConfig().set("structures.auto-scatter",!mode.equals("off"));
            plugin.getConfig().set("structures.existing-chunks",mode.equals("existing"));
            plugin.saveConfig();
            sender.sendMessage("§eScatter: "+mode+". Existing mode changes loaded old chunks: backup first; land claims are not checked.");
            return true;
        }
        if(args.length!=1 || !TYPES.contains(args[0].toLowerCase(Locale.ROOT))) {sender.sendMessage("§e/westbuild <camp|shack|ranch|trading_post|frontier_village> | /westbuild scatter <new|existing|off>");return true;}
        Block target=p.getTargetBlockExact(16);
        if(target==null) {p.sendMessage("§cLook at a nearby natural ground block.");return true;}
        if(place(target.getWorld(),target.getX(),target.getY(),target.getZ(),args[0].toLowerCase(Locale.ROOT))) p.sendMessage("§aPlaced "+args[0]+".");
        else p.sendMessage("§cNo placement: requires a nearly level natural, empty, loaded area (31x31 for villages; 11x11 otherwise) in the main world.");
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args) {
        if(!sender.hasPermission("brineland.structures.admin")) return List.of();
        if(args.length==1) return List.of("camp","shack","ranch","trading_post","frontier_village","scatter").stream().filter(x->x.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if(args.length==2 && args[0].equalsIgnoreCase("scatter")) return List.of("new","existing","off").stream().filter(x->x.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
}
