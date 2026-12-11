package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import java.util.*;

/** Opt-in, operator-placed prototype turret, backed by persistent armor-stand data. */
final class Turrets implements Listener,TabExecutor {
    private final WildWestPlugin plugin;
    private final NamespacedKey itemKey,ownerKey,ammoKey;
    private final Set<UUID> active=new HashSet<>();
    private final Map<UUID,Long> next=new HashMap<>();
    private final BukkitTask task;
    Turrets(WildWestPlugin plugin) {
        this.plugin=plugin;itemKey=new NamespacedKey(plugin,"turret_item");ownerKey=new NamespacedKey(plugin,"turret_owner");ammoKey=new NamespacedKey(plugin,"turret_ammo");
        Bukkit.getPluginManager().registerEvents(this,plugin);
        task=Bukkit.getScheduler().runTaskTimer(plugin,this::tick,40,10);
        Bukkit.getScheduler().runTaskLater(plugin,()->Bukkit.getWorlds().forEach(w->w.getEntities().forEach(this::track)),20);
    }
    private boolean turret(Entity e) {return e instanceof ArmorStand && e.getPersistentDataContainer().has(ownerKey,PersistentDataType.STRING);}
    private boolean item(ItemStack i) {return i!=null && i.getType()==Material.STICK && i.hasItemMeta() && i.getItemMeta().getPersistentDataContainer().has(itemKey,PersistentDataType.BYTE);}
    private void track(Entity e) {if(turret(e))active.add(e.getUniqueId());}
    private ItemStack item() {
        ItemStack i=new ItemStack(Material.STICK);ItemMeta m=i.getItemMeta();m.setDisplayName("§6Minigun Turret");m.setMaxStackSize(1);
        m.setLore(List.of("§7Place on a block", "§7Right-click: load minigun ammo", "§7Sneak + right-click: remove"));
        m.getPersistentDataContainer().set(itemKey,PersistentDataType.BYTE,(byte)1);
        var model=m.getCustomModelDataComponent();model.setStrings(List.of("brineland:turret"));m.setCustomModelDataComponent(model);i.setItemMeta(m);return i;
    }
    @Override public boolean onCommand(CommandSender sender,Command c,String label,String[] args) {
        if(!sender.hasPermission("brineland.turret.admin")) {sender.sendMessage("§cNo permission.");return true;}
        if(args.length!=2 || !args[0].equalsIgnoreCase("give")) {sender.sendMessage("§e/turret give <online-player>");return true;}
        Player p=Bukkit.getPlayerExact(args[1]);if(p==null){sender.sendMessage("§cPlayer not online.");return true;}
        p.getInventory().addItem(item()).values().forEach(i->p.getWorld().dropItemNaturally(p.getLocation(),i));sender.sendMessage("§aTurret item given to "+p.getName());return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command c,String alias,String[] a) {
        if(!sender.hasPermission("brineland.turret.admin"))return List.of();
        if(a.length==1)return "give".startsWith(a[0].toLowerCase(Locale.ROOT))?List.of("give"):List.of();
        if(a.length==2)return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(n->n.toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT))).toList();return List.of();
    }
    @EventHandler public void onPlace(PlayerInteractEvent e) {
        if(e.getHand()!=EquipmentSlot.HAND || e.getAction()!=Action.RIGHT_CLICK_BLOCK || e.useItemInHand()==Event.Result.DENY || !item(e.getItem()))return;
        Player p=e.getPlayer();e.setCancelled(true);
        if(!plugin.getConfig().getBoolean("turrets.enabled",false)) {p.sendMessage("§cTurrets are disabled in config.yml.");return;}
        if(!p.hasPermission("brineland.turret.place")){p.sendMessage("§cNo permission.");return;}
        int limit=Math.max(0,plugin.getConfig().getInt("turrets.max-loaded",20));if(active.size()>=limit){p.sendMessage("§cLoaded turret limit reached.");return;}
        var block=e.getClickedBlock().getRelative(e.getBlockFace());if(!block.isPassable() || !block.getRelative(0,1,0).isPassable()){p.sendMessage("§cNot enough space.");return;}
        Location location=block.getLocation().add(0.5,0,0.5);
        ArmorStand stand=location.getWorld().spawn(location,ArmorStand.class,a->{
            a.setVisible(false);a.setGravity(false);a.setCustomNameVisible(true);
            a.getPersistentDataContainer().set(ownerKey,PersistentDataType.STRING,p.getUniqueId().toString());
            a.getPersistentDataContainer().set(ammoKey,PersistentDataType.INTEGER,0);
            if(a.getEquipment()!=null){a.getEquipment().setHelmet(item());a.getEquipment().setHelmetDropChance(0);}
            a.setCustomName("§6Turret §7[0 ammo]");
        });
        if(!stand.isValid()){p.sendMessage("§cTurret placement was cancelled.");return;}
        active.add(stand.getUniqueId());p.getInventory().setItemInMainHand(null);p.sendMessage("§aTurret placed. Right-click it with minigun ammunition in your inventory.");
    }
    @EventHandler(ignoreCancelled=true) public void onInteract(PlayerInteractAtEntityEvent e) {
        if(e.getHand()!=EquipmentSlot.HAND || !turret(e.getRightClicked()))return;e.setCancelled(true);
        Player p=e.getPlayer();ArmorStand a=(ArmorStand)e.getRightClicked();
        if(!p.getUniqueId().toString().equals(a.getPersistentDataContainer().get(ownerKey,PersistentDataType.STRING)) && !p.hasPermission("brineland.turret.admin")){p.sendMessage("§cOnly the owner or an administrator can manage this turret.");return;}
        if(p.isSneaking()) {
            p.getInventory().addItem(item()).values().forEach(i->p.getWorld().dropItemNaturally(p.getLocation(),i));active.remove(a.getUniqueId());next.remove(a.getUniqueId());a.remove();p.sendMessage("§eTurret removed; loaded ammunition was discarded.");return;
        }
        int current=a.getPersistentDataContainer().getOrDefault(ammoKey,PersistentDataType.INTEGER,0),capacity=Math.max(1,plugin.getConfig().getInt("turrets.capacity",200)),needed=Math.max(0,capacity-current),taken=0;
        for(int slot=0;slot<36 && taken<needed;slot++) {ItemStack ammo=p.getInventory().getItem(slot);
            if(plugin.read(ammo,plugin.ammoKey,Material.STONE_BUTTON)!=WildWestPlugin.Gun.MINIGUN)continue;
            int n=Math.min(ammo.getAmount(),needed-taken);taken+=n;if(n==ammo.getAmount())p.getInventory().setItem(slot,null);else ammo.setAmount(ammo.getAmount()-n);
        }
        a.getPersistentDataContainer().set(ammoKey,PersistentDataType.INTEGER,current+taken);a.setCustomName("§6Turret §7["+(current+taken)+" ammo]");p.sendMessage("§eTurret ammunition: "+(current+taken)+"/"+capacity);
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void onDamage(EntityDamageByEntityEvent e) {
        if(!turret(e.getEntity()))return;Entity attacker=e.getDamager();if(attacker instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Entity shooter)attacker=shooter;
        if(attacker instanceof Player p && !p.getUniqueId().toString().equals(e.getEntity().getPersistentDataContainer().get(ownerKey,PersistentDataType.STRING)) && !p.hasPermission("brineland.turret.admin"))e.setCancelled(true);
    }
    @EventHandler public void onDeath(EntityDeathEvent e){if(turret(e.getEntity())){e.getDrops().clear();active.remove(e.getEntity().getUniqueId());next.remove(e.getEntity().getUniqueId());}}
    @EventHandler public void onLoad(ChunkLoadEvent e){for(Entity x:e.getChunk().getEntities())track(x);}
    @EventHandler public void onUnload(ChunkUnloadEvent e){for(Entity x:e.getChunk().getEntities()){active.remove(x.getUniqueId());next.remove(x.getUniqueId());}}
    private void tick() {
        if(!plugin.getConfig().getBoolean("turrets.enabled",false))return;
        double range=Math.max(1,Math.min(48,plugin.getConfig().getDouble("turrets.range",16))),damage=Math.max(0,Math.min(50,plugin.getConfig().getDouble("turrets.damage",4)));
        long interval=Math.max(500,plugin.getConfig().getLong("turrets.interval-ticks",10)*50L),now=System.currentTimeMillis();
        for(UUID id:new ArrayList<>(active)) {
            Entity raw=Bukkit.getEntity(id);if(!(raw instanceof ArmorStand a)||!a.isValid()||!turret(a)){active.remove(id);next.remove(id);continue;}
            int ammo=a.getPersistentDataContainer().getOrDefault(ammoKey,PersistentDataType.INTEGER,0);if(ammo<1 || now<next.getOrDefault(id,0L))continue;
            Monster nearest=null;double distance=range*range;
            for(Entity e:a.getNearbyEntities(range,range,range))if(e instanceof Monster m && !m.isDead()){double d=m.getLocation().distanceSquared(a.getLocation());if(d<distance){distance=d;nearest=m;}}
            if(nearest==null)continue;Location origin=a.getLocation().add(0,1.4,0);Vector direction=nearest.getEyeLocation().toVector().subtract(origin.toVector());if(direction.lengthSquared()<0.01)continue;
            RayTraceResult hit=a.getWorld().rayTrace(origin,direction.normalize(),range,FluidCollisionMode.NEVER,true,0.2,e->e instanceof LivingEntity && !e.equals(a));
            if(hit==null || !nearest.equals(hit.getHitEntity()))continue;
            next.put(id,now+interval);a.getPersistentDataContainer().set(ammoKey,PersistentDataType.INTEGER,ammo-1);a.setCustomName("§6Turret §7["+(ammo-1)+" ammo]");nearest.damage(damage,a);a.getWorld().playSound(a.getLocation(),Sound.ENTITY_GENERIC_EXPLODE,0.5f,1.7f);
        }
    }
    void shutdown(){task.cancel();active.clear();next.clear();}
}
