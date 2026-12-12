package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.world.*;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import java.util.*;

/** Converts normal zombies, husks and skeletons into armed bandits in the main world. */
final class Bandits implements Listener {
    private final WildWestPlugin plugin;
    private final WestWorlds worlds;
    private final NamespacedKey key;
    private final Set<UUID> active=new HashSet<>();
    private final Map<UUID,Long> nextShot=new HashMap<>();
    private final Random random=new Random();
    private final BukkitTask task;
    Bandits(WildWestPlugin plugin,WestWorlds worlds) {
        this.plugin=plugin; this.worlds=worlds; this.key=new NamespacedKey(plugin,"bandit");
        Bukkit.getPluginManager().registerEvents(this,plugin);
        task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,40,20);
        Bukkit.getScheduler().runTaskLater(plugin,()->Bukkit.getWorlds().forEach(w->{if(worlds.isWestWorld(w)) for(LivingEntity e:w.getLivingEntities()) inspect(e);}),20);
    }
    private boolean tagged(Entity entity) { return entity.getPersistentDataContainer().has(key,PersistentDataType.BYTE); }
    boolean supported(Entity e) {
        return e instanceof Monster && !e.hasMetadata("NPC") &&
                (e.getType()==EntityType.ZOMBIE || e.getType()==EntityType.HUSK || e.getType()==EntityType.SKELETON);
    }
    private void track(Entity entity) {if(supported(entity) && tagged(entity)) active.add(entity.getUniqueId());}
    private void inspect(Entity e) {
        if (tagged(e)) { track(e); return; }
        if (plugin.getConfig().getBoolean("bandits.enabled",true)
                && plugin.getConfig().getBoolean("bandits.convert-existing",true)
                && supported(e)) convert((Monster)e);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void onSpawn(CreatureSpawnEvent event) {
        if(!supported(event.getEntity()) || event.getSpawnReason()!=CreatureSpawnEvent.SpawnReason.NATURAL || !worlds.isWestWorld(event.getEntity().getWorld())) return;
        Monster zombie=(Monster)event.getEntity();
        if(!plugin.getConfig().getBoolean("bandits.enabled",true)) return;
        double chance=Math.max(0,Math.min(1,plugin.getConfig().getDouble("bandits.spawn-chance",0.6)));
        if(random.nextDouble()>=chance) return;
        Bukkit.getScheduler().runTask(plugin,()->convert(zombie));
    }
    private void convert(Monster zombie) {
        int max=Math.max(0,plugin.getConfig().getInt("bandits.max-loaded",50));
        if(!supported(zombie) || !zombie.isValid() || zombie.isDead() || tagged(zombie) || !worlds.isWestWorld(zombie.getWorld()) || active.size()>=max) return;
        zombie.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);
        if(zombie instanceof Zombie z) { z.setAdult(); z.setShouldBurnInDay(false); }
        zombie.setCustomName(random.nextBoolean()?"§6Bandit":"§cOutlaw"); zombie.setCustomNameVisible(true); zombie.setCanPickupItems(false);
        EntityEquipment eq=zombie.getEquipment();
        if(eq!=null) {
            eq.setHelmet(new ItemStack(Material.LEATHER_HELMET)); eq.setHelmetDropChance(0);
            eq.setItemInMainHand(plugin.makeGun(WildWestPlugin.Gun.REVOLVER,0)); eq.setItemInMainHandDropChance(0);
        }
        active.add(zombie.getUniqueId());
        try {
            Horse horse=zombie.getWorld().spawn(zombie.getLocation(),Horse.class);
            horse.setRemoveWhenFarAway(true); horse.addPassenger(zombie);
        } catch(RuntimeException ex) {plugin.getLogger().warning("Could not spawn bandit horse: "+ex.getMessage());}
    }
    @EventHandler public void onChunkLoad(ChunkLoadEvent e) {if(worlds.isWestWorld(e.getWorld())) for(Entity entity:e.getChunk().getEntities()) inspect(entity);}
    @EventHandler public void onChunkUnload(ChunkUnloadEvent e) {for(Entity entity:e.getChunk().getEntities()) {active.remove(entity.getUniqueId()); nextShot.remove(entity.getUniqueId());}}
    // Prevent tagged skeletons from using a vanilla bow in addition to revolver shots.
    @EventHandler(ignoreCancelled=true) public void onBow(EntityShootBowEvent e) {
        if(tagged(e.getEntity()) && supported(e.getEntity())) e.setCancelled(true);
    }
    @EventHandler public void onDeath(EntityDeathEvent e) {active.remove(e.getEntity().getUniqueId()); nextShot.remove(e.getEntity().getUniqueId());}
    private void tick() {
        if(!plugin.getConfig().getBoolean("bandits.enabled",true)) return;
        long now=System.currentTimeMillis();
        double range=Math.max(1,Math.min(64,plugin.getConfig().getDouble("bandits.range",24)));
        double damage=Math.max(0,Math.min(100,plugin.getConfig().getDouble("bandits.damage",5)));
        long cooldown=Math.max(1000,plugin.getConfig().getLong("bandits.shot-interval-ticks",40)*50L);
        for(UUID id:new ArrayList<>(active)) {
            Entity raw=Bukkit.getEntity(id);
            if(!(raw instanceof Monster z) || !supported(z) || !z.isValid() || z.isDead()) {active.remove(id); nextShot.remove(id); continue;}
            if(!worlds.isWestWorld(z.getWorld()) || now<nextShot.getOrDefault(id,0L)) continue;
            Player closest=null; double dist=range*range;
            for(Entity e:z.getNearbyEntities(range,range,range)) if(e instanceof Player p && !p.hasMetadata("NPC") && p.getGameMode()!=GameMode.CREATIVE && p.getGameMode()!=GameMode.SPECTATOR && !p.isDead()) {
                double d=p.getLocation().distanceSquared(z.getLocation()); if(d<dist && z.hasLineOfSight(p)) {dist=d;closest=p;}
            }
            if(closest==null) continue;
            z.lookAt(closest);
            if(z.getVehicle() instanceof Horse horse && dist>64) {
                // Paper pathfinding gives the horse a chance to chase; terrain may block its path.
                horse.getPathfinder().moveTo(closest,1.1);
            }
            Vector direction=closest.getEyeLocation().toVector().subtract(z.getEyeLocation().toVector());
            if(direction.lengthSquared()<0.01) continue;
            Entity vehicle=z.getVehicle();
            RayTraceResult hit=z.getWorld().rayTrace(z.getEyeLocation(),direction.normalize(),range,FluidCollisionMode.NEVER,true,0.25,
                    e->e instanceof LivingEntity && !e.equals(z) && !e.equals(vehicle));
            nextShot.put(id,now+cooldown);
            if(hit!=null && hit.getHitEntity() instanceof Player p && p.equals(closest)) p.damage(damage,z);
            z.getWorld().playSound(z.getLocation(),Sound.ENTITY_GENERIC_EXPLODE,0.5f,1.7f);
        }
    }
    void shutdown() {task.cancel(); active.clear(); nextShot.clear();}
}
