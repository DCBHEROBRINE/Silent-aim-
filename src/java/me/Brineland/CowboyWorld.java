package me.brineland;

import org.bukkit.*;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.world.WorldInitEvent;
import org.bukkit.event.world.ChunkPopulateEvent;
import org.bukkit.generator.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.material.Directional;

import java.util.*;

/**
 * CowboyWorld – replaces the default world generator.
 *
 * Biomes: DESERT, SAVANNA, BADLANDS, WOODED_BADLANDS only.
 * Structures: TownCenter, Blacksmith, Church, Saloon, Jail, Bank + scattered cabins/fences.
 *
 * To use, add the generator to bukkit.yml:
 *   worlds:
 *     world:
 *       generator: Brineland:cowboy
 *
 * Also handles /generatecowboytown to manually spawn a cowboy town.
 */
public class CowboyWorld implements Listener {

    final Brineland pl;

    public CowboyWorld(Brineland pl) {
        this.pl = pl;
        Bukkit.getPluginManager().registerEvents(this, pl);
        PluginCommand pc = pl.getCommand("generatecowboytown");
        if (pc != null) { pc.setExecutor(this::cmdGenerate); }
    }

    // ── Biome provider ────────────────────────────────────────────────────────

    static final Biome[] COWBOY_BIOMES = {
        Biome.DESERT, Biome.SAVANNA, Biome.BADLANDS, Biome.WOODED_BADLANDS
    };

    public static class CowboyBiomeProvider extends BiomeProvider {
        final Random rng = new Random();
        // Simple voronoi-like biome assignment based on position
        @Override
        public Biome getBiome(WorldInfo wi, int x, int y, int z) {
            // Use noise-like hash to pick one of the 4 biomes
            long hash = (long)Math.floorDiv(x, 80) * 341873128712L ^ (long)Math.floorDiv(z, 80) * 132897987541L;
            hash = hash ^ (hash >>> 33);
            hash *= 0xff51afd7ed558ccdL;
            hash ^= (hash >>> 33);
            return COWBOY_BIOMES[(int) Math.abs(hash % COWBOY_BIOMES.length)];
        }

        @Override
        public List<Biome> getBiomes(WorldInfo wi) {
            return List.of(COWBOY_BIOMES);
        }
    }

    // ── Chunk generator ───────────────────────────────────────────────────────

    public static class CowboyGenerator extends ChunkGenerator {
        // Retain vanilla terrain, caves, structures and population while replacing biomes.
        @Override public boolean shouldGenerateNoise() { return true; }
        @Override public boolean shouldGenerateSurface() { return true; }
        @Override public boolean shouldGenerateCaves() { return true; }
        @Override public boolean shouldGenerateDecorations() { return true; }
        @Override public boolean shouldGenerateMobs() { return true; }
        @Override public boolean shouldGenerateStructures() { return true; }
        @Override
        public void generateNoise(WorldInfo wi, Random rnd, int cx, int cz, ChunkData data) {
            // No custom noise – use vanilla terrain shaped by biome provider
        }

        @Override
        public BiomeProvider getDefaultBiomeProvider(WorldInfo wi) {
            return new CowboyBiomeProvider();
        }
    }

    // ── Structure spawning helpers ─────────────────────────────────────────────

    static void fill(World w, int x1, int y, int z1, int x2, int z2, Material m) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                w.getBlockAt(x, y, z).setType(m);
    }

    static void walls(World w, int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                w.getBlockAt(x, y, z1).setType(m);
                w.getBlockAt(x, y, z2).setType(m);
            }
            for (int z = z1; z <= z2; z++) {
                w.getBlockAt(x1, y, z).setType(m);
                w.getBlockAt(x2, y, z).setType(m);
            }
        }
    }

    static int surfaceY(World w, int x, int z) {
        for (int y = 100; y > 40; y--)
            if (!w.getBlockAt(x, y, z).getType().isAir()) return y + 1;
        return 64;
    }

    // ── Individual structure builders ─────────────────────────────────────────

    /** Town square: a 20x20 dirt/sand plaza with a central well. */
    static void buildTownSquare(World w, int ox, int oy, int oz) {
        fill(w, ox-10, oy-1, oz-10, ox+10, oz+10, Material.SANDSTONE);
        // Well
        for (int y = oy; y <= oy+3; y++) {
            w.getBlockAt(ox-1, y, oz-1).setType(Material.OAK_LOG);
            w.getBlockAt(ox+1, y, oz-1).setType(Material.OAK_LOG);
            w.getBlockAt(ox-1, y, oz+1).setType(Material.OAK_LOG);
            w.getBlockAt(ox+1, y, oz+1).setType(Material.OAK_LOG);
        }
        fill(w, ox-1, oy, oz-1, ox+1, oz+1, Material.OAK_FENCE);
        w.getBlockAt(ox, oy, oz).setType(Material.WATER);
    }

    /** Saloon: large wooden building, 14×10 footprint, 6 tall. */
    static void buildSaloon(World w, int ox, int oy, int oz) {
        walls(w, ox, oy, oz, ox+14, oy+6, oz+10, Material.SPRUCE_PLANKS);
        fill(w, ox+1, oy, oz+1, ox+13, oz+9, Material.AIR); // hollow
        fill(w, ox, oy+6, oz, ox+14, oz+10, Material.SPRUCE_SLAB); // roof
        // door
        w.getBlockAt(ox+7, oy, oz).setType(Material.AIR);
        w.getBlockAt(ox+7, oy+1, oz).setType(Material.AIR);
        w.getBlockAt(ox+7, oy, oz).setType(Material.OAK_DOOR);
        // sign-ish – just a banner outside
        w.getBlockAt(ox+7, oy+3, oz-1).setType(Material.OAK_SIGN);
        // windows
        w.getBlockAt(ox+3, oy+2, oz).setType(Material.GLASS_PANE);
        w.getBlockAt(ox+11, oy+2, oz).setType(Material.GLASS_PANE);
        // interior: table (fence + slab)
        w.getBlockAt(ox+4, oy, oz+5).setType(Material.OAK_FENCE);
        w.getBlockAt(ox+4, oy+1, oz+5).setType(Material.OAK_PRESSURE_PLATE);
        w.getBlockAt(ox+9, oy, oz+5).setType(Material.OAK_FENCE);
        w.getBlockAt(ox+9, oy+1, oz+5).setType(Material.OAK_PRESSURE_PLATE);
        // bar counter
        fill(w, ox+1, oy+1, oz+8, ox+13, oz+8, Material.OAK_SLAB);
        // barrels
        for (int bx = ox+2; bx <= ox+12; bx+=3) w.getBlockAt(bx, oy, oz+9).setType(Material.BARREL);
    }

    /** Blacksmith: 10×8, with a forge. */
    static void buildBlacksmith(World w, int ox, int oy, int oz) {
        walls(w, ox, oy, oz, ox+10, oy+5, oz+8, Material.COBBLESTONE);
        fill(w, ox+1, oy, oz+1, ox+9, oz+7, Material.AIR);
        fill(w, ox, oy+5, oz, ox+10, oz+8, Material.STONE_BRICK_SLAB); // roof
        w.getBlockAt(ox+5, oy, oz).setType(Material.AIR);
        w.getBlockAt(ox+5, oy+1, oz).setType(Material.AIR);
        // forge
        w.getBlockAt(ox+5, oy, oz+6).setType(Material.BLAST_FURNACE);
        w.getBlockAt(ox+2, oy, oz+6).setType(Material.ANVIL);
        w.getBlockAt(ox+8, oy, oz+2).setType(Material.GRINDSTONE);
        // loot chest
        w.getBlockAt(ox+1, oy, oz+1).setType(Material.CHEST);
    }

    /** Church: 10×14, tall walls, cross on roof. */
    static void buildChurch(World w, int ox, int oy, int oz) {
        walls(w, ox, oy, oz, ox+10, oy+8, oz+14, Material.SANDSTONE);
        fill(w, ox+1, oy, oz+1, ox+9, oz+13, Material.AIR);
        fill(w, ox, oy+8, oz, ox+10, oz+14, Material.SANDSTONE_SLAB); // roof
        // steeple
        for (int y = oy+9; y <= oy+14; y++) w.getBlockAt(ox+5, y, oz+2).setType(Material.SANDSTONE);
        // cross
        w.getBlockAt(ox+4, oy+13, oz+2).setType(Material.SANDSTONE);
        w.getBlockAt(ox+6, oy+13, oz+2).setType(Material.SANDSTONE);
        // door
        w.getBlockAt(ox+5, oy, oz).setType(Material.AIR);
        w.getBlockAt(ox+5, oy+1, oz).setType(Material.AIR);
        // pews (stone slabs)
        for (int r = 2; r <= 10; r += 2) {
            w.getBlockAt(ox+2, oy, oz+r).setType(Material.STONE_SLAB);
            w.getBlockAt(ox+8, oy, oz+r).setType(Material.STONE_SLAB);
        }
    }

    /** Jail: 8×8 stone, iron bars on windows. */
    static void buildJail(World w, int ox, int oy, int oz) {
        walls(w, ox, oy, oz, ox+8, oy+5, oz+8, Material.STONE_BRICKS);
        fill(w, ox+1, oy, oz+1, ox+7, oz+7, Material.AIR);
        fill(w, ox, oy+5, oz, ox+8, oz+8, Material.STONE_BRICK_SLAB);
        // iron bars
        w.getBlockAt(ox+2, oy+2, oz).setType(Material.IRON_BARS);
        w.getBlockAt(ox+4, oy+2, oz).setType(Material.IRON_BARS);
        w.getBlockAt(ox+6, oy+2, oz).setType(Material.IRON_BARS);
        // cell door
        w.getBlockAt(ox+4, oy, oz+4).setType(Material.IRON_DOOR);
        // sheriff's desk
        w.getBlockAt(ox+2, oy, oz+6).setType(Material.BOOKSHELF);
        w.getBlockAt(ox+2, oy+1, oz+6).setType(Material.ITEM_FRAME);
        // chest
        w.getBlockAt(ox+6, oy, oz+6).setType(Material.CHEST);
    }

    /** Bank: 12×10, vault door (iron block). */
    static void buildBank(World w, int ox, int oy, int oz) {
        walls(w, ox, oy, oz, ox+12, oy+6, oz+10, Material.STONE_BRICKS);
        fill(w, ox+1, oy, oz+1, ox+11, oz+9, Material.AIR);
        fill(w, ox, oy+6, oz, ox+12, oz+10, Material.STONE_BRICK_SLAB);
        // vault door
        w.getBlockAt(ox+6, oy, oz).setType(Material.AIR);
        w.getBlockAt(ox+6, oy+1, oz).setType(Material.AIR);
        // vault back wall iron blocks
        fill(w, ox+3, oy, oz+9, ox+9, oz+9, Material.IRON_BLOCK);
        w.getBlockAt(ox+6, oy, oz+9).setType(Material.IRON_DOOR);
        // gold chests behind vault
        for (int bx = ox+4; bx <= ox+8; bx+=2) w.getBlockAt(bx, oy, oz+9).setType(Material.GOLD_BLOCK);
        // teller counters
        fill(w, ox+2, oy+1, oz+4, ox+10, oz+4, Material.OAK_SLAB);
    }

    /** Small cabin: 7×7, wood. */
    static void buildCabin(World w, int ox, int oy, int oz) {
        walls(w, ox, oy, oz, ox+7, oy+4, oz+7, Material.OAK_LOG);
        fill(w, ox+1, oy, oz+1, ox+6, oz+6, Material.AIR);
        fill(w, ox, oy+4, oz, ox+7, oz+7, Material.OAK_SLAB);
        w.getBlockAt(ox+3, oy, oz).setType(Material.AIR);
        w.getBlockAt(ox+3, oy+1, oz).setType(Material.AIR);
        // furnace & bed
        w.getBlockAt(ox+1, oy, oz+5).setType(Material.FURNACE);
        w.getBlockAt(ox+5, oy, oz+5).setType(Material.RED_BED);
    }

    // ── Full town generator ───────────────────────────────────────────────────

    public void generateTown(World w, int cx, int cz) {
        int y = surfaceY(w, cx, cz);
        // flatten area
        for (int x = cx-40; x <= cx+40; x++)
            for (int z = cz-40; z <= cz+40; z++) {
                int sy = surfaceY(w, x, z);
                for (int fy = sy-1; fy < y-1; fy++) w.getBlockAt(x, fy, z).setType(Material.SANDSTONE);
                for (int fy = y; fy <= sy+3; fy++) w.getBlockAt(x, fy, z).setType(Material.AIR);
                w.getBlockAt(x, y-1, z).setType(Material.SAND);
            }

        buildTownSquare(w, cx, y, cz);
        buildSaloon(w, cx-30, y, cz-5);
        buildBlacksmith(w, cx+18, y, cz-5);
        buildChurch(w, cx-5, y, cz+15);
        buildJail(w, cx+22, y, cz+15);
        buildBank(w, cx-20, y, cz+15);
        // cabins
        buildCabin(w, cx-30, y, cz+20);
        buildCabin(w, cx+28, y, cz-10);
        buildCabin(w, cx-28, y, cz-10);
        buildCabin(w, cx+15, y, cz+30);
        buildCabin(w, cx-15, y, cz+30);

        // fence perimeter road
        for (int x = cx-40; x <= cx+40; x++) {
            w.getBlockAt(x, y, cz-38).setType(Material.OAK_FENCE);
            w.getBlockAt(x, y, cz+38).setType(Material.OAK_FENCE);
        }
        for (int z = cz-38; z <= cz+38; z++) {
            w.getBlockAt(cx-40, y, z).setType(Material.OAK_FENCE);
            w.getBlockAt(cx+40, y, z).setType(Material.OAK_FENCE);
        }
        // dirt road cross
        for (int x = cx-40; x <= cx+40; x++) {
            w.getBlockAt(x, y-1, cz-1).setType(Material.COARSE_DIRT);
            w.getBlockAt(x, y-1, cz).setType(Material.COARSE_DIRT);
            w.getBlockAt(x, y-1, cz+1).setType(Material.COARSE_DIRT);
        }
        for (int z = cz-40; z <= cz+40; z++) {
            w.getBlockAt(cx-1, y-1, z).setType(Material.COARSE_DIRT);
            w.getBlockAt(cx, y-1, z).setType(Material.COARSE_DIRT);
            w.getBlockAt(cx+1, y-1, z).setType(Material.COARSE_DIRT);
        }
        // lanterns along road
        for (int x = cx-36; x <= cx+36; x += 8) {
            w.getBlockAt(x, y+1, cz+3).setType(Material.LANTERN);
            w.getBlockAt(x, y+1, cz-3).setType(Material.LANTERN);
        }
    }

    // ── Command ───────────────────────────────────────────────────────────────

    boolean cmdGenerate(CommandSender s, Command c, String lbl, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        if (!p.hasPermission("brineland.admin")) { p.sendMessage("§cNo permission."); return true; }
        if (a.length != 1 || !a[0].equalsIgnoreCase("confirm")) {
            p.sendMessage("§cWARNING: This replaces blocks across an 81×81 area. Back up your world first.");
            p.sendMessage("§eUse /generatecowboytown confirm to proceed at your location.");
            return true;
        }
        p.sendMessage("§aGenerating cowboy town at your location...");
        int cx = p.getLocation().getBlockX();
        int cz = p.getLocation().getBlockZ();
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
            Bukkit.getScheduler().runTask(pl, () -> {
                generateTown(p.getWorld(), cx, cz);
                p.sendMessage("§a✔ Cowboy town generated!");
            });
        });
        return true;
    }
}
