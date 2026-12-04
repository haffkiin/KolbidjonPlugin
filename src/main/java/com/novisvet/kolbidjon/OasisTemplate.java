package com.novisvet.kolbidjon;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.Player;

/** Optional private-world asset; never downloaded or placed automatically. */
final class OasisTemplate {
    static final String FILE = "desert-oasis-spawn.nbt";
    private static final String SHA256 = "7D5A86EEDD456AB8C4303FFB204D0E5F6F4C8F52F1385B2E25E9F5D9A93BC8B8";

    static void place(KolbidjonPlugin plugin, Player player) {
        try {
            player.sendMessage(placeAt(plugin, player.getLocation()));
        } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
            plugin.getLogger().warning("Could not place the optional MC Planner oasis: " + e);
            player.sendMessage("§cНе удалось прочитать или разместить схему оазиса. Проверь локальный лог.");
        }
    }

    static String placeAt(KolbidjonPlugin plugin, Location at) throws IOException, NoSuchAlgorithmException {
        Path path = plugin.getDataFolder().toPath().resolve("structures").resolve(FILE);
        if (!Files.isRegularFile(path)) return "§eНет локальной схемы: structures/" + FILE + " (см. docs/caravanserai.md).";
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
}

