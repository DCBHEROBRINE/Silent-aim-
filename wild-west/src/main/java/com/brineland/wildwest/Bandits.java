package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.block.Block;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.world.*;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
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
    private boolean pathWarning,lookWarning;
    Bandits(WildWestPlugin plugin,WestWorlds worlds) {
        this.plugin=plugin; this.worlds=worlds; this.key=new NamespacedKey(plugin,"bandit");
        Bukkit.getPluginManager().registerEvents(this,plugin);
        task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,40,20);
        Bukkit.getScheduler().runTaskLater(plugin,()->Bukkit.getWorlds().forEach(w->{if(worlds.isWestWorld(w)) for(LivingEntity e:w.getLivingEntities()) inspect(e);}),20);
    }
    private boolean tagged(Entity entity) { return entity.getPersistentDataContainer().has(key,PersistentDataType.BYTE); }
    boolean supported(Entity e) {
        return e instanceof Monster && !e.hasMetadata("NPC") &&
                (e.getType()==EntityType.ZOMBIE || e.getType()==EntityType.HUSK || e.getType()==EntityType.SKELETON || e.getType()==EntityType.PIGLIN || e.getType()==EntityType.ZOMBIFIED_PIGLIN);
    }
    private void track(Entity entity) {
        if(!supported(entity) || !tagged(entity)) return;
        active.add(entity.getUniqueId());
        // Restore a tagged outlaw's revolver if another event removed its equipment.
        EntityEquipment eq=((LivingEntity)entity).getEquipment();
        if(eq!=null) {
            ItemStack held=eq.getItemInMainHand();
            String gun=held.hasItemMeta()?held.getItemMeta().getPersistentDataContainer().get(new NamespacedKey(plugin,"gun"),PersistentDataType.STRING):null;
            if(!"REVOLVER".equals(gun)) {eq.setItemInMainHand(plugin.makeGun(WildWestPlugin.Gun.REVOLVER,0));eq.setItemInMainHandDropChance(0);}
        }
    }
    private void inspect(Entity e) {
        if (tagged(e)) { track(e); return; }
        if (plugin.getConfig().getBoolean("bandits.enabled",true)
                && plugin.getConfig().getBoolean("bandits.convert-existing",true)
                && supported(e)) convert((Monster)e);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void onSpawn(CreatureSpawnEvent event) {
        if(!supported(event.getEntity()) || !worlds.isWestWorld(event.getEntity().getWorld())) return;
        CreatureSpawnEvent.SpawnReason reason=event.getSpawnReason();
        boolean group=reason==CreatureSpawnEvent.SpawnReason.NATURAL || reason==CreatureSpawnEvent.SpawnReason.SPAWNER_EGG || reason==CreatureSpawnEvent.SpawnReason.COMMAND;
        if(!group && reason!=CreatureSpawnEvent.SpawnReason.SPAWNER && reason!=CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER && reason!=CreatureSpawnEvent.SpawnReason.CHUNK_GEN) return;
        Monster zombie=(Monster)event.getEntity();
        if(!plugin.getConfig().getBoolean("bandits.enabled",true)) return;
        double chance=Math.max(0,Math.min(1,plugin.getConfig().getDouble("bandits.spawn-chance",0.6)));
        if(random.nextDouble()>=chance) return;
        Bukkit.getScheduler().runTask(plugin,()->{ if(convert(zombie) && group) spawnGroup(zombie); });
    }
    private boolean convert(Monster zombie) {
        int max=Math.max(0,plugin.getConfig().getInt("bandits.max-loaded",50));
        if(!supported(zombie) || !zombie.isValid() || zombie.isDead() || tagged(zombie) || !worlds.isWestWorld(zombie.getWorld()) || active.size()>=max) return false;
        zombie.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);
        if(zombie instanceof Zombie z) { z.setAdult(); z.setShouldBurnInDay(false); }
        if(zombie instanceof AbstractSkeleton skeleton) skeleton.setShouldBurnInDay(false);
        if(zombie instanceof PiglinAbstract piglin) piglin.setImmuneToZombification(true);
        zombie.setCustomName((zombie.getType()==EntityType.SKELETON || zombie.getType()==EntityType.PIGLIN || zombie.getType()==EntityType.ZOMBIFIED_PIGLIN)?"§cOutlaw":"§6Bandit"); zombie.setCustomNameVisible(true); zombie.setCanPickupItems(false);
        EntityEquipment eq=zombie.getEquipment();
        if(eq!=null) {
            eq.setHelmet(clothes(Material.LEATHER_HELMET, Color.fromRGB(89,52,30))); eq.setHelmetDropChance(0);
            eq.setChestplate(clothes(Material.LEATHER_CHESTPLATE,Color.fromRGB(111,69,41))); eq.setChestplateDropChance(0);
            eq.setLeggings(clothes(Material.LEATHER_LEGGINGS,Color.fromRGB(72,59,46))); eq.setLeggingsDropChance(0);
            eq.setBoots(clothes(Material.LEATHER_BOOTS,Color.fromRGB(64,39,26))); eq.setBootsDropChance(0);
            eq.setItemInMainHand(plugin.makeGun(WildWestPlugin.Gun.REVOLVER,0)); eq.setItemInMainHandDropChance(0);
        }
        active.add(zombie.getUniqueId());
        if(random.nextDouble()<Math.max(0,Math.min(1,plugin.getConfig().getDouble("bandits.horse-chance",0.35)))) try {
            Horse horse=zombie.getWorld().spawn(zombie.getLocation(),Horse.class);
            horse.setRemoveWhenFarAway(true); if(!horse.addPassenger(zombie)) horse.remove();
        } catch(RuntimeException ex) {plugin.getLogger().warning("Could not spawn bandit horse: "+ex.getMessage());}
        return true;
    }
    private ItemStack clothes(Material type,Color color) {
        ItemStack item=new ItemStack(type);
        if(item.getItemMeta() instanceof LeatherArmorMeta meta) {meta.setColor(color);item.setItemMeta(meta);}
        return item;
    }
    private void spawnGroup(Monster leader) {
        if(!plugin.getConfig().getBoolean("bandits.groups.enabled",true)) return;
        int available=Math.max(0, plugin.getConfig().getInt("bandits.max-loaded",50)-active.size());
        int additional=OutlawGroups.additional(random,plugin.getConfig().getInt("bandits.groups.min-size",3),
                plugin.getConfig().getInt("bandits.groups.max-size",5),
                plugin.getConfig().getDouble("bandits.groups.rare-chance",0.1),
                plugin.getConfig().getInt("bandits.groups.rare-max-size",7),available);
        World world=leader.getWorld(); Location base=leader.getLocation();
        EntityType[] choices={EntityType.ZOMBIE,EntityType.HUSK,EntityType.SKELETON,EntityType.PIGLIN};
        for(int i=0;i<additional;i++) {
            Location candidate=findSafeSpot(world,base);
            if(candidate==null) continue;
            try {
                Entity spawned=world.spawnEntity(candidate,choices[random.nextInt(choices.length)],CreatureSpawnEvent.SpawnReason.CUSTOM);
                // Cancelled spawns and disabled/full bands must not leave unconverted extras.
                if(!(spawned instanceof Monster member) || !convert(member)) spawned.remove();
            } catch(RuntimeException ex) {
                plugin.getLogger().warning("Could not spawn an outlaw companion: "+ex.getMessage());
                return;
            }
        }
    }
    private Location findSafeSpot(World world,Location base) {
        for(int attempt=0;attempt<12;attempt++) {
            int x=base.getBlockX()+random.nextInt(11)-5, z=base.getBlockZ()+random.nextInt(11)-5;
            if(!world.isChunkLoaded(x>>4,z>>4)) continue;
            for(int dy:new int[]{0,1,-1,2,-2}) {
                int y=base.getBlockY()+dy;
                if(y<=world.getMinHeight() || y+1>=world.getMaxHeight()) continue;
                Block foot=world.getBlockAt(x,y,z), head=world.getBlockAt(x,y+1,z), floor=world.getBlockAt(x,y-1,z);
                Material type=floor.getType();
                if(foot.getType().isAir() && head.getType().isAir() && type.isSolid()
                        && type!=Material.MAGMA_BLOCK && type!=Material.CACTUS && type!=Material.CAMPFIRE && type!=Material.SOUL_CAMPFIRE)
                    return new Location(world,x+0.5,y,z+0.5);
            }
        }
        return null;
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
            try {z.lookAt(closest);} catch(RuntimeException | LinkageError ex) {
                if(!lookWarning) {plugin.getLogger().warning("Outlaw look control unavailable on this server; shooting will continue.");lookWarning=true;}
            }
            if(z.getVehicle() instanceof Horse horse && dist>64) {
                // Some hybrid servers do not implement Paper pathfinding; never stop the shooting task for it.
                try {var path=horse.getPathfinder();if(path!=null)path.moveTo(closest,1.1);}
                catch(RuntimeException | LinkageError ex) {if(!pathWarning){plugin.getLogger().warning("Horse pathfinding unavailable; mounted outlaws can still shoot.");pathWarning=true;}}
            }
            Vector direction=closest.getEyeLocation().toVector().subtract(z.getEyeLocation().toVector());
            if(direction.lengthSquared()<0.01) continue;
            Entity vehicle=z.getVehicle();
            RayTraceResult hit=z.getWorld().rayTrace(z.getEyeLocation(),direction.normalize(),range,FluidCollisionMode.NEVER,true,0.25,
                    e->e instanceof LivingEntity && !e.equals(z) && !e.equals(vehicle));
            nextShot.put(id,now+cooldown);
            if(hit!=null && hit.getHitEntity() instanceof Player p && p.equals(closest)) p.damage(damage,z);
            // A few lightweight particles make the simulated revolver shot visible.
            double shotDistance=Math.min(range,Math.sqrt(dist));
            Location muzzle=z.getEyeLocation();
            for(int step=1;step<=3;step++) {
                Location trace=muzzle.clone().add(direction.clone().multiply(shotDistance*step/4.0));
                z.getWorld().spawnParticle(Particle.CRIT,trace,1,0,0,0,0);
            }
            z.getWorld().playSound(z.getLocation(),Sound.ENTITY_GENERIC_EXPLODE,0.5f,1.7f);
        }
    }
    void shutdown() {task.cancel(); active.clear(); nextShot.clear();}
}
