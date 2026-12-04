package com.novisvet.kolbidjon;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** The in-game allies selected by a path share the same eligibility rules as its effects. */
final class PathAid {
    enum Blessing { ALIM, ELDER }

    static void bless(Player target, Blessing blessing) {
        boolean alim = blessing == Blessing.ALIM;
        target.removePotionEffect(alim ? PotionEffectType.DARKNESS : PotionEffectType.WEAKNESS);
        target.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * (alim ? 4 : 10), 0));
        target.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * (alim ? 25 : 15), 0));
    }

    static List<Player> nearestCityAllies(Player source, List<? extends Player> players, Predicate<Player> sameCity,
            Predicate<Player> isDark) {
        Location center = source.getLocation();
        return players.stream().map(player -> (Player) player)
                .filter(player -> !player.getUniqueId().equals(source.getUniqueId()) && !player.isDead())
                .filter(player -> player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE)
                .filter(player -> player.getWorld().equals(source.getWorld()))
                .filter(player -> player.getLocation().distanceSquared(center) <= 6.0 * 6.0)
                .filter(player -> !isDark.test(player) && sameCity.test(player))
                .sorted(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(center)))
                .limit(2).toList();
    }

    private PathAid() {}
}
