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

/** Desert oasis builder: uses optional verified NBT when present, or 4 built-in procedural oasis variants. */
public final class OasisTemplate {
    static final String FILE = "desert-oasis-spawn.nbt";
    static final int RADIUS = 10;
    static final int LOW = -3;
    static final int HIGH = 10;
    private static final String SHA256 = "7D5A86EEDD456AB8C4303FFB204D0E5F6F4C8F52F1385B2E25E9F5D9A93BC8B8";
    private static final String[] VARIANT_NAMES = {
            "Пальмовая лагуна",
            "Цветущий азалиевый оазис",
            "Руины у древнего родника",
            "Кальцитовый горячий источник"
    };

    public static int variantCount() {
        return VARIANT_NAMES.length;
    }

    public static String variantName(int variant) {
        return VARIANT_NAMES[Math.floorMod(variant, VARIANT_NAMES.length)];
    }

    public static Map<Cell, String> blocks() {
        return blocks(0);
    }

    public static Map<Cell, String> blocks(int variant) {
        return switch (Math.floorMod(variant, VARIANT_NAMES.length)) {
            case 1 -> azaleaSpringBlocks();
            case 2 -> ancientRuinsSpringBlocks();
            case 3 -> calciteHotSpringBlocks();
            default -> palmLagoonBlocks();
        };
    }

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
            int variant = new Random().nextInt(variantCount());
            return placeProcedural(at, variant);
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

    /** Variant 0: Пальмовая лагуна — glowing turquoise lagoon, 4 continuous curved palms, oak dock, wool-awning camp. */
    private static Map<Cell, String> palmLagoonBlocks() {
        var b = new LinkedHashMap<Cell, String>();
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
                    set(b, x, -1, z, (x + z) % 2 == 0 ? "moss_block" : "grass_block");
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

        // Wooden oak dock over the southern lagoon (keeps pier deck & chest spot clear above).
        for (int z = 3; z <= 6; z++) {
            for (int x = -1; x <= 1; x++) {
                set(b, x, 0, z, z == 6 ? "oak_slab[type=bottom]" : "oak_planks");
                set(b, x, 1, z, "air");
                set(b, x, 2, z, "air");
                if (z <= 4) set(b, x, -1, z, "water");
            }
        }
        for (int x : new int[]{-1, 1}) {
            set(b, x, -2, 3, "oak_fence");
            set(b, x, -1, 3, "oak_fence");
            set(b, x, 1, 3, "oak_fence");
            set(b, x, 2, 3, "lantern");
        }
        set(b, -2, 0, 5, "barrel");
        set(b, -2, 1, 5, "potted_azalea_bush");

        // Travelers' campfire camp with colorful wool awning.
        set(b, 5, -1, 3, "smooth_sandstone");
        set(b, 5, 0, 3, "campfire[lit=true,signal_fire=false,waterlogged=false]");
        set(b, 4, 0, 4, "oak_stairs[facing=north]");
        set(b, 6, 0, 4, "oak_stairs[facing=north]");
        set(b, 5, 0, 5, "red_carpet");
        set(b, 6, 0, 2, "hay_block");
        set(b, 7, 0, 2, "barrel");
        set(b, 7, 1, 2, "lantern");
        set(b, 4, 0, 2, "crafting_table");
        for (int x : new int[]{4, 7}) {
            for (int z : new int[]{4, 6}) {
                for (int y = 0; y <= 2; y++) set(b, x, y, z, "oak_fence");
            }
        }
        for (int x = 4; x <= 7; x++) {
            for (int z = 4; z <= 6; z++) {
                String wool = (x + z) % 3 == 0 ? "cyan_wool" : ((x + z) % 2 == 0 ? "red_wool" : "yellow_wool");
                set(b, x, 3, z, wool);
            }
        }
        set(b, 5, 2, 5, "lantern[hanging=true]");

        // Four continuous curved palm trees + 2 flowering azalea trees.
        addPalm(b, -6, -4, 1, 1, 7);
        addPalm(b, 6, -5, -1, 1, 8);
        addPalm(b, -6, 4, 1, -1, 7);
        addPalm(b, 7, -1, -1, 0, 6);
        addAzaleaTree(b, -1, -6);
        addAzaleaTree(b, 3, -6);
        return b;
    }

    /** Variant 1: Цветущий азалиевый оазис — mossy spring pond, waterfall cascade, cherry & azalea trees, pagoda tea gazebo. */
    private static Map<Cell, String> azaleaSpringBlocks() {
        var b = new LinkedHashMap<Cell, String>();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                double dist = Math.hypot(x, z);
                if (dist > RADIUS + 0.4) continue;
                for (int y = 0; y <= HIGH; y++) set(b, x, y, z, "air");
                set(b, x, -3, z, "stone");
                if (dist <= 4.3) {
                    set(b, x, -2, z, ((x * x + z * z) % 6 == 0) ? "sea_lantern" : "mossy_cobblestone");
                    set(b, x, -1, z, "water");
                    if (dist <= 3.3 && (x - z) % 4 == 0) set(b, x, 0, z, "lily_pad");
                } else if (dist <= 7.8) {
                    set(b, x, -2, z, "dirt");
                    set(b, x, -1, z, (x + z) % 3 == 0 ? "grass_block" : "moss_block");
                    if ((x * 3 + z * 7) % 8 == 0 && !(x >= 3 && z >= 1)) {
                        set(b, x, 0, z, (x + z) % 2 == 0 ? "flowering_azalea" : "azalea");
                    }
                } else {
                    set(b, x, -2, z, "stone");
                    set(b, x, -1, z, (x + z) % 2 == 0 ? "moss_block" : "grass_block");
                }
            }
        }

        // Mossy boulder cascade & spring waterfall on the north bank (z = -7..-5).
        for (int x = -2; x <= 2; x++) {
            for (int z = -7; z <= -5; z++) {
                int h = 3 - Math.abs(x) - (z + 7) / 2;
                for (int y = 0; y <= h; y++) {
                    set(b, x, y, z, (x + y + z) % 2 == 0 ? "mossy_cobblestone" : "mossy_stone_bricks");
                }
            }
        }
        set(b, 0, 2, -6, "water");
        set(b, 0, 1, -5, "water");
        set(b, 0, 0, -5, "water");
        set(b, 0, -1, -5, "water");
        set(b, -1, 3, -6, "flowering_azalea");
        set(b, 1, 2, -6, "lantern");

        // Cozy wooden tea gazebo with a sloped pagoda roof (x = 4..7, z = 2..5) — interior clear for chest!
        for (int x = 4; x <= 7; x++) {
            for (int z = 2; z <= 5; z++) {
                set(b, x, -1, z, "spruce_planks");
                set(b, x, 0, z, (x >= 5 && x <= 6 && z >= 3 && z <= 4) ? "yellow_carpet" : "air");
                set(b, x, 1, z, "air");
                set(b, x, 2, z, "air");
            }
        }
        for (int x : new int[]{4, 7}) {
            for (int z : new int[]{2, 5}) {
                for (int y = 0; y <= 3; y++) set(b, x, y, z, "spruce_fence");
            }
        }
        // Sloped pagoda eaves at y = 4 using directional spruce stairs + slab corners.
        set(b, 4, 4, 2, "spruce_slab[type=bottom]");
        set(b, 7, 4, 2, "spruce_slab[type=bottom]");
        set(b, 4, 4, 5, "spruce_slab[type=bottom]");
        set(b, 7, 4, 5, "spruce_slab[type=bottom]");
        for (int x = 5; x <= 6; x++) {
            set(b, x, 4, 2, "spruce_stairs[facing=south]");
            set(b, x, 4, 5, "spruce_stairs[facing=north]");
        }
        for (int z = 3; z <= 4; z++) {
            set(b, 4, 4, z, "spruce_stairs[facing=east]");
            set(b, 7, 4, z, "spruce_stairs[facing=west]");
        }
        // Peaked upper pagoda tier at y = 5 with glowing lantern finial.
        for (int x = 5; x <= 6; x++) {
            for (int z = 3; z <= 4; z++) {
                set(b, x, 4, z, "spruce_planks");
                set(b, x, 5, z, "spruce_slab[type=bottom]");
            }
        }
        set(b, 4, 0, 3, "spruce_stairs[facing=east]");
        set(b, 4, 3, 4, "lantern[hanging=true]");
        set(b, 7, 3, 3, "lantern[hanging=true]");
        set(b, 5, 0, 5, "barrel");
        set(b, 5, 1, 5, "potted_azalea_bush");

        addCherryTree(b, -6, -3);
        addCherryTree(b, 6, -4);
        addAzaleaTree(b, -6, 4);
        addAzaleaTree(b, -1, 7);
        return b;
    }

    /** Variant 2: Руины у древнего родника — mossy stone-brick & calcite ruined arches around a crystal spring. */
    private static Map<Cell, String> ancientRuinsSpringBlocks() {
        var b = new LinkedHashMap<Cell, String>();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                double dist = Math.hypot(x, z);
                if (dist > RADIUS + 0.4) continue;
                for (int y = 0; y <= HIGH; y++) set(b, x, y, z, "air");
                set(b, x, -3, z, "stone_bricks");
                if (dist <= 4.4) {
                    boolean glow = (Math.abs(x) <= 1 && Math.abs(z) <= 1) || ((x * x + z * z) % 8 == 0);
                    set(b, x, -2, z, glow ? "sea_lantern" : "calcite");
                    set(b, x, -1, z, "water");
                    if (dist <= 3.2 && (x + z) % 5 == 0) set(b, x, 0, z, "lily_pad");
                } else if (dist <= 7.2) {
                    set(b, x, -2, z, "stone_bricks");
                    double patch = Math.sin(x * 0.55) + Math.cos(z * 0.55);
                    String floor = patch > 0.45 ? "calcite" : (patch < -0.35 ? "moss_block" : "mossy_stone_bricks");
                    set(b, x, -1, z, floor);
                    if ((x * 5 + z * 3) % 11 == 0 && dist > 5.0) {
                        set(b, x, 0, z, (x + z) % 2 == 0 ? "fern" : "flowering_azalea");
                    }
                } else {
                    set(b, x, -2, z, "stone");
                    set(b, x, -1, z, (Math.sin(x * 0.4 + z * 0.4) > 0.2) ? "cracked_stone_bricks" : "moss_block");
                }
            }
        }

        for (int side : new int[]{-1, 1}) {
            for (int px : new int[]{-2, 2}) {
                for (int y = 0; y <= 4; y++) {
                    String m = (y == 0) ? "chiseled_stone_bricks"
                            : (y == 2 ? "calcite" : (y == 1 ? "mossy_stone_bricks" : "stone_bricks"));
                    set(b, px, y, side * 5, m);
                }
            }
            for (int x = -2; x <= 2; x++) {
                set(b, x, 5, side * 5, x == 0 ? "chiseled_stone_bricks" : "mossy_stone_bricks");
            }
            set(b, 0, 4, side * 5, side < 0 ? "soul_lantern[hanging=true]" : "lantern[hanging=true]");
            set(b, -1, 6, side * 5, "mossy_stone_brick_slab[type=bottom]");
            set(b, 1, 6, side * 5, "moss_block");

            for (int pz : new int[]{-2, 2}) {
                int top = (side * pz > 0) ? 4 : 2;
                for (int y = 0; y <= top; y++) {
                    set(b, side * 5, y, pz, y == 0 ? "chiseled_stone_bricks"
                            : (y % 2 == 0 ? "calcite" : "mossy_stone_bricks"));
                }
                if (top == 2) set(b, side * 5, 3, pz, "lantern");
            }
        }

        set(b, -5, 0, 5, "spruce_stairs[facing=north]");
        set(b, -4, 0, 5, "spruce_stairs[facing=north]");
        set(b, -6, 0, 5, "barrel");
        set(b, -6, 1, 5, "lantern");
        set(b, 5, 0, 5, "campfire[lit=true,signal_fire=false,waterlogged=false]");
        set(b, 6, 0, 4, "spruce_stairs[facing=west]");

        addAzaleaTree(b, -7, -4);
        addAzaleaTree(b, 7, -4);
        return b;
    }

    /** Variant 3: Кальцитовый горячий источник — organic concentric calcite/tuff travertine terraces, steaming pools. */
    private static Map<Cell, String> calciteHotSpringBlocks() {
        var b = new LinkedHashMap<Cell, String>();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                double dist = Math.hypot(x, z);
                if (dist > RADIUS + 0.4) continue;
                for (int y = 0; y <= HIGH; y++) set(b, x, y, z, "air");
                set(b, x, -3, z, "tuff");
                double wave = Math.sin(x * 0.48 + 0.5) * Math.cos(z * 0.48 - 0.3);
                double edgeJitter = dist + wave * 0.65;

                if (edgeJitter <= 4.1) {
                    // Lower glowing travertine hot pool (y = -1).
                    set(b, x, -2, z, ((x * x + z * z) % 7 == 0) ? "sea_lantern" : "calcite");
                    set(b, x, -1, z, "water");
                } else if (edgeJitter <= 5.6) {
                    // Smooth natural calcite travertine rim encircling the pool (no checkerboard!).
                    set(b, x, -2, z, "tuff");
                    set(b, x, -1, z, "calcite");
                } else if (edgeJitter <= 8.2) {
                    // Organic patches of tuff, moss, and gravel around the hot spring terrace.
                    set(b, x, -2, z, "tuff");
                    String terrace = wave > 0.25 ? "moss_block"
                            : (wave < -0.25 ? "gravel" : "tuff");
                    set(b, x, -1, z, terrace);
                } else {
                    set(b, x, -2, z, "tuff");
                    set(b, x, -1, z, wave > 0.0 ? "tuff" : "sand");
                }
            }
        }

        // Upper terraced calcite hot-spring pool on the north side (z = -5..-1, x = -3..3, y = 0).
        for (int x = -3; x <= 3; x++) {
            for (int z = -5; z <= -1; z++) {
                boolean border = Math.abs(x) == 3 || z == -5 || z == -1;
                if (border) {
                    set(b, x, 0, z, "calcite");
                } else {
                    set(b, x, -1, z, (x == 0 && z == -3) ? "sea_lantern" : "calcite");
                    set(b, x, 0, z, "water");
                }
            }
        }
        // Steam vents: hidden campfires inside calcite steam chimneys beside the upper pool.
        for (int[] vent : new int[][]{{-3, -3}, {3, -3}, {0, -5}}) {
            set(b, vent[0], -1, vent[1], "tuff");
            set(b, vent[0], 0, vent[1], "campfire[lit=true,signal_fire=false,waterlogged=false]");
            set(b, vent[0], 1, vent[1], "calcite");
            set(b, vent[0], 2, vent[1], "stone_brick_slab[type=bottom]");
        }

        // Warm stone lantern posts and cozy campfire rest spot on the south bank.
        for (int side : new int[]{-1, 1}) {
            set(b, side * 4, 0, 2, "stone_brick_wall");
            set(b, side * 4, 1, 2, "lantern");
            set(b, side * 5, 0, -4, "stone_brick_wall");
            set(b, side * 5, 1, -4, "lantern");
        }
        set(b, 0, -1, 6, "calcite");
        set(b, 0, 0, 6, "campfire[lit=true,signal_fire=false,waterlogged=false]");
        set(b, -2, 0, 6, "oak_stairs[facing=east]");
        set(b, 2, 0, 6, "oak_stairs[facing=west]");
        set(b, -2, 0, 5, "barrel");
        set(b, -2, 1, 5, "potted_azalea_bush");
        set(b, 2, 0, 5, "barrel");
        set(b, 2, 1, 5, "lantern");

        for (int[] stalk : new int[][]{{-6, -2}, {-6, -1}, {-5, -5}, {6, -2}, {6, -1}, {5, -5}}) {
            set(b, stalk[0], -1, stalk[1], "moss_block");
            for (int y = 0; y <= 4; y++) set(b, stalk[0], y, stalk[1], "bamboo");
        }
        addSpruceAccent(b, -6, 3);
        addSpruceAccent(b, 6, 3);
        return b;
    }

    /** Builds a 100% continuous curved palm trunk (orthogonal steps, never floating) with a full drooping leaf crown. */
    private static void addPalm(Map<Cell, String> b, int bx, int bz, int dx, int dz, int height) {
        set(b, bx, -1, bz, "moss_block");
        int tx = bx, tz = bz;
        for (int y = 0; y < height; y++) {
            if (y == 2 && dx != 0) {
                set(b, tx, y, tz, "jungle_log");
                tx += dx;
            } else if (y == 4 && dz != 0) {
                set(b, tx, y, tz, "jungle_log");
                tz += dz;
            } else if (y == 6 && dx != 0) {
                set(b, tx, y, tz, "jungle_log");
                tx += dx;
            }
            set(b, tx, y, tz, "jungle_log");
        }
        // Full layered drooping palm crown centered directly on (tx, height, tz).
        set(b, tx, height, tz, "jungle_leaves[persistent=true]");
        set(b, tx, height + 1, tz, "jungle_leaves[persistent=true]");
        for (int[] dir : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            set(b, tx + dir[0], height, tz + dir[1], "jungle_leaves[persistent=true]");
            set(b, tx + dir[0] * 2, height, tz + dir[1] * 2, "jungle_leaves[persistent=true]");
            set(b, tx + dir[0] * 2, height - 1, tz + dir[1] * 2, "jungle_leaves[persistent=true]");
            set(b, tx + dir[0] * 3, height - 1, tz + dir[1] * 3, "jungle_leaves[persistent=true]");
        }
        for (int[] diag : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            set(b, tx + diag[0], height, tz + diag[1], "jungle_leaves[persistent=true]");
            set(b, tx + diag[0], height - 1, tz + diag[1], "jungle_leaves[persistent=true]");
        }
        int lx = tx + (dx != 0 ? dx : 1);
        int lz = tz + dz;
        set(b, lx, height - 1, lz, "jungle_leaves[persistent=true]");
        set(b, lx, height - 2, lz, "lantern[hanging=true]");
    }

    private static void addAzaleaTree(Map<Cell, String> b, int bx, int bz) {
        set(b, bx, -1, bz, "moss_block");
        for (int y = 0; y <= 3; y++) set(b, bx, y, bz, "oak_log");
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int manhattan = Math.abs(x) + Math.abs(z);
                if (manhattan <= 3) {
                    set(b, bx + x, 3, bz + z, (x + z) % 2 == 0
                            ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
                }
                if (manhattan <= 2) {
                    set(b, bx + x, 4, bz + z, (x - z) % 2 == 0
                            ? "flowering_azalea_leaves[persistent=true]" : "azalea_leaves[persistent=true]");
                }
            }
        }
        set(b, bx, 5, bz, "flowering_azalea_leaves[persistent=true]");
        set(b, bx, 2, bz + 1, "lantern[hanging=true]");
    }

    private static void addCherryTree(Map<Cell, String> b, int bx, int bz) {
        set(b, bx, -1, bz, "moss_block");
        for (int y = 0; y <= 4; y++) set(b, bx, y, bz, "cherry_log");
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int manhattan = Math.abs(x) + Math.abs(z);
                if (manhattan <= 3) set(b, bx + x, 4, bz + z, "cherry_leaves[persistent=true]");
                if (manhattan <= 2) set(b, bx + x, 5, bz + z, "cherry_leaves[persistent=true]");
            }
        }
        set(b, bx, 6, bz, "cherry_leaves[persistent=true]");
        set(b, bx, 3, bz + 1, "lantern[hanging=true]");
    }

    private static void addSpruceAccent(Map<Cell, String> b, int bx, int bz) {
        set(b, bx, -1, bz, "moss_block");
        for (int y = 0; y <= 5; y++) set(b, bx, y, bz, "spruce_log");
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                int m = Math.abs(x) + Math.abs(z);
                if (m <= 2 && !(x == 0 && z == 0)) set(b, bx + x, 2, bz + z, "spruce_leaves[persistent=true]");
                if (m <= 2 && !(x == 0 && z == 0)) set(b, bx + x, 4, bz + z, "spruce_leaves[persistent=true]");
                if (m == 1) set(b, bx + x, 5, bz + z, "spruce_leaves[persistent=true]");
            }
        }
        set(b, bx, 6, bz, "spruce_leaves[persistent=true]");
        set(b, bx, 7, bz, "spruce_leaves[persistent=true]");
    }

    private static String placeProcedural(Location at, int variant) {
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
        var layout = blocks(variant);
        var palette = new HashMap<String, BlockData>();
        for (String key : layout.values()) {
            palette.computeIfAbsent(key, k -> Bukkit.createBlockData("minecraft:" + k));
        }
        for (var entry : layout.entrySet()) {
            var c = entry.getKey();
            world.getBlockAt(ox + c.x(), oy + c.y(), oz + c.z())
                    .setBlockData(palette.get(entry.getValue()), false);
        }
        return "§aПостроен оазис: §e" + variantName(variant) + "§a.";
    }

    private static void set(Map<Cell, String> b, int x, int y, int z, String block) {
        b.put(new Cell(x, y, z), block);
    }
}
