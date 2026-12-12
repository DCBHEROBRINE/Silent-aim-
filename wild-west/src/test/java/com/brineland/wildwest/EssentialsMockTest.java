package com.brineland.wildwest;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import static org.junit.jupiter.api.Assertions.*;
class EssentialsMockTest {
    ServerMock server; WildWestPlugin plugin;
    @BeforeEach void setup() {server=MockBukkit.mock(); plugin=MockBukkit.load(WildWestPlugin.class);}
    @AfterEach void teardown() {MockBukkit.unmock();}
    @Test void homesSaveAndDeleteOnDisk() {
        var p=server.addPlayer();
        assertTrue(server.dispatchCommand(p,"sethome ranch"));
        File file=new File(plugin.getDataFolder(),"essentials-data.yml");
        var cfg=YamlConfiguration.loadConfiguration(file);
        assertTrue(cfg.contains("players."+p.getUniqueId()+".homes.ranch"));
        assertTrue(server.dispatchCommand(p,"delhome ranch"));
        cfg=YamlConfiguration.loadConfiguration(file);
        assertFalse(cfg.contains("players."+p.getUniqueId()+".homes.ranch"));
    }
    @Test void playersCannotSetWarpByDefault() {
        PlayerMock p=server.addPlayer(); p.setOp(false);
        server.dispatchCommand(p,"setwarp test");
        var cfg=YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(),"essentials-data.yml"));
        assertFalse(cfg.contains("warps.test"));
    }
}
