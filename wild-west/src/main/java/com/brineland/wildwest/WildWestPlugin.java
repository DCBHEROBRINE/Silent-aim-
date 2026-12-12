package com.brineland.wildwest;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

public class WildWestPlugin extends JavaPlugin implements Listener, TabExecutor {
    // Each weapon uses its own marked ammunition. Ordinary sticks/buttons are never guns or ammo.
    enum Gun {
        AK47("AK-47", 30, 14, 55, 4, Material.RED_DYE),
        MP5("MP5", 30, 11, 40, 3, Material.BLUE_DYE),
        SHOTGUN("Shotgun", 8, 24, 25, 15, Material.GREEN_DYE),
        SNIPER("Sniper Rifle", 5, 36, 100, 24, Material.WHITE_DYE),
        REVOLVER("Revolver", 6, 18, 45, 10, Material.YELLOW_DYE),
        ASSAULT_RIFLE("Assault Rifle", 30, 16, 60, 5, Material.ORANGE_DYE),
        MINIGUN("Minigun", 100, 11, 45, 2, Material.BLACK_DYE);
        final String label; final int magazine; final double damage, range; final int cooldown; final Material dye;
        Gun(String label, int magazine, double damage, double range, int cooldown, Material dye) {
            this.label=label; this.magazine=magazine; this.damage=damage; this.range=range; this.cooldown=cooldown; this.dye=dye;
        }
        String model() { return name().toLowerCase(Locale.ROOT); }
    }
    private NamespacedKey gunKey, loadedKey;
    NamespacedKey ammoKey;
    private WestWorlds westWorlds;
    private Bandits bandits;
    private Essentials essentials;
    private Bounties bounties;
    private Turrets turrets;
    private DailyQuests quests;
    private GunScope scope;
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private final Set<UUID> firing = new HashSet<>();
    private static final class GunMenu implements InventoryHolder {
        private Inventory inventory;
        public Inventory getInventory() { return inventory; }
    }
    @Override public void onEnable() {
        gunKey = new NamespacedKey(this,"gun"); ammoKey = new NamespacedKey(this,"ammo"); loadedKey = new NamespacedKey(this,"loaded");
        Objects.requireNonNull(getCommand("guns")).setExecutor(this);
        Objects.requireNonNull(getCommand("westgive")).setExecutor(this);
        Objects.requireNonNull(getCommand("westgive")).setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this,this);
        saveDefaultConfig();
        migrateOldDefaults();
        westWorlds = new WestWorlds(this);
        bandits = new Bandits(this,westWorlds);
        var structures = new WestStructures(this,westWorlds);
        Objects.requireNonNull(getCommand("westbuild")).setExecutor(structures);
        Objects.requireNonNull(getCommand("westbuild")).setTabCompleter(structures);
        turrets = new Turrets(this);
        Objects.requireNonNull(getCommand("turret")).setExecutor(turrets);
        Objects.requireNonNull(getCommand("turret")).setTabCompleter(turrets);
        essentials = new Essentials(this);
        for (String name : List.of("spawn","setspawn","home","sethome","delhome","homes","warp","setwarp","delwarp","warps","back","tpa","tpaccept","tpdeny")) {
            Objects.requireNonNull(getCommand(name)).setExecutor(essentials);
            Objects.requireNonNull(getCommand(name)).setTabCompleter(essentials);
        }
        var menus=new ServerMenus(this);
        for(String name:List.of("admin","rules","craft","enderchest","msg","reply")) {
            Objects.requireNonNull(getCommand(name)).setExecutor(menus);
            Objects.requireNonNull(getCommand(name)).setTabCompleter(menus);
        }
        scope=new GunScope(this);
        Objects.requireNonNull(getCommand("scope")).setExecutor(scope);
        var questCommand=Objects.requireNonNull(getCommand("quests"));
        try {quests=new DailyQuests(this);questCommand.setExecutor(quests);questCommand.setTabCompleter(quests);}
        catch(java.sql.SQLException ex) {getLogger().log(java.util.logging.Level.SEVERE,"Daily quests unavailable",ex);questCommand.setExecutor((sender,command,label,args)->{sender.sendMessage("§cQuest storage is unavailable.");return true;});}
        var bountyCommand=Objects.requireNonNull(getCommand("bounty"));
        if(getConfig().getBoolean("bounties.enabled",false) && Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            try {bounties=new Bounties(this); bountyCommand.setExecutor(bounties); bountyCommand.setTabCompleter(bounties);}
            catch(Exception e) {getLogger().log(java.util.logging.Level.SEVERE,"Bounties unavailable",e);}
        }
        if(bounties==null) bountyCommand.setExecutor((sender,command,label,args)->{sender.sendMessage("§cBounties are disabled or Vault is unavailable.");return true;});
        for (Gun g : Gun.values()) registerRecipes(g);
        Bukkit.getOnlinePlayers().forEach(this::discoverRecipes);
        getLogger().info("Experimental guns enabled. Test on a non-production server first.");
    }
    private void migrateOldDefaults() {
        if(getConfig().getBoolean("migrations.automatic-structures-v05",false)) return;
        // The owner requested automatic placement on the downloaded main world.
        // This one-time migration updates old defaults; thereafter admin changes are respected.
        if(getConfig().getInt("bandits.groups.min-size",2)==2 && getConfig().getInt("bandits.groups.max-size",4)==4) {
            getConfig().set("bandits.groups.min-size",3); getConfig().set("bandits.groups.max-size",5);
        }
        getConfig().set("structures.auto-scatter",true);
        getConfig().set("structures.existing-chunks",true);
        getConfig().set("migrations.automatic-structures-v05",true);
        saveConfig();
        getLogger().warning("Automatic structures enabled for existing main-world chunks. Back up your world; land claims are NOT checked. Disable in config.yml if needed.");
    }
    @Override public void onDisable() { if(bandits!=null) bandits.shutdown(); if(essentials!=null) essentials.shutdown(); if(bounties!=null) bounties.shutdown(); if(turrets!=null) turrets.shutdown(); if(quests!=null) quests.shutdown(); if(scope!=null) scope.shutdown(); lastShot.clear(); firing.clear(); }
    private void registerRecipes(Gun g) {
        ShapedRecipe gun = new ShapedRecipe(new NamespacedKey(this,"gun_"+g.model()), makeGun(g, 0));
        gun.shape(" I ","DSI"," I "); gun.setIngredient('I',Material.IRON_INGOT); gun.setIngredient('D',g.dye); gun.setIngredient('S',Material.STICK);
        getServer().addRecipe(gun);
        ShapedRecipe bullet = new ShapedRecipe(new NamespacedKey(this,"ammo_"+g.model()), makeAmmo(g,8));
        bullet.shape(" G ","DBI"); bullet.setIngredient('G',Material.GUNPOWDER); bullet.setIngredient('D',g.dye);
        bullet.setIngredient('B',Material.STONE_BUTTON); bullet.setIngredient('I',Material.IRON_NUGGET);
        getServer().addRecipe(bullet);
    }
    ItemStack makeGun(Gun g, int loaded) {
        ItemStack item = new ItemStack(Material.STICK); ItemMeta m = item.getItemMeta();
        m.setDisplayName("§6"+g.label); m.setMaxStackSize(1); m.getPersistentDataContainer().set(gunKey,PersistentDataType.STRING,g.name());
        m.getPersistentDataContainer().set(loadedKey,PersistentDataType.INTEGER,loaded);
        var component=m.getCustomModelDataComponent(); component.setStrings(List.of("brineland:"+g.model())); m.setCustomModelDataComponent(component);
        m.setLore(List.of("§7Ammo: §e"+loaded+"/"+g.magazine,"§7Right-click: fire", "§7Sneak + right-click: reload", "§7Requires " + g.label + " ammunition"));
        item.setItemMeta(m); return item;
    }
    private ItemStack makeAmmo(Gun g,int count) {
        ItemStack item=new ItemStack(Material.STONE_BUTTON,count); ItemMeta m=item.getItemMeta();
        m.setDisplayName("§e"+g.label+" ammunition"); m.setLore(List.of("§7For: "+g.label));
        m.getPersistentDataContainer().set(ammoKey,PersistentDataType.STRING,g.name());
        var component=m.getCustomModelDataComponent(); component.setStrings(List.of("brineland:bullet")); m.setCustomModelDataComponent(component);
        item.setItemMeta(m); return item;
    }
    Gun gunInHand(Player p) {return read(p.getInventory().getItemInMainHand(),gunKey,Material.STICK);}
    Gun read(ItemStack item, NamespacedKey key, Material expected) {
        if (item==null || item.getType()!=expected || !item.hasItemMeta()) return null;
        String id=item.getItemMeta().getPersistentDataContainer().get(key,PersistentDataType.STRING);
        if (id==null) return null; try { return Gun.valueOf(id); } catch (IllegalArgumentException e) { return null; }
    }
    private int loaded(ItemStack item) {
        return Math.max(0,item.getItemMeta().getPersistentDataContainer().getOrDefault(loadedKey,PersistentDataType.INTEGER,0));
    }
    private void setLoaded(ItemStack item,Gun gun,int amount) {
        ItemMeta m=item.getItemMeta(); m.getPersistentDataContainer().set(loadedKey,PersistentDataType.INTEGER,amount);
        m.setLore(List.of("§7Ammo: §e"+amount+"/"+gun.magazine,"§7Right-click: fire","§7Sneak + right-click: reload","§7Requires " + gun.label + " ammunition")); item.setItemMeta(m);
    }
    @EventHandler public void onUse(PlayerInteractEvent event) {
        if (event.useItemInHand() == Event.Result.DENY) return;
        if (event.getHand()!=EquipmentSlot.HAND || (event.getAction()!=Action.RIGHT_CLICK_AIR && event.getAction()!=Action.RIGHT_CLICK_BLOCK)) return;
        Player player=event.getPlayer(); ItemStack item=player.getInventory().getItemInMainHand(); Gun g=read(item,gunKey,Material.STICK); if(g==null) return;
        event.setCancelled(true);
        if(!player.hasPermission("brineland.guns.fire")) { player.sendMessage("§cYou cannot use guns."); return; }
        if(player.isSneaking()) { reload(player,item,g); return; }
        if(loaded(item)<1) { player.sendMessage("§eEmpty! Sneak + right-click to reload."); return; }
        long now=System.currentTimeMillis(); if(now-lastShot.getOrDefault(player.getUniqueId(),0L)<g.cooldown*50L) return;
        lastShot.put(player.getUniqueId(),now); setLoaded(item,g,loaded(item)-1); player.getInventory().setItemInMainHand(item);
        Vector direction=player.getEyeLocation().getDirection();
        RayTraceResult hit=player.getWorld().rayTrace(player.getEyeLocation(),direction,g.range,FluidCollisionMode.NEVER,true,0.15,
                entity -> entity instanceof LivingEntity && !entity.equals(player));
        if(hit!=null && hit.getHitEntity() instanceof LivingEntity target && (!(target instanceof Player) || player.getWorld().getPVP())) {
            double configured=getConfig().getDouble("guns.damage."+g.model(),g.damage);
            double damage=Double.isFinite(configured)?Math.max(0,Math.min(100,configured)):g.damage;
            firing.add(player.getUniqueId());
            try {target.damage(damage,player);} finally {firing.remove(player.getUniqueId());}
        }
        player.getWorld().playSound(player.getLocation(),Sound.ENTITY_GENERIC_EXPLODE,0.55f,1.6f);
    }
    private boolean customItem(ItemStack item) {return read(item,gunKey,Material.STICK)!=null || read(item,ammoKey,Material.STONE_BUTTON)!=null;}
    private boolean customIngredients(CraftingInventory inv) {
        for(ItemStack ingredient:inv.getMatrix()) if(customItem(ingredient)) return true;
        return false;
    }
    @EventHandler(ignoreCancelled=true) public void onPlaceAmmo(BlockPlaceEvent e) {if(customItem(e.getItemInHand())) e.setCancelled(true);}
    @EventHandler public void onPrepareCraft(PrepareItemCraftEvent e) {if(customIngredients(e.getInventory())) e.getInventory().setResult(null);}
    @EventHandler(ignoreCancelled=true) public void onCraft(CraftItemEvent e) {if(customIngredients(e.getInventory())) e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void onFurnaceFuel(FurnaceBurnEvent e) {if(customItem(e.getFuel())) e.setCancelled(true);}
    @EventHandler(ignoreCancelled=true) public void onGunMelee(EntityDamageByEntityEvent e) {
        if(e.getDamager() instanceof Player p && !firing.contains(p.getUniqueId()) && read(p.getInventory().getItemInMainHand(),gunKey,Material.STICK)!=null) e.setCancelled(true);
    }
    private void reload(Player p,ItemStack gun,Gun type) {
        int current=loaded(gun), needed=type.magazine-current; if(needed<=0) {p.sendMessage("§eMagazine is full."); return;}
        PlayerInventory inv=p.getInventory(); int taken=0;
        for(int slot=0;slot<36 && taken<needed;slot++) { ItemStack ammo=inv.getItem(slot);
            if(read(ammo,ammoKey,Material.STONE_BUTTON)!=type) continue;
            int n=Math.min(ammo.getAmount(),needed-taken); taken+=n;
            if(n==ammo.getAmount()) inv.setItem(slot,null); else ammo.setAmount(ammo.getAmount()-n);
        }
        if(taken==0) {p.sendMessage("§cNo compatible ammunition."); return;}
        setLoaded(gun,type,current+taken); p.getInventory().setItemInMainHand(gun); p.sendMessage("§aReloaded: "+(current+taken)+"/"+type.magazine);
        p.playSound(p.getLocation(),Sound.BLOCK_IRON_TRAPDOOR_CLOSE,0.8f,1.3f);
    }
    private void openMenu(Player p) {
        GunMenu holder=new GunMenu(); Inventory inv=Bukkit.createInventory(holder,27,"Wild West Guns & Ammo"); holder.inventory=inv;
        int i=0; for(Gun gun:Gun.values()) {inv.setItem(i,makeGun(gun,0)); inv.setItem(i+9,makeAmmo(gun,1)); i++;} p.openInventory(inv);
    }
    @EventHandler public void onMenuClick(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof GunMenu)) return; e.setCancelled(true);
        if(e.getClickedInventory()!=e.getView().getTopInventory() || !(e.getWhoClicked() instanceof Player p)) return;
        ItemStack selected=e.getCurrentItem(); Gun g=read(selected,gunKey,Material.STICK); boolean gun=g!=null;
        if(!gun) g=read(selected,ammoKey,Material.STONE_BUTTON); if(g==null) return;
        if(!p.hasPermission("brineland.guns.give")) {p.sendMessage("§eThis is a catalog. Craft the items using their recipes."); return;}
        ItemStack reward=gun?makeGun(g,0):makeAmmo(g,8);
        Map<Integer,ItemStack> excess=p.getInventory().addItem(reward); excess.values().forEach(i->p.getWorld().dropItemNaturally(p.getLocation(),i));
    }
    @EventHandler public void onMenuDrag(InventoryDragEvent e) {if(e.getView().getTopInventory().getHolder() instanceof GunMenu) e.setCancelled(true);}
    private void discoverRecipes(Player player) {
        for (Gun gun : Gun.values()) {
            player.discoverRecipe(new NamespacedKey(this,"gun_"+gun.model()));
            player.discoverRecipe(new NamespacedKey(this,"ammo_"+gun.model()));
        }
    }
    @EventHandler public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) { discoverRecipes(event.getPlayer()); }
    @EventHandler public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) { lastShot.remove(e.getPlayer().getUniqueId()); }
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args) {
        if(cmd.getName().equalsIgnoreCase("guns")) {if(sender instanceof Player p) openMenu(p); else sender.sendMessage("Players only."); return true;}
        if(!sender.hasPermission("brineland.guns.give")) {sender.sendMessage("No permission."); return true;}
        if(args.length<3 || args.length>4) return false;
        Player target=Bukkit.getPlayerExact(args[0]); if(target==null) {sender.sendMessage("Player not online."); return true;}
        Gun type; int amount=1; try {type=Gun.valueOf(args[2].toUpperCase(Locale.ROOT)); if(args.length==4) amount=Integer.parseInt(args[3]);} catch(IllegalArgumentException e) {sender.sendMessage("Invalid type or amount."); return true;}
        if(amount<1 || amount>64) {sender.sendMessage("Amount must be 1-64."); return true;}
        boolean isGun=args[1].equalsIgnoreCase("gun"), isAmmo=args[1].equalsIgnoreCase("ammo"); if(!isGun&&!isAmmo) return false;
        for(int i=0;i<(isGun?amount:1);i++) {ItemStack reward=isGun?makeGun(type,0):makeAmmo(type,amount);
            target.getInventory().addItem(reward).values().forEach(item->target.getWorld().dropItemNaturally(target.getLocation(),item));}
        sender.sendMessage("Gave "+amount+" "+type.label+" "+args[1]+" to "+target.getName()+"."); return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command cmd,String alias,String[] args) {
        if(!cmd.getName().equalsIgnoreCase("westgive") || !sender.hasPermission("brineland.guns.give")) return List.of();
        List<String> options = switch(args.length) {
            case 1 -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            case 2 -> List.of("gun","ammo");
            case 3 -> Arrays.stream(Gun.values()).map(g->g.name().toLowerCase(Locale.ROOT)).toList();
            default -> List.of();
        };
        String prefix=args[args.length-1].toLowerCase(Locale.ROOT); return options.stream().filter(s->s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
