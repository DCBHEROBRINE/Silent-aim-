package com.brineland.wildwest;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.*;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class DailyQuestsTest {
    ServerMock server;WildWestPlugin plugin;DailyQuests quests;
    @BeforeEach void setup() throws Exception {server=MockBukkit.mock();server.addSimpleWorld("world");plugin=MockBukkit.load(WildWestPlugin.class);quests=new DailyQuests(plugin);}
    @AfterEach void teardown(){quests.shutdown();MockBukkit.unmock();}
    @Test void fiveQuestsPersistAndCanOnlyBeClaimedOnce() throws Exception {
        PlayerMock p=server.addPlayer();var q=DailyQuests.Quest.ZOMBIES;
        assertEquals(5,DailyQuests.Quest.values().length);
        for(int i=0;i<q.goal-1;i++) quests.advance(p.getUniqueId(),q);
        assertFalse(quests.claim(p,q));quests.advance(p.getUniqueId(),q);
        assertTrue(quests.claim(p,q));assertFalse(quests.claim(p,q));
        quests.shutdown();quests=new DailyQuests(plugin);
        assertEquals(q.goal,quests.progress(p.getUniqueId(),q));assertTrue(quests.claimed(p.getUniqueId(),q));
        assertTrue(p.getInventory().contains(Material.BREAD,12));
    }
    @Test void zombieKillsAdvanceBothMatchingQuests() throws Exception {
        PlayerMock p=server.addPlayer();Monster mob=mock(Monster.class);
        when(mob.getKiller()).thenReturn(p);when(mob.getType()).thenReturn(EntityType.ZOMBIE);
        when(mob.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        EntityDeathEvent e=mock(EntityDeathEvent.class);when(e.getEntity()).thenReturn(mob);
        quests.onDeath(e);
        assertEquals(1,quests.progress(p.getUniqueId(),DailyQuests.Quest.ZOMBIES));
        assertEquals(1,quests.progress(p.getUniqueId(),DailyQuests.Quest.HOSTILES));
        assertEquals(0,quests.progress(p.getUniqueId(),DailyQuests.Quest.SKELETONS));
    }
}
