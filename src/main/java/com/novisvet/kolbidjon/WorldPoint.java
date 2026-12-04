package com.novisvet.kolbidjon;

/** A persisted position that does not retain or require a loaded Bukkit world. */
record WorldPoint(String world, double x, double y, double z) {
    static WorldPoint parse(String raw) {
        int z = raw.lastIndexOf(',');
        int y = raw.lastIndexOf(',', z - 1);
        int x = raw.lastIndexOf(',', y - 1);
        if (x <= 0) return null;
        try {
            double px = Double.parseDouble(raw.substring(x + 1, y));
            double py = Double.parseDouble(raw.substring(y + 1, z));
            double pz = Double.parseDouble(raw.substring(z + 1));
            if (!Double.isFinite(px) || !Double.isFinite(py) || !Double.isFinite(pz)) return null;
            return new WorldPoint(raw.substring(0, x), px, py, pz);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    String serialize() {
        return world + "," + number(x) + "," + number(y) + "," + number(z);
    }

    private static String number(double value) {
        int integer = (int) value;
        return value == integer ? Integer.toString(integer) : Double.toString(value);
    }

    double distanceSquared(double fromX, double fromY, double fromZ) {
        double dx = x - fromX, dy = y - fromY, dz = z - fromZ;
        return dx * dx + dy * dy + dz * dz;
    }

    boolean isBlock(int bx, int by, int bz) {
        return Math.floor(x) == bx && Math.floor(y) == by && Math.floor(z) == bz;
    }
}
