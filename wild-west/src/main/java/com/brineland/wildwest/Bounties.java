package com.brineland.wildwest;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.*;
import java.util.logging.Level;

/** Vault is not transactional with SQLite: uncertain transfers are held for admin reconciliation. */
final class Bounties implements Listener,TabExecutor {
    private final WildWestPlugin plugin; private final BountyStore store;
    private static final class Menu implements InventoryHolder {Inventory inv; public Inventory getInventory(){return inv;}}
    Bounties(WildWestPlugin plugin) throws SQLException {
        this.plugin=plugin; store=new BountyStore("jdbc:sqlite:"+new java.io.File(plugin.getDataFolder(),"bounties.db").getAbsolutePath());
        Bukkit.getPluginManager().registerEvents(this,plugin);
        if(store.pending()) plugin.getLogger().severe("Bounty journal has unresolved Vault transfers. Bounties are paused; use /bounty audit.");
    }
    private Economy economy() {var reg=Bukkit.getServicesManager().getRegistration(Economy.class);return reg==null?null:reg.getProvider();}
    private boolean ready(CommandSender sender) throws SQLException {
        if(store.pending()) {sender.sendMessage("§cBounties are paused: an administrator must review the transaction journal.");return false;}
        if(economy()==null) {sender.sendMessage("§cNo Vault economy provider is available.");return false;} return true;
    }
    private OfflinePlayer findPlayer(String name) {
        Player online=Bukkit.getPlayerExact(name);if(online!=null)return online;
        for(OfflinePlayer p:Bukkit.getOfflinePlayers()) if(p.getName()!=null && p.getName().equalsIgnoreCase(name)) return p;
        return null;
    }
    private void error(CommandSender sender,Exception e) {plugin.getLogger().log(Level.SEVERE,"Bounty operation failed; review /bounty audit before resolving",e);sender.sendMessage("§cBounty operation failed; an administrator should check the server log.");}
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        try {
            if(args.length>0 && args[0].equalsIgnoreCase("audit")) {
                if(!sender.hasPermission("brineland.bounty.admin")) {sender.sendMessage("§cNo permission.");return true;}
                var pending=store.audit(); if(pending.isEmpty()) sender.sendMessage("§aNo pending transfers."); else {sender.sendMessage("§cVerify each Vault transfer in your economy logs before resolving:");pending.forEach(sender::sendMessage);} return true;
            }
            if(args.length==3 && args[0].equalsIgnoreCase("resolve")) {
                if(!sender.hasPermission("brineland.bounty.admin")) {sender.sendMessage("§cNo permission.");return true;}
                if(!args[2].equalsIgnoreCase("applied") && !args[2].equalsIgnoreCase("not-applied")) {sender.sendMessage("§cUse applied or not-applied only after checking economy logs.");return true;}
                boolean applied=args[2].equalsIgnoreCase("applied"),resolved=store.resolve(args[1],applied);
                plugin.getLogger().warning("Bounty journal resolution by "+sender.getName()+": "+args[1]+" "+args[2]+" resolved="+resolved);
                sender.sendMessage(resolved?"§aJournal resolved. Verify /bounty audit for other pending transfers.":"§cPending transaction not found.");return true;
            }
            if(!(sender instanceof Player player)) {sender.sendMessage("Players use /bounty; admins can use audit and resolve.");return true;}
            if(!player.hasPermission("brineland.bounty.use")) {player.sendMessage("§cNo permission.");return true;}
            if(args.length==0 || (args.length==1 && args[0].equalsIgnoreCase("list"))) {show(player);return true;}
            if(args.length!=3 || !args[0].equalsIgnoreCase("set")) {player.sendMessage("§e/bounty [list] | /bounty set <player> <amount>");return true;}
            if(!ready(player)) return true;
            OfflinePlayer target=findPlayer(args[1]); if(target==null) {player.sendMessage("§cPlayer not found; they must have joined this server.");return true;}
            if(target.getUniqueId().equals(player.getUniqueId())) {player.sendMessage("§cYou cannot bounty yourself.");return true;}
            long cents;
            try {BigDecimal value=new BigDecimal(args[2]);cents=value.movePointRight(2).longValueExact();} catch(ArithmeticException|NumberFormatException e) {player.sendMessage("§cEnter a valid amount with at most two decimal places.");return true;}
            long min=Math.max(1,plugin.getConfig().getLong("bounties.min-cents",100)),max=Math.max(min,plugin.getConfig().getLong("bounties.max-cents",10000000));
            if(cents<min || cents>max) {player.sendMessage("§cAmount outside the allowed range: "+min/100.0+"–"+max/100.0);return true;}
            Economy eco=economy(); int digits=eco.fractionalDigits();
            if((digits==0 && cents%100!=0) || (digits==1 && cents%10!=0)) {player.sendMessage("§cAmount has more decimal places than this economy supports.");return true;}
            if(!eco.hasAccount(player) || !eco.has(player,cents/100.0)) {player.sendMessage("§cYou do not have enough money.");return true;}
            String id=store.beginDebit(player.getUniqueId().toString(),target.getUniqueId().toString(),cents);
            EconomyResponse result=eco.withdrawPlayer(player,cents/100.0);
            if(result==null || !result.transactionSuccess() || Math.abs(result.amount-cents/100.0)>0.000001) {
                plugin.getLogger().severe("Bounty debit uncertain: "+id+"; check economy logs and /bounty audit");player.sendMessage("§cTransfer uncertain. An administrator must review it.");return true;
            }
            store.finishDebit(id,true);
            Bukkit.broadcastMessage("§6"+player.getName()+" added "+eco.format(cents/100.0)+" to the bounty on "+target.getName()+".");
        } catch(Exception e) {error(sender,e);} return true;
    }
    private void show(Player p) throws SQLException {
        Menu menu=new Menu();menu.inv=Bukkit.createInventory(menu,54,"Active Bounties");int slot=0;
        Economy eco=economy();
        for(var entry:store.totals().entrySet()) {
            OfflinePlayer target=Bukkit.getOfflinePlayer(UUID.fromString(entry.getKey()));ItemStack item=new ItemStack(Material.PAPER);ItemMeta m=item.getItemMeta();
            m.setDisplayName("§6"+(target.getName()==null?target.getUniqueId().toString():target.getName()));
            m.setLore(List.of("§7Bounty: §e"+(eco==null?String.format(Locale.ROOT,"%.2f",entry.getValue()/100.0):eco.format(entry.getValue()/100.0))));item.setItemMeta(m);menu.inv.setItem(slot++,item);
        }
        p.openInventory(menu.inv);
    }
    @EventHandler public void onClick(InventoryClickEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    @EventHandler public void onDrag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR) public void onDeath(PlayerDeathEvent e) {
        Player victim=e.getEntity(),killer=victim.getKiller(); if(killer==null || killer.equals(victim)) return;
        try {
            if(!ready(killer)) return;
            long hours=Math.max(1,Math.min(720,plugin.getConfig().getLong("bounties.pair-cooldown-hours",24)));
            if(store.inCooldown(victim.getUniqueId().toString(),killer.getUniqueId().toString(),System.currentTimeMillis()-hours*3600000L)) return;
            Economy eco=economy(); if(!eco.hasAccount(killer)) {killer.sendMessage("§cNo economy account; bounty remains active.");return;}
            BountyStore.Claim claim=store.beginClaim(victim.getUniqueId().toString(),killer.getUniqueId().toString());if(claim==null)return;
            EconomyResponse result=eco.depositPlayer(killer,claim.cents()/100.0);
            if(result==null || !result.transactionSuccess() || Math.abs(result.amount-claim.cents()/100.0)>0.000001) {
                plugin.getLogger().severe("Bounty payout uncertain: "+claim.id()+"; inspect economy logs and /bounty audit");killer.sendMessage("§cPayout is awaiting administrator review.");return;
            }
            store.finishClaim(claim.id(),true);
            Bukkit.broadcastMessage("§6"+killer.getName()+" claimed "+eco.format(claim.cents()/100.0)+" for "+victim.getName()+"!");
        } catch(Exception ex) {error(killer,ex);}
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
        List<String> options=switch(args.length){case 1->sender.hasPermission("brineland.bounty.admin")?List.of("list","set","audit","resolve"):List.of("list","set");case 2->args[0].equalsIgnoreCase("set")?Bukkit.getOnlinePlayers().stream().map(Player::getName).toList():List.of();case 3->args[0].equalsIgnoreCase("resolve")&&sender.hasPermission("brineland.bounty.admin")?List.of("applied","not-applied"):List.of();default->List.of();};
        String prefix=args[args.length-1].toLowerCase(Locale.ROOT);return options.stream().filter(s->s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
    void shutdown() {try{store.close();}catch(SQLException e){plugin.getLogger().log(Level.SEVERE,"Could not close bounty database",e);}}
}
