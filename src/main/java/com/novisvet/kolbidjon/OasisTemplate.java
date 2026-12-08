package com.novisvet.kolbidjon;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.Player;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

/** Desert oasis builder: uses optional verified NBT when present, or a rich built-in procedural oasis. */
final class OasisTemplate {
    static final String FILE = "desert-oasis-spawn.nbt";
    static final int RADIUS = 10;
    static final int LOW = -3;
    static final int HIGH = 10;
    private static final String SHA256 = "7D5A86EEDD456AB8C4303FFB204D0E5F6F4C8F52F1385B2E25E9F5D9A93BC8B8";

    static void place(KolbidjonPlugin plugin, Player player) {
        try {
            player.sendMessage(placeAt(plugin, player.getLocation()));
        } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
            plugin.getLogger().warning("Could not place the desert oasis: " + e);
            player.sendMessage("§cНе удалось прочитать или разместить схему оазиса. Проверь локальный лог.");
        }
    }

    static String placeAt(KolbidjonPlugin plugin, Location at) throws IOException, NoSuchAlgorithmException {
        Path path = plugin.getDataFolder().toPath().resolve("structures").resolve(FILE);
        if (!Files.isRegularFile(path)) {
            return placeProcedural(at);
        }
        if (Files.size(path) > 65536) return "§cРазмер файла схемы не соответствует проверенной версии.";
        byte[] bytes = Files.readAllBytes(path);
        String hash = HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        if (!SHA256.equals(hash)) return "§cФайл оазиса отличается от проверенной версии; ничего не построено.";
        var structure = Bukkit.getStructureManager().loadStructure(new ByteArrayInputStream(bytes));
        var size = structure.getSize();
        if (size.getBlockX() != 31 || size.getBlockZ() != 31 || size.getBlockY() != 11) {
            return "§cНеожиданные размеры схемы; ничего не построено.";
        }

        World world = at.getWorld();
        int ox = at.getBlockX(), oy = at.getBlockY() - 1, oz = at.getBlockZ();
        if (world == null || world.getEnvironment() != World.Environment.NORMAL
                || oy <= world.getMinHeight() || oy + size.getBlockY() > world.getMaxHeight()) {
            return "§cОазис можно ставить только в обычном мире на безопасной высоте.";
        }
        for (int x = ox >> 4; x <= (ox + 30) >> 4; x++) {
            for (int z = oz >> 4; z <= (oz + 30) >> 4; z++) {
                if (!world.isChunkLoaded(x, z)) return "§eСначала прогрузи все чанки к юго-востоку от себя.";
            }
        }
        if (!world.getNearbyEntities(new Location(world, ox + 15.5, oy + 5.5, oz + 15.5),
                15.5, 5.5, 15.5).stream().allMatch(e -> e == null || e instanceof Player)) {
            return "§eВ области оазиса есть сущности. Выбери чистую площадку.";
        }
        for (int x = 0; x < 31; x++) {
            for (int z = 0; z < 31; z++) {
                if (!world.getBlockAt(ox + x, oy - 1, oz + z).getType().isSolid()) {
                    return "§eОазису нужна сплошная площадка под основанием.";
                }
                for (int y = 0; y < 11; y++) {
                    Material type = world.getBlockAt(ox + x, oy + y, oz + z).getType();
                    if (type.isAir()) continue;
                    boolean natural = switch (type) {
                        case GRASS_BLOCK, DIRT, SAND, RED_SAND, SANDSTONE, STONE -> y == 0;
                        case SHORT_GRASS, TALL_GRASS, DEAD_BUSH, FERN -> y <= 1;
                        default -> false;
                    };
                    if (!natural) return "§eНужна свободная площадка 31×31 на юго-восток; ничего не изменено.";
                }
            }
        }
        structure.place(new Location(world, ox, oy, oz), false, StructureRotation.NONE, Mirror.NONE, 0, 1f, new Random(0));
        return "§aПостроен «Desert oasis spawn». Автор: MC Planner.";
    }

    /** Built-in lush desert oasis with layered palm & azalea trees, glowing lagoon, dock, and campfire camp. */
    static Map<Cell, String> blocks() {
        var b = new LinkedHashMap<Cell, String>();
        // Organic basin, glowing lagoon, mossy banks, and warm sandstone rim.
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                double dist = Math.hypot(x * 0.95, z * 1.05);
                if (dist > RADIUS + 0.4) continue;
                for (int y = 0; y <= HIGH; y++) set(b, x, y, z, "air");
                set(b, x, -3, z, "sandstone");

                if (dist <= 4.6) {
                    set(b, x, -2, z, ((x * x + z * z) % 7 == 0) ? "sea_lantern" : "sand");
                    set(b, x, -1, z, "water");
                    if (dist <= 3.6 && (x + z) % 5 == 0 && !(Math.abs(x) <= 1 && z >= 2)) {
                        set(b, x, 0, z, "lily_pad");
                    }
                } else if (dist <= 6.8) {
                    set(b, x, -2, z, "sandstone");
                    boolean lush = (x + z) % 2 == 0;
                    set(b, x, -1, z, lush ? "moss_block" : "grass_block");
                    if (dist <= 5.5 && (x * 3 + z * 5) % 7 == 0 && !(Math.abs(x) <= 2 && z >= 3)) {
                        set(b, x, 0, z, "sugar_cane");
                        set(b, x, 1, z, "sugar_cane");
                    } else if ((x * 5 - z * 3) % 9 == 0 && !(Math.abs(x) <= 2 && z >= 3)) {
                        set(b, x, 0, z, (x + z) % 2 == 0 ? "flowering_azalea" : "azalea");
                    }
                } else {
                    set(b, x, -2, z, "sandstone");
                    set(b, x, -1, z, (x + z) % 4 == 0 ? "smooth_sandstone" : "sand");
                }
            }
        }

        // Wooden oak dock jutting out over the southern lagoon with glowing pier lanterns.
        for (int z = 3; z <= 6; z++) {
            for (int x = -1; x <= 1; x++) {
                set(b, x, 0, z, z == 6 ? "oak_slab[type=bottom]" : "oak_planks");
                if (z <= 4) {
                    set(b, x, -1, z, "water");
                }
            }
        }
        for (int x : new int[]{-1, 1}) {
            set(b, x, -2, 3, "oak_fence");
            set(b, x, -1, 3, "oak_fence");
            set(b, x, 1, 3, "oak_fence");
            set(b, x, 2, 3, "lantern");
            set(b, x, 0, 5, "oak_planks");
        }
        set(b, -2, 0, 5, "barrel");
        set(b, -2, 1, 5, "potted_azalea_bush");

        // Cozy travelers' campfire camp & colorful wool canopy on the southeast bank.
        set(b, 5, -1, 3, "smooth_sandstone");
        set(b, 5, 0, 3, "campfire[lit=true,signal_fire=false,waterlogged=false]");
        set(b, 4, 0, 4, "oak_stairs[facing=north]");
        set(b, 6, 0, 4, "oak_stairs[facing=north]");
        set(b, 5, 0, 5, "red_carpet");
        set(b, 6, 0, 2, "hay_block");
        set(b, 7, 0, 2, "barrel");
        set(b, 7, 1, 2, "lantern");
        set(b, 4, 0, 2, "crafting_table");
        // Shaded desert canopy over the camp seating.
        for (int x : new int[]{4, 7}) {
            for (int z : new int[]{4, 6}) {
                set(b, x, 0, z, "oak_fence");
                set(b, x, 1, z, "oak_fence");
                set(b, x, 2, z, "oak_fence");
            }
        }
        for (int x = 4; x <= 7; x++) {
            for (int z = 4; z <= 6; z++) {
                String wool = (x + z) % 3 == 0 ? "cyan_wool" : ((x + z) % 2 == 0 ? "red_wool" : "yellow_wool");
                set(b, x, 3, z, wool);
            }
        }
        set(b, 5, 2, 5, "lantern[hanging=true]");

        // Four sculptural curved desert palm trees leaning gracefully toward the water with hanging lanterns.
        addPalm(b, -6, -4, 1, 1, 7);
        addPalm(b, 6, -5, -1, 1, 8);
        addPalm(b, -6, 4, 1, -1, 7);
        addPalm(b, 7, -1, -1, 0, 6);

        // Two lush layered flowering azalea shade trees with moss roots and glowing lanterns.
        addAzaleaTree(b, -1, -6);
        addAzaleaTree(b, 3, -6);
        return b;
    }

    private static void addPalm(Map<Cell, String> b, int bx, int bz, int dx, int dz, int height) {
        set(b, bx, -1, bz, "moss_block");
        int tx = bx, tz = bz;
        for (int y = 0; y < height; y++) {
            if (y == 2 || y == 5) {
                tx += dx;
                tz += dz;
            }
            set(b, tx, y, tz, "jungle_log");
        }
        // Layered drooping palm crown fronds.
        set(b, tx, height, tz, "jungle_leaves[persistent=true]");
        for (int[] dir : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            set(b, tx + dir[0], height, tz + dir[1], "jungle_leaves[persistent=true]");
            set(b, tx + dir[0] * 2, height, tz + dir[1] * 2, "jungle_leaves[persistent=true]");
            set(b, tx + dir[0] * 2, height - 1, tz + dir[1] * 2, "jungle_leaves[persistent=true]");
            set(b, tx + dir[0] * 3, height - 1, tz + dir[1] * 3, "jungle_leaves[persistent=true]");
        }
        for (int[] diag : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            set(b, tx + diag[0], height - 1, tz + diag[1], "jungle_leaves[persistent=true]");
        }
        // Hanging lantern glowing beneath the palm fronds.
        set(b, tx + dx, height - 2, tz + dz, "lantern[hanging=true]");
    }

    private static void addAzaleaTree(Map<Cell, String> b, int bx, int bz) {
        set(b, bx, -1, bz, "moss_block");
        for (int y = 0; y <= 3; y++) set(b, bx, y, bz, "oak_log");
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int manhattan = Math.abs(x) + Math.abs(z);
                if (manhattan <= 3) {
                    String leaf = (x + z) % 2 == 0 ? "flowering_azalea_leaves[persistent=true]"
                            : "azalea_leaves[persistent=true]";
                    set(b, bx + x, 3, bz + z, leaf);
                }
                if (manhattan <= 2) {
                    String leaf = (x - z) % 2 == 0 ? "flowering_azalea_leaves[persistent=true]"
                            : "azalea_leaves[persistent=true]";
                    set(b, bx + x, 4, bz + z, leaf);
                }
            }
        }
        set(b, bx, 5, bz, "flowering_azalea_leaves[persistent=true]");
        set(b, bx, 2, bz + 1, "lantern[hanging=true]");
    }

    private static String placeProcedural(Location at) {
        World world = at.getWorld();
        int ox = at.getBlockX(), oy = at.getBlockY(), oz = at.getBlockZ();
        if (world == null || world.getEnvironment() != World.Environment.NORMAL
                || oy + LOW <= world.getMinHeight() || oy + HIGH >= world.getMaxHeight()) {
            return "§cОазис можно ставить только в обычном мире на безопасной высоте.";
        }
        for (int cx = (ox - RADIUS) >> 4; cx <= (ox + RADIUS) >> 4; cx++) {
            for (int cz = (oz - RADIUS) >> 4; cz <= (oz + RADIUS) >> 4; cz++) {
                if (!world.isChunkLoaded(cx, cz)) return "§eСначала прогрузи все чанки вокруг себя.";
            }
        }
        if (!world.getNearbyEntities(new Location(world, ox + 0.5, oy + 4.0, oz + 0.5),
                RADIUS, 6.0, RADIUS).stream().allMatch(e -> e == null || e instanceof Player)) {
            return "§eВ области оазиса есть сущности. Выбери чистую площадку.";
        }
        var layout = blocks();
        var palette = new HashMap<String, BlockData>();
        for (String key : layout.values()) {
            palette.computeIfAbsent(key, k -> Bukkit.createBlockData("minecraft:" + k));
        }
        for (var entry : layout.entrySet()) {
            var c = entry.getKey();
            world.getBlockAt(ox + c.x(), oy + c.y(), oz + c.z())
                    .setBlockData(palette.get(entry.getValue()), false);
        }
        return "§aПостроен цветущий пустынный оазис с лагуной, пальмами и привалом.";
    }

    private static void set(Map<Cell, String> b, int x, int y, int z, String block) {
        b.put(new Cell(x, y, z), block);
    }
}
