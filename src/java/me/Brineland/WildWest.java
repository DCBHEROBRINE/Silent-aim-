package me.brineland;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.Sign;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.sign.Side;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.HeightMap;
import org.bukkit.block.Biome;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Wild west world: only desert, savanna, badlands and wooded badlands, with big cowboy towns
 * (saloon, bank, jail/sheriff, church, blacksmith, store, hotel, stable, houses, water tower, graveyard).
 */
public class WildWest implements CommandExecutor, TabCompleter, Listener {

    // ------------------------------------------------------------ world generation
    /** Picks one of the four western biomes from smooth large-scale noise. */
    public static class Biomes extends BiomeProvider {
        static double hash(long seed, int x, int z) {
            long h = seed * 341873128712L + x * 132897987541L + z * 42317861L;
            h = (h ^ (h >>> 13)) * 1274126177L;
            h ^= (h >>> 16);
            return (h & 0xFFFFFF) / (double) 0x1000000;
        }

        static double noise(long seed, double x, double z) {
            int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
            double fx = x - ix, fz = z - iz;
            fx = fx * fx * (3 - 2 * fx);
            fz = fz * fz * (3 - 2 * fz);
            double a = hash(seed, ix, iz), b = hash(seed, ix + 1, iz), c = hash(seed, ix, iz + 1), d = hash(seed, ix + 1, iz + 1);
            return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fz;
        }

        @Override
        public Biome getBiome(WorldInfo info, int x, int y, int z) {
            double n = noise(info.getSeed(), x / 240.0, z / 240.0) * 0.75 + noise(info.getSeed() + 7, x / 90.0, z / 90.0) * 0.25;
            if (n < 0.38) return Biome.DESERT;
            if (n < 0.52) return Biome.SAVANNA;
            if (n < 0.72) return Biome.BADLANDS;
            return Biome.WOODED_BADLANDS;
        }

        @Override
        public List<Biome> getBiomes(WorldInfo info) {
            return List.of(Biome.DESERT, Biome.SAVANNA, Biome.BADLANDS, Biome.WOODED_BADLANDS);
        }
    }

    /** Vanilla terrain, but with the western biome provider. Use as generator for any world. */
    public static class Gen extends ChunkGenerator {
        @Override
        public BiomeProvider getDefaultBiomeProvider(WorldInfo info) {
            return new Biomes();
        }
    }

    // ------------------------------------------------------------ towns
    static final int REGION = 384; // one possible town per 384x384 blocks

    final JavaPlugin pl;
    final File file;
    final YamlConfiguration cfg;
    final Random rnd = new Random();
    final Set<String> building = new HashSet<>();
    final Deque<Runnable> jobs = new ArrayDeque<>();

    public WildWest(JavaPlugin pl) {
        this.pl = pl;
        pl.getDataFolder().mkdirs();
        file = new File(pl.getDataFolder(), "wildwest.yml");
        cfg = YamlConfiguration.loadConfiguration(file);
        cfg.addDefault("world-name", "wildwest");
        cfg.addDefault("create-world", true);
        cfg.addDefault("send-new-players", false);
        cfg.options().copyDefaults(true);
        try {
            cfg.save(file);
        } catch (IOException ignored) {
        }
        Bukkit.getPluginManager().registerEvents(this, pl);
        PluginCommand pc = pl.getCommand("wildwest");
        if (pc != null) {
            pc.setExecutor(this);
            pc.setTabCompleter(this);
        }
        Bukkit.getScheduler().runTask(pl, this::startup);
        Bukkit.getScheduler().runTaskTimer(pl, this::work, 1, 1);
        Bukkit.getScheduler().runTaskTimer(pl, this::scan, 100, 100);
    }

    void startup() {
        String name = cfg.getString("world-name", "wildwest");
        if (cfg.getBoolean("create-world", true) && Bukkit.getWorld(name) == null) {
            Bukkit.createWorld(new WorldCreator(name).generator(new Gen()).biomeProvider(new Biomes()));
        }
        for (World w : Bukkit.getWorlds()) if (western(w)) siteFor(w, 0, 0, true);
    }

    boolean western(World w) {
        return w.getGenerator() instanceof Gen || w.getBiomeProvider() instanceof Biomes;
    }

    /** Town centre for a region, or null if that region has no town. */
    int[] siteOf(World w, int rx, int rz) {
        Random r = new Random(w.getSeed() * 31 + rx * 7919L + rz * 104729L);
        if (rx == 0 && rz == 0) return new int[]{r.nextInt(60) - 30, r.nextInt(60) - 30};
        if (r.nextInt(100) >= 55) return null;
        return new int[]{rx * REGION + 90 + r.nextInt(REGION - 180), rz * REGION + 90 + r.nextInt(REGION - 180)};
    }

    void siteFor(World w, int rx, int rz, boolean spawn) {
        String key = w.getName() + ":" + rx + ":" + rz;
        if (cfg.getBoolean("built." + key) || building.contains(key)) return;
        int[] c = siteOf(w, rx, rz);
        if (c == null) {
            cfg.set("built." + key, true);
            return;
        }
        buildTown(w, c[0], c[1], key, spawn);
    }

    void scan() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            World w = p.getWorld();
            if (!western(w)) continue;
            int rx = Math.floorDiv(p.getLocation().getBlockX(), REGION), rz = Math.floorDiv(p.getLocation().getBlockZ(), REGION);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    int[] c = siteOf(w, rx + dx, rz + dz);
                    if (c == null) continue;
                    double d = Math.hypot(c[0] - p.getLocation().getX(), c[1] - p.getLocation().getZ());
                    if (d < 170) siteFor(w, rx + dx, rz + dz, false);
                }
        }
    }

    void work() {
        long end = System.nanoTime() + 18_000_000L;
        while (!jobs.isEmpty() && System.nanoTime() < end) jobs.poll().run();
    }

    void saveCfg() {
        try {
            cfg.save(file);
        } catch (IOException ignored) {
        }
    }

    // ------------------------------------------------------------ building a town
    void buildTown(World w, int cx, int cz, String key, boolean spawn) {
        building.add(key);
        List<CompletableFuture<?>> fs = new ArrayList<>();
        for (int x = (cx - 80) >> 4; x <= (cx + 80) >> 4; x++)
            for (int z = (cz - 64) >> 4; z <= (cz + 64) >> 4; z++) fs.add(w.getChunkAtAsync(x, z));
        CompletableFuture.allOf(fs.toArray(new CompletableFuture[0])).thenRun(() -> Bukkit.getScheduler().runTask(pl, () -> {
            int[] hs = new int[9];
            int i = 0, water = 0;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    int y = w.getHighestBlockYAt(cx + dx * 40, cz + dz * 40, HeightMap.OCEAN_FLOOR);
                    if (w.getHighestBlockYAt(cx + dx * 40, cz + dz * 40, HeightMap.WORLD_SURFACE) > y + 1) water++;
                    hs[i++] = y;
                }
            java.util.Arrays.sort(hs);
            int base = Math.max(w.getSeaLevel() + 1, hs[4]);
            if (water > 4 && !spawn) { // town would be in a lake or ocean
                cfg.set("built." + key, true);
                saveCfg();
                building.remove(key);
                return;
            }
            queue(w, cx, cz, base, key, spawn);
        }));
    }

    void queue(World w, int cx, int cz, int base, String key, boolean spawn) {
        // 1) flatten the ground (one job per row)
        for (int z = cz - 52; z <= cz + 52; z++) {
            final int zz = z;
            jobs.add(() -> {
                for (int x = cx - 64; x <= cx + 64; x++) flatten(w, x, zz, base, cx, cz);
            });
        }
        // 2) streets + buildings
        jobs.add(() -> streets(w, cx, cz, base));
        Town t = new Town(w, base, rnd.nextLong());
        // north side of the main street (front faces south), west then east of the cross street
        int fn = cz - 6, fs = cz + 6;
        jobs.add(() -> t.saloon(cx - 58, fn - 13, 18, 14));
        jobs.add(() -> t.hotel(cx - 37, fn - 13, 18, 14));
        jobs.add(() -> t.house(cx - 16, fn - 8, 10, 9, 0));
        jobs.add(() -> t.bank(cx + 6, fn - 12, 16, 13));
        jobs.add(() -> t.store(cx + 25, fn - 10, 14, 11));
        jobs.add(() -> t.house(cx + 42, fn - 8, 10, 9, 1));
        // south side (front faces north)
        jobs.add(() -> t.jail(cx - 58, fs, 18, 14));
        jobs.add(() -> t.blacksmith(cx - 37, fs, 14, 12));
        jobs.add(() -> t.house(cx - 20, fs, 10, 9, 2));
        jobs.add(() -> t.church(cx + 6, fs, 14, 22));
        jobs.add(() -> t.stable(cx + 24, fs, 16, 12));
        jobs.add(() -> t.house(cx + 43, fs, 10, 9, 3));
        // along the cross street
        for (int k = 0; k < 4; k++) {
            final int kk = k;
            jobs.add(() -> {
                t.house(cx - 14, cz - 33 - kk * 11 + (kk > 1 ? 0 : 0), 9, 9, kk);
                t.house(cx + 6, cz - 33 - kk * 11, 9, 9, kk + 1);
                t.house(cx - 14, cz + 26 + kk * 11, 9, 9, kk + 2);
                t.house(cx + 6, cz + 26 + kk * 11, 9, 9, kk + 3);
            });
        }
        jobs.add(() -> t.well(cx, cz));
        jobs.add(() -> t.tower(cx + 52, cz + 38));
        jobs.add(() -> t.graveyard(cx + 30, cz - 46));
        jobs.add(() -> t.hitching(cx, cz));
        jobs.add(() -> {
            if (spawn) {
                w.setSpawnLocation(cx, base + 1, cz);
            }
            cfg.set("built." + key, true);
            List<String> towns = cfg.getStringList("towns." + w.getName());
            towns.add(cx + "," + base + "," + cz);
            cfg.set("towns." + w.getName(), towns);
            saveCfg();
            building.remove(key);
            pl.getLogger().info("Built cowboy town at " + w.getName() + " " + cx + " " + base + " " + cz);
        });
    }

    void flatten(World w, int x, int z, int base, int cx, int cz) {
        int edge = Math.max(Math.abs(x - cx) - 56, Math.abs(z - cz) - 46); // >0 = blend zone
        int h = w.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
        int target = base;
        if (edge > 0) {
            if (edge > 8) return;
            target = (int) Math.round(base + (h - base) * (edge / 8.0));
        }
        for (int y = Math.max(h, target) + 7; y > target; y--) {
            Block b = w.getBlockAt(x, y, z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
        }
        for (int y = h; y <= target; y++) {
            Block b = w.getBlockAt(x, y, z);
            if (b.getType().isAir() || b.isLiquid()) b.setType(Material.SANDSTONE, false);
        }
        w.getBlockAt(x, target, z).setType(Material.SAND, false);
        for (int y = target - 1; y > target - 4; y--) {
            Block b = w.getBlockAt(x, y, z);
            if (b.getType() == Material.GRASS_BLOCK || b.getType() == Material.DIRT || b.isLiquid()) b.setType(Material.SANDSTONE, false);
        }
    }

    void streets(World w, int cx, int cz, int base) {
        Random r = new Random(cx * 31L + cz);
        for (int x = cx - 62; x <= cx + 62; x++)
            for (int z = cz - 3; z <= cz + 3; z++) street(w, x, base, z, r);
        for (int z = cz - 50; z <= cz + 50; z++)
            for (int x = cx - 2; x <= cx + 2; x++) street(w, x, base, z, r);
        for (int x = cx - 62; x <= cx + 62; x++) { // boardwalks
            w.getBlockAt(x, base, cz - 4).setType(Material.SPRUCE_PLANKS, false);
            w.getBlockAt(x, base, cz - 5).setType(Material.SPRUCE_PLANKS, false);
            w.getBlockAt(x, base, cz + 4).setType(Material.SPRUCE_PLANKS, false);
            w.getBlockAt(x, base, cz + 5).setType(Material.SPRUCE_PLANKS, false);
        }
    }

    void street(World w, int x, int y, int z, Random r) {
        int k = r.nextInt(10);
        w.getBlockAt(x, y, z).setType(k < 6 ? Material.DIRT_PATH : k < 9 ? Material.COARSE_DIRT : Material.PACKED_MUD, false);
    }

    // ------------------------------------------------------------ the buildings
    static class Town {
        final World w;
        final int y; // street level (surface block)
        final Random r;

        Town(World w, int y, long seed) {
            this.w = w;
            this.y = y;
            this.r = new Random(seed);
        }

        void set(int x, int dy, int z, Material m) {
            w.getBlockAt(x, y + dy, z).setType(m, false);
        }

        void set(int x, int dy, int z, BlockData d) {
            w.getBlockAt(x, y + dy, z).setBlockData(d, false);
        }

        void fill(int x0, int dy0, int z0, int x1, int dy1, int z1, Material m) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
                for (int dy = Math.min(dy0, dy1); dy <= Math.max(dy0, dy1); dy++)
                    for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, dy, z, m);
        }

        /** floor + walls + flat roof, hollow inside. */
        void shell(int x, int z, int wd, int dp, int h, Material wall, Material floor, Material roof) {
            fill(x, 0, z, x + wd - 1, 0, z + dp - 1, floor);
            fill(x, 1, z, x + wd - 1, h, z + dp - 1, wall);
            fill(x + 1, 1, z + 1, x + wd - 2, h, z + dp - 2, Material.AIR);
            fill(x, h + 1, z, x + wd - 1, h + 1, z + dp - 1, roof);
        }

        void door(int x, int z, BlockFace f, Material m) {
            for (int i = 0; i < 2; i++) {
                Door d = (Door) m.createBlockData();
                d.setFacing(f);
                d.setHalf(i == 0 ? Bisected.Half.BOTTOM : Bisected.Half.TOP);
                set(x, 1 + i, z, d);
            }
        }

        void sign(int x, int dy, int z, BlockFace f, String... lines) {
            Material m = Material.OAK_WALL_SIGN;
            Directional d = (Directional) m.createBlockData();
            d.setFacing(f);
            set(x, dy, z, d);
            Block b = w.getBlockAt(x, y + dy, z);
            if (b.getState() instanceof Sign s) {
                for (int i = 0; i < Math.min(4, lines.length); i++) s.getSide(Side.FRONT).setLine(i, lines[i]);
                s.update();
            }
        }

        void windows(int x0, int z0, int x1, int z1, int dy, int step) {
            for (int x = x0; x <= x1; x += step) {
                set(x, dy, z0, Material.GLASS_PANE);
                set(x, dy, z1, Material.GLASS_PANE);
            }
        }

        void chest(int x, int dy, int z, BlockFace f, ItemStack... items) {
            Directional d = (Directional) Material.CHEST.createBlockData();
            d.setFacing(f);
            set(x, dy, z, d);
            if (w.getBlockAt(x, y + dy, z).getState() instanceof Container c)
                for (ItemStack it : items) if (it != null) c.getInventory().addItem(it);
        }

        Guns guns() {
            return ((Brineland) Bukkit.getPluginManager().getPlugin("Brineland")).guns;
        }

        ItemStack gun(String id) {
            return guns() == null ? null : guns().makeGun(id);
        }

        ItemStack ammo(String id, int n) {
            return guns() == null ? null : guns().makeAmmo(id, n);
        }

        /** porch roof with posts along the front edge. fz = z of the front wall, dir = +1/-1 towards the street. */
        void porch(int x0, int x1, int fz, int dir) {
            for (int x = x0; x <= x1; x++) set(x, 3, fz + dir * 2, Material.SPRUCE_SLAB);
            for (int x = x0; x <= x1; x += 4) {
                set(x, 1, fz + dir * 2, Material.SPRUCE_FENCE);
                set(x, 2, fz + dir * 2, Material.SPRUCE_FENCE);
            }
        }

        BlockFace toStreet(int z, int cz) {
            return BlockFace.SOUTH;
        }

        // ---- saloon (north side, front faces south)
        void saloon(int x, int z, int wd, int dp) {
            shell(x, z, wd, dp, 8, Material.DARK_OAK_PLANKS, Material.SPRUCE_PLANKS, Material.DARK_OAK_SLAB);
            fill(x, 9, z + dp - 1, x + wd - 1, 10, z + dp - 1, Material.DARK_OAK_PLANKS); // false front
            fill(x + 1, 4, z + 1, x + wd - 2, 4, z + dp - 2, Material.SPRUCE_PLANKS); // upper floor
            fill(x + 1, 4, z + 1, x + 3, 4, z + 3, Material.AIR); // stairwell
            for (int i = 1; i <= 3; i++) set(x + 1, i, z + 1, Material.OAK_PLANKS);
            set(x + 1, 4, z + 1, Material.LADDER);
            door(x + wd / 2, z + dp - 1, BlockFace.SOUTH, Material.SPRUCE_DOOR);
            windows(x + 2, z + dp - 1, x + wd - 3, z + dp - 1, 2, 4);
            windows(x + 2, z, x + wd - 3, z, 2, 3);
            windows(x + 2, z + dp - 1, x + wd - 3, z + dp - 1, 6, 3);
            sign(x + wd / 2, 8, z + dp, BlockFace.SOUTH, "", "SALOON", "Whiskey & Cards", "");
            porch(x + 1, x + wd - 2, z + dp - 1, 1);
            for (int i = 3; i < wd - 3; i++) set(x + i, 1, z + 3, Material.BARREL); // the bar
            for (int i = 3; i < wd - 3; i++) set(x + i, 2, z + 3, Material.DARK_OAK_SLAB);
            for (int i = 3; i < wd - 3; i++) set(x + i, 3, z + 2, Material.AIR);
            for (int t = 0; t < 4; t++) { // tables
                int tx = x + 4 + t * 3, tz = z + dp - 5;
                set(tx, 1, tz, Material.OAK_FENCE);
                set(tx, 2, tz, Material.OAK_PRESSURE_PLATE);
            }
            set(x + wd - 3, 1, z + 1, Material.NOTE_BLOCK); // piano
            set(x + wd - 4, 1, z + 1, Material.NOTE_BLOCK);
            for (int i = 0; i < 4; i++) set(x + 3 + i * 3, 5, z + 2, Material.RED_BED);
            chest(x + 2, 1, z + 1, BlockFace.SOUTH, ammo("revolver", 24), ammo("shell", 8), new ItemStack(Material.BREAD, 6));
            set(x + wd / 2, 7, z + dp / 2, Material.LANTERN);
        }

        // ---- hotel
        void hotel(int x, int z, int wd, int dp) {
            shell(x, z, wd, dp, 8, Material.OAK_PLANKS, Material.OAK_PLANKS, Material.SPRUCE_SLAB);
            fill(x + 1, 4, z + 1, x + wd - 2, 4, z + dp - 2, Material.OAK_PLANKS);
            door(x + wd / 2, z + dp - 1, BlockFace.SOUTH, Material.OAK_DOOR);
            windows(x + 2, z + dp - 1, x + wd - 3, z + dp - 1, 2, 3);
            windows(x + 2, z + dp - 1, x + wd - 3, z + dp - 1, 6, 3);
            sign(x + wd / 2, 4, z + dp, BlockFace.SOUTH, "", "HOTEL", "Beds 2 gold", "");
            porch(x + 1, x + wd - 2, z + dp - 1, 1);
            for (int i = 0; i < 4; i++) {
                set(x + 3 + i * 3, 1, z + 2, Material.WHITE_BED);
                set(x + 3 + i * 3, 5, z + 2, Material.RED_BED);
            }
            fill(x + 1, 4, z + 1, x + 2, 4, z + 2, Material.AIR);
            set(x + 1, 4, z + 1, Material.LADDER);
            for (int i = 1; i <= 3; i++) set(x + 1, i, z + 1, Material.OAK_PLANKS);
        }

        // ---- bank (stone, vault with loot)
        void bank(int x, int z, int wd, int dp) {
            shell(x, z, wd, dp, 7, Material.SMOOTH_SANDSTONE, Material.STONE_BRICKS, Material.STONE_BRICK_SLAB);
            fill(x, 8, z + dp - 1, x + wd - 1, 9, z + dp - 1, Material.SMOOTH_SANDSTONE);
            for (int i = 1; i < wd; i += 4) fill(x + i, 1, z + dp, x + i, 6, z + dp, Material.QUARTZ_PILLAR);
            door(x + wd / 2, z + dp - 1, BlockFace.SOUTH, Material.IRON_DOOR);
            windows(x + 2, z + dp - 1, x + wd - 3, z + dp - 1, 3, 3);
            sign(x + wd / 2 + 2, 6, z + dp - 1 + 1, BlockFace.SOUTH, "", "BANK", "Brineland Trust", "");
            // teller window and vault
            for (int i = 3; i < wd - 3; i++) set(x + i, 1, z + dp - 6, Material.SMOOTH_QUARTZ_SLAB);
            for (int i = 3; i < wd - 3; i++) set(x + i, 2, z + dp - 6, Material.IRON_BARS);
            fill(x + 2, 1, z + 1, x + wd - 3, 4, z + 4, Material.IRON_BLOCK);
            fill(x + 3, 1, z + 2, x + wd - 4, 3, z + 3, Material.AIR);
            fill(x + 4, 1, z + 5, x + 6, 3, z + 5, Material.IRON_BARS);
            set(x + 5, 1, z + 5, Material.AIR);
            set(x + 5, 2, z + 5, Material.AIR);
            fill(x + 3, 1, z + 2, x + 3, 1, z + 2, Material.GOLD_BLOCK);
            set(x + 3, 1, z + 3, Material.GOLD_BLOCK);
            chest(x + 4, 1, z + 2, BlockFace.SOUTH, new ItemStack(Material.GOLD_INGOT, 24), new ItemStack(Material.EMERALD, 8),
                    ammo("sniper", 10), ammo("rifle", 30));
            chest(x + wd - 5, 1, z + 2, BlockFace.SOUTH, new ItemStack(Material.GOLD_INGOT, 16), gun("revolver"), ammo("revolver", 24));
            set(x + wd / 2, 5, z + dp - 3, Material.LANTERN);
        }

        // ---- sheriff office and jail (south side, front faces north)
        void jail(int x, int z, int wd, int dp) {
            shell(x, z, wd, dp, 6, Material.STONE_BRICKS, Material.STONE_BRICKS, Material.STONE_BRICK_SLAB);
            fill(x, 7, z, x + wd - 1, 8, z, Material.STONE_BRICKS);
            door(x + wd / 2, z, BlockFace.NORTH, Material.SPRUCE_DOOR);
            windows(x + 2, z, x + wd - 3, z, 3, 4);
            sign(x + wd / 2 + 2, 3, z - 1, BlockFace.NORTH, "", "SHERIFF", "& JAIL", "");
            porch(x + 1, x + wd - 2, z, -1);
            // office desk
            for (int i = 2; i < 6; i++) set(x + i, 1, z + 3, Material.SPRUCE_PLANKS);
            set(x + 3, 2, z + 3, Material.LANTERN);
            // four cells
            for (int c = 0; c < 4; c++) {
                int cx = x + 2 + c * 4;
                fill(cx, 1, z + dp - 5, cx + 3, 3, z + dp - 2, Material.AIR);
                fill(cx, 1, z + dp - 5, cx, 3, z + dp - 2, Material.IRON_BARS);
                fill(cx, 1, z + dp - 5, cx + 3, 3, z + dp - 5, Material.IRON_BARS);
                set(cx + 2, 1, z + dp - 3, Material.GRAY_BED);
            }
            fill(x + 1, 1, z + dp - 5, x + wd - 2, 3, z + dp - 5, Material.IRON_BARS);
            for (int c = 0; c < 4; c++) {
                set(x + 2 + c * 4 + 1, 1, z + dp - 5, Material.IRON_DOOR.createBlockData());
            }
            chest(x + wd - 3, 1, z + 2, BlockFace.NORTH, gun("revolver"), ammo("revolver", 30), ammo("shell", 12), gun("shotgun"));
        }

        // ---- blacksmith: open forge shed
        void blacksmith(int x, int z, int wd, int dp) {
            fill(x, 0, z, x + wd - 1, 0, z + dp - 1, Material.STONE_BRICKS);
            fill(x, 1, z + dp - 1, x + wd - 1, 5, z + dp - 1, Material.COBBLESTONE);
            for (int i = 0; i < wd; i += 4) fill(x + i, 1, z, x + i, 4, z, Material.SPRUCE_LOG);
            for (int i = 0; i < wd; i++) set(x + i, 5, z, Material.SPRUCE_SLAB);
            fill(x, 5, z + 1, x + wd - 1, 5, z + dp - 1, Material.SPRUCE_SLAB);
            sign(x + wd / 2, 4, z - 1, BlockFace.NORTH, "", "BLACKSMITH", "", "");
            set(x + 2, 1, z + dp - 2, Material.BLAST_FURNACE);
            set(x + 4, 1, z + dp - 2, Material.FURNACE);
            set(x + 6, 1, z + dp - 2, Material.SMITHING_TABLE);
            set(x + 3, 1, z + 4, Material.ANVIL);
            set(x + 8, 1, z + 4, Material.GRINDSTONE);
            set(x + 10, 1, z + dp - 2, Material.LAVA_CAULDRON);
            set(x + wd - 2, 1, z + 3, Material.WATER_CAULDRON);
            fill(x + 2, 5, z + dp - 2, x + 2, 9, z + dp - 2, Material.COBBLESTONE); // chimney
            set(x + 2, 10, z + dp - 2, Material.CAMPFIRE);
            chest(x + wd - 3, 1, z + dp - 2, BlockFace.NORTH, new ItemStack(Material.IRON_INGOT, 16), new ItemStack(Material.COAL, 16),
                    ammo("smg", 20));
        }

        // ---- general store
        void store(int x, int z, int wd, int dp) {
            shell(x, z, wd, dp, 5, Material.OAK_PLANKS, Material.SPRUCE_PLANKS, Material.OAK_SLAB);
            fill(x, 6, z + dp - 1, x + wd - 1, 6, z + dp - 1, Material.OAK_PLANKS);
            door(x + wd / 2, z + dp - 1, BlockFace.SOUTH, Material.OAK_DOOR);
            windows(x + 2, z + dp - 1, x + wd - 3, z + dp - 1, 2, 3);
            sign(x + wd / 2 + 2, 4, z + dp, BlockFace.SOUTH, "", "GENERAL", "STORE", "");
            porch(x + 1, x + wd - 2, z + dp - 1, 1);
            for (int i = 2; i < wd - 2; i++) set(x + i, 1, z + 2, Material.BARREL);
            for (int i = 2; i < wd - 2; i += 2) set(x + i, 2, z + 1, Material.BOOKSHELF);
            chest(x + 2, 1, z + 4, BlockFace.SOUTH, new ItemStack(Material.BREAD, 12), new ItemStack(Material.COOKED_BEEF, 8),
                    ammo("revolver", 16), ammo("smg", 16), ammo("assault", 16));
        }

        // ---- church
        void church(int x, int z, int wd, int dp) {
            shell(x, z, wd, dp, 7, Material.WHITE_CONCRETE, Material.SMOOTH_QUARTZ, Material.QUARTZ_SLAB);
            door(x + wd / 2, z, BlockFace.NORTH, Material.OAK_DOOR);
            for (int zz = z + 4; zz < z + dp - 3; zz += 4) {
                set(x, 3, zz, Material.GLASS_PANE);
                set(x + wd - 1, 3, zz, Material.GLASS_PANE);
                set(x, 4, zz, Material.GLASS_PANE);
                set(x + wd - 1, 4, zz, Material.GLASS_PANE);
            }
            for (int zz = z + 3; zz < z + dp - 6; zz += 2) { // pews
                for (int xx = x + 2; xx <= x + 4; xx++) set(xx, 1, zz, Material.SPRUCE_TRAPDOOR);
                for (int xx = x + wd - 5; xx <= x + wd - 3; xx++) set(xx, 1, zz, Material.SPRUCE_TRAPDOOR);
            }
            fill(x + wd / 2 - 1, 1, z + dp - 3, x + wd / 2 + 1, 1, z + dp - 3, Material.QUARTZ_BLOCK); // altar
            fill(x + wd / 2, 2, z + dp - 2, x + wd / 2, 5, z + dp - 2, Material.OAK_FENCE); // cross
            set(x + wd / 2 - 1, 4, z + dp - 2, Material.OAK_FENCE);
            set(x + wd / 2 + 1, 4, z + dp - 2, Material.OAK_FENCE);
            // bell tower at the front
            fill(x + wd / 2 - 2, 8, z, x + wd / 2 + 2, 14, z + 4, Material.WHITE_CONCRETE);
            fill(x + wd / 2 - 1, 8, z + 1, x + wd / 2 + 1, 13, z + 3, Material.AIR);
            fill(x + wd / 2 - 2, 15, z, x + wd / 2 + 2, 15, z + 4, Material.QUARTZ_SLAB);
            set(x + wd / 2, 12, z + 2, Material.BELL);
            set(x + wd / 2, 16, z + 2, Material.OAK_FENCE);
            set(x + wd / 2, 17, z + 2, Material.OAK_FENCE);
            set(x + wd / 2, 14, z + 2, Material.AIR);
            fill(x + wd / 2 - 1, 8, z + 1, x + wd / 2 - 1, 8, z + 1, Material.AIR);
            sign(x + wd / 2 + 2, 3, z - 1, BlockFace.NORTH, "", "CHURCH", "All welcome", "");
            chest(x + 2, 1, z + dp - 2, BlockFace.NORTH, new ItemStack(Material.BREAD, 8), new ItemStack(Material.GOLDEN_APPLE, 1));
        }

        // ---- stable with horses
        void stable(int x, int z, int wd, int dp) {
            fill(x, 0, z, x + wd - 1, 0, z + dp - 1, Material.COARSE_DIRT);
            fill(x, 1, z + dp - 1, x + wd - 1, 4, z + dp - 1, Material.SPRUCE_PLANKS);
            fill(x, 1, z, x, 4, z + dp - 1, Material.SPRUCE_PLANKS);
            fill(x + wd - 1, 1, z, x + wd - 1, 4, z + dp - 1, Material.SPRUCE_PLANKS);
            fill(x, 5, z, x + wd - 1, 5, z + dp - 1, Material.SPRUCE_SLAB);
            for (int i = 0; i < wd; i++) set(x + i, 1, z, Material.SPRUCE_FENCE);
            set(x + wd / 2, 1, z, Material.AIR);
            for (int i = 2; i < wd - 2; i += 4) {
                fill(x + i, 1, z + 4, x + i, 1, z + dp - 2, Material.SPRUCE_FENCE);
                set(x + i + 2, 1, z + dp - 2, Material.HAY_BLOCK);
                w.spawnEntity(new Location(w, x + i + 1.5, y + 1, z + 6.5), EntityType.HORSE);
            }
            set(x + wd - 2, 1, z + 2, Material.WATER_CAULDRON);
            sign(x + wd / 2 + 1, 4, z - 1, BlockFace.NORTH, "", "STABLE", "", "");
        }

        // ---- houses, four looks
        void house(int x, int z, int wd, int dp, int style) {
            style = Math.floorMod(style, 4);
            Material[] wall = {Material.OAK_PLANKS, Material.SPRUCE_PLANKS, Material.SMOOTH_SANDSTONE, Material.RED_TERRACOTTA};
            Material[] roof = {Material.OAK_SLAB, Material.SPRUCE_SLAB, Material.SANDSTONE_SLAB, Material.BRICK_SLAB};
            shell(x, z, wd, dp, 4, wall[style], Material.SPRUCE_PLANKS, roof[style]);
            door(x + wd / 2, z, BlockFace.NORTH, Material.OAK_DOOR);
            door(x + wd / 2, z + dp - 1, BlockFace.SOUTH, Material.OAK_DOOR);
            windows(x + 2, z, x + wd - 3, z, 2, 3);
            windows(x + 2, z + dp - 1, x + wd - 3, z + dp - 1, 2, 3);
            set(x + 1, 1, z + 1, Material.RED_BED);
            set(x + wd - 2, 1, z + dp - 2, Material.CRAFTING_TABLE);
            set(x + wd - 2, 1, z + 1, Material.BARREL);
            set(x + wd / 2, 4, z + dp / 2, Material.LANTERN);
            fill(x, 5, z, x + wd - 1, 5, z, wall[style]); // parapet = western false front
        }

        void well(int cx, int cz) {
            fill(cx - 2, 0, cz - 2, cx + 2, 0, cz + 2, Material.STONE_BRICKS);
            fill(cx - 1, 1, cz - 1, cx + 1, 1, cz + 1, Material.STONE_BRICKS);
            set(cx, 1, cz, Material.WATER);
            for (int dx = -1; dx <= 1; dx += 2)
                for (int dz = -1; dz <= 1; dz += 2) fill(cx + dx, 2, cz + dz, cx + dx, 4, cz + dz, Material.SPRUCE_FENCE);
            fill(cx - 2, 5, cz - 2, cx + 2, 5, cz + 2, Material.SPRUCE_SLAB);
        }

        void tower(int cx, int cz) {
            for (int dx = -2; dx <= 2; dx += 4)
                for (int dz = -2; dz <= 2; dz += 4) fill(cx + dx, 1, cz + dz, cx + dx, 14, cz + dz, Material.SPRUCE_LOG);
            fill(cx - 3, 15, cz - 3, cx + 3, 15, cz + 3, Material.SPRUCE_PLANKS);
            fill(cx - 2, 16, cz - 2, cx + 2, 20, cz + 2, Material.BARREL);
            fill(cx - 1, 16, cz - 1, cx + 1, 19, cz + 1, Material.WATER);
            fill(cx - 3, 21, cz - 3, cx + 3, 21, cz + 3, Material.SPRUCE_SLAB);
            fill(cx + 3, 1, cz, cx + 3, 14, cz, Material.LADDER);
        }

        void graveyard(int cx, int cz) {
            fill(cx, 0, cz, cx + 14, 0, cz + 10, Material.COARSE_DIRT);
            for (int x = cx; x <= cx + 14; x++) {
                set(x, 1, cz, Material.COBBLESTONE_WALL);
                set(x, 1, cz + 10, Material.COBBLESTONE_WALL);
            }
            for (int i = 0; i < 8; i++) {
                int gx = cx + 2 + (i % 4) * 3, gz = cz + 2 + (i / 4) * 4;
                set(gx, 1, gz, Material.STONE_BRICK_STAIRS);
                set(gx, 2, gz, Material.STONE_BRICK_SLAB);
            }
        }

        void hitching(int cx, int cz) {
            for (int x = cx - 56; x <= cx + 56; x += 8) {
                if (Math.abs(x - cx) < 4) continue;
                set(x, 1, cz - 4, Material.SPRUCE_FENCE);
                set(x + 1, 1, cz - 4, Material.SPRUCE_FENCE);
                set(x, 2, cz - 4, Material.SPRUCE_FENCE);
                set(x + 1, 2, cz - 4, Material.SPRUCE_FENCE);
                set(x, 1, cz + 4, Material.SPRUCE_FENCE);
                set(x + 1, 1, cz + 4, Material.SPRUCE_FENCE);
                set(x, 2, cz + 4, Material.SPRUCE_FENCE);
                set(x + 1, 2, cz + 4, Material.SPRUCE_FENCE);
            }
            for (int z = cz - 40; z <= cz + 40; z += 10) {
                if (Math.abs(z - cz) < 8) continue;
                set(cx - 3, 1, z, Material.LANTERN);
            }
        }
    }

    // ------------------------------------------------------------ commands / events
    World wildWorld() {
        World w = Bukkit.getWorld(cfg.getString("world-name", "wildwest"));
        if (w == null) {
            w = Bukkit.createWorld(new WorldCreator(cfg.getString("world-name", "wildwest")).generator(new Gen()).biomeProvider(new Biomes()));
        }
        return w;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player p)) {
            s.sendMessage(Brineland.P + "Players only.");
            return true;
        }
        String sub = a.length == 0 ? "tp" : a[0].toLowerCase();
        switch (sub) {
            case "tp": {
                World w = wildWorld();
                if (w == null) {
                    p.sendMessage(Brineland.P + "Could not load the wild west world.");
                    return true;
                }
                p.teleportAsync(w.getSpawnLocation().add(0.5, 0, 0.5));
                p.sendMessage(Brineland.P + "Welcome to the Wild West, partner!");
                return true;
            }
            case "towns":
            case "town": {
                List<String> t = cfg.getStringList("towns." + p.getWorld().getName());
                if (t.isEmpty()) {
                    p.sendMessage(Brineland.P + "No finished towns in this world yet. Walk around, they build as you get close.");
                    return true;
                }
                if (sub.equals("towns")) {
                    for (String e : t) p.sendMessage(Brineland.P + e.replace(",", "  "));
                    return true;
                }
                String best = null;
                double bd = Double.MAX_VALUE;
                for (String e : t) {
                    String[] q = e.split(",");
                    double d = Math.hypot(Integer.parseInt(q[0]) - p.getLocation().getX(), Integer.parseInt(q[2]) - p.getLocation().getZ());
                    if (d < bd) {
                        bd = d;
                        best = e;
                    }
                }
                String[] q = best.split(",");
                p.teleportAsync(new Location(p.getWorld(), Integer.parseInt(q[0]) + 0.5, Integer.parseInt(q[1]) + 1, Integer.parseInt(q[2]) + 0.5));
                return true;
            }
            case "build": {
                if (!p.hasPermission("brineland.admin")) {
                    p.sendMessage(Brineland.P + "Admins only.");
                    return true;
                }
                Location l = p.getLocation();
                buildTown(p.getWorld(), l.getBlockX(), l.getBlockZ(), "manual:" + System.currentTimeMillis(), false);
                p.sendMessage(Brineland.P + "Building a town around you. It appears over the next few seconds. Stay close.");
                return true;
            }
            default:
                return false;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> o = new ArrayList<>();
        if (a.length == 1) o.addAll(Tab.of("tp", "town", "towns", "build"));
        return Tab.filter(o, a);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!cfg.getBoolean("send-new-players", false) || e.getPlayer().hasPlayedBefore()) return;
        World w = wildWorld();
        if (w != null) Bukkit.getScheduler().runTaskLater(pl, () -> e.getPlayer().teleportAsync(w.getSpawnLocation().add(0.5, 0, 0.5)), 20L);
    }
}
