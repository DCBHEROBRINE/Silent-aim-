package com.brineland.wildwest;
import net.milkbowl.vault.economy.*;
import org.bukkit.*;
import org.bukkit.plugin.ServicePriority;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.*;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import java.io.File;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
class BountiesMockTest {
    ServerMock server; WildWestPlugin plugin; Bounties bounties; Economy economy;
    @BeforeEach void setup() throws Exception {
        server=MockBukkit.mock();plugin=MockBukkit.load(WildWestPlugin.class);
        economy=mock(Economy.class);server.getServicesManager().register(Economy.class,economy,plugin,ServicePriority.Normal);
        when(economy.fractionalDigits()).thenReturn(2);
        when(economy.hasAccount(any(OfflinePlayer.class))).thenReturn(true);
        when(economy.has(any(OfflinePlayer.class),anyDouble())).thenReturn(true);
        when(economy.format(anyDouble())).thenAnswer(x->String.valueOf(x.getArgument(0)));
        bounties=new Bounties(plugin);
    }
    @AfterEach void teardown(){if(bounties!=null)bounties.shutdown();MockBukkit.unmock();}
    @Test void multiplePlayersFundOneBounty() throws Exception {
        PlayerMock alice=server.addPlayer(), bob=server.addPlayer(), target=server.addPlayer();
        when(economy.withdrawPlayer(any(OfflinePlayer.class),anyDouble())).thenAnswer(a->new EconomyResponse(a.getArgument(1),100,EconomyResponse.ResponseType.SUCCESS,null));
        assertTrue(bounties.onCommand(alice,plugin.getCommand("bounty"),"bounty",new String[]{"set",target.getName(),"12.00"}));
        assertTrue(bounties.onCommand(bob,plugin.getCommand("bounty"),"bounty",new String[]{"set",target.getName(),"8.50"}));
        verify(economy,times(2)).withdrawPlayer(any(OfflinePlayer.class),anyDouble());
        try(Connection db=DriverManager.getConnection("jdbc:sqlite:"+new File(plugin.getDataFolder(),"bounties.db")); Statement s=db.createStatement();ResultSet rs=s.executeQuery("SELECT SUM(cents),COUNT(*) FROM entries WHERE status='ACTIVE'")) {
            assertTrue(rs.next());assertEquals(2050,rs.getLong(1));assertEquals(2,rs.getInt(2));
        }
    }
    @Test void failedTransferRemainsPendingAndBlocksAnotherTransfer() {
        PlayerMock alice=server.addPlayer(),target=server.addPlayer();
        when(economy.withdrawPlayer(any(OfflinePlayer.class),anyDouble())).thenReturn(new EconomyResponse(0,0,EconomyResponse.ResponseType.FAILURE,"error"));
        bounties.onCommand(alice,plugin.getCommand("bounty"),"bounty",new String[]{"set",target.getName(),"2"});
        bounties.onCommand(alice,plugin.getCommand("bounty"),"bounty",new String[]{"set",target.getName(),"2"});
        verify(economy,times(1)).withdrawPlayer(any(OfflinePlayer.class),anyDouble());
    }
    @Test void claimPaysHunterOnlyOnce() throws Exception {
        PlayerMock sponsor=server.addPlayer(), target=server.addPlayer(), hunter=server.addPlayer();
        when(economy.withdrawPlayer(any(OfflinePlayer.class),anyDouble())).thenAnswer(a->new EconomyResponse(a.getArgument(1),100,EconomyResponse.ResponseType.SUCCESS,null));
        when(economy.depositPlayer(any(OfflinePlayer.class),anyDouble())).thenAnswer(a->new EconomyResponse(a.getArgument(1),100,EconomyResponse.ResponseType.SUCCESS,null));
        bounties.onCommand(sponsor,plugin.getCommand("bounty"),"bounty",new String[]{"set",target.getName(),"10"});
        org.bukkit.entity.Player victim=mock(org.bukkit.entity.Player.class);
        when(victim.getUniqueId()).thenReturn(target.getUniqueId());when(victim.getName()).thenReturn(target.getName());when(victim.getKiller()).thenReturn(hunter);
        var death=mock(org.bukkit.event.entity.PlayerDeathEvent.class);when(death.getEntity()).thenReturn(victim);
        bounties.onDeath(death);bounties.onDeath(death);
        verify(economy,times(1)).depositPlayer(hunter,10.0);
        try(Connection db=DriverManager.getConnection("jdbc:sqlite:"+new File(plugin.getDataFolder(),"bounties.db")); Statement st=db.createStatement();ResultSet rs=st.executeQuery("SELECT COUNT(*) FROM entries WHERE status='CLAIMED'")) {assertTrue(rs.next());assertEquals(1,rs.getInt(1));}
    }
}
