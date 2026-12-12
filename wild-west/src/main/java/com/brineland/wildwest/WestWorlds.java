package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/** Tracks optional worlds; the normal overworld is also used for gameplay. */
final class WestWorlds implements TabExecutor {
    private final WildWestPlugin plugin;
    private final File file;
    private final Set<String> worlds=new LinkedHashSet<>();
    WestWorlds(WildWestPlugin plugin) {
        this.plugin=plugin; this.file=new File(plugin.getDataFolder(),"worlds.yml");
        if(file.isFile()) worlds.addAll(YamlConfiguration.loadConfiguration(file).getStringList("worlds"));
        Bukkit.getScheduler().runTask(plugin,this::loadWorlds);
    }
    boolean isWestWorld(World world) {
        // Bukkit lists the primary level first. Never include its Nether or End.
        List<World> loaded=Bukkit.getWorlds();
        return worlds.contains(world.getName()) || (!loaded.isEmpty() && loaded.get(0).getUID().equals(world.getUID()) && world.getEnvironment()==World.Environment.NORMAL);
    }
    private World create(String name, Long seed) {
        WorldCreator creator=new WorldCreator(name).environment(World.Environment.NORMAL).biomeProvider(new WestBiomeProvider());
        if(seed!=null) creator.seed(seed);
        return creator.createWorld();
    }
    private void loadWorlds() {
        for(String name:worlds) {
            try {
                if(Bukkit.getWorld(name)==null && create(name,null)==null) plugin.getLogger().severe("Could not load Wild West world: "+name);
            } catch(RuntimeException ex) { plugin.getLogger().log(Level.SEVERE,"Could not load Wild West world: "+name,ex); }
        }
    }
    private boolean save() {
        YamlConfiguration config=new YamlConfiguration(); config.set("worlds",new ArrayList<>(worlds));
        try { if(!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) throw new IOException("Cannot create plugin folder"); config.save(file); return true; }
        catch(IOException ex) { plugin.getLogger().log(Level.SEVERE,"Cannot save world list; generation will not survive restart",ex); return false; }
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if(!sender.hasPermission("brineland.world.manage")) {sender.sendMessage("§cNo permission."); return true;}
        if(args.length>=2 && args[0].equalsIgnoreCase("create")) {
            String name=args[1];
            if(args.length>3 || !name.matches("[A-Za-z0-9_-]{1,32}")) {sender.sendMessage("§cName must be 1–32 letters, numbers, underscores or hyphens."); return true;}
            if(Bukkit.getWorld(name)!=null || new File(Bukkit.getWorldContainer(),name).exists() || worlds.contains(name)) {sender.sendMessage("§cThat world or folder already exists. It was not changed."); return true;}
            Long seed=null; try {if(args.length==3) seed=Long.parseLong(args[2]);} catch(NumberFormatException ex) {sender.sendMessage("§cSeed must be a whole number."); return true;}
            worlds.add(name);
            if(!save()) {worlds.remove(name); sender.sendMessage("§cCould not save the world list; world creation cancelled."); return true;}
            try {
                World world=create(name,seed);
                if(world==null) throw new IllegalStateException("Server returned no world");
                sender.sendMessage("§aCreated "+name+". New chunks use the four Wild West biomes.");
            } catch(RuntimeException ex) {
                // Keep the world registered: a partially created folder must never be silently reopened with another provider.
                plugin.getLogger().log(Level.SEVERE,"Wild West world creation failed; inspect "+name+" before retrying",ex);
                sender.sendMessage("§cWorld creation failed. Check the server log and do not delete its folder without a backup.");
            }
            return true;
        }
        if(args.length==2 && args[0].equalsIgnoreCase("tp")) {
            if(!(sender instanceof Player p)) {sender.sendMessage("Players only."); return true;}
            if(!worlds.contains(args[1])) {sender.sendMessage("§cNot a registered Wild West world."); return true;}
            World world=Bukkit.getWorld(args[1]); if(world==null) {sender.sendMessage("§cWorld is not loaded."); return true;}
            if(!p.teleport(world.getSpawnLocation())) sender.sendMessage("§cTeleport was cancelled."); return true;
        }
        sender.sendMessage("§e/westworld create <new-name> [seed] | /westworld tp <name>"); return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
        if(!sender.hasPermission("brineland.world.manage")) return List.of();
        if(args.length==1) return List.of("create","tp").stream().filter(s->s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if(args.length==2 && args[0].equalsIgnoreCase("tp")) return worlds.stream().filter(s->s.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
}
