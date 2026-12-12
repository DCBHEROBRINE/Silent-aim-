package com.brineland.wildwest;

import org.bukkit.Bukkit;
import org.bukkit.World;
import java.util.List;

/** Gameplay scope only; does not create, load, or alter any worlds. */
final class WestWorlds {
    WestWorlds(WildWestPlugin plugin) { }
    boolean isWestWorld(World world) {
        List<World> loaded = Bukkit.getWorlds();
        return !loaded.isEmpty() && world.getEnvironment() == World.Environment.NORMAL
                && loaded.get(0).getUID().equals(world.getUID());
    }
}
