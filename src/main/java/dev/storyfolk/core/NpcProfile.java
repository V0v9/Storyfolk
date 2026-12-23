package dev.storyfolk.core;

import java.util.ArrayList;
import java.util.List;

/** Усі налаштування одного NPC: зберігаються в NBT, шаблонах і передаються в редактор. */
public class NpcProfile {
    public static final List<String> BEHAVIORS = List.of("STAY", "WANDER", "FOLLOW", "PATROL", "SCHEDULE");
    public static final int MAX_PATROL = 32;

    public String name = "NPC";
    public String title = "";
    public String skin = "";
    public boolean slim;
    public String behavior = "WANDER";
    public double health = 20;
    public double damage = 3;
    public double speed = 0.25;
    public int wanderRadius = 8;
    public double scale = 1;
    public int respawnSeconds;
    public boolean invulnerable = true;
    public boolean fightsMonsters;
    public boolean retaliates = true;
    public String faction = "";
    public String dialogue = "";
    public String shop = "";
    public String barks = "";
    public String followPlayer = "";
    public int[] home;
    public int[] work;
    public List<int[]> patrol = new ArrayList<>();

    public NpcProfile sanitize() {
        name = clean(name, 48);
        if (name.isEmpty()) name = "NPC";
        title = clean(title, 48);
        skin = clean(skin, 128);
        barks = clean(barks, 600);
        faction = clean(faction, 64);
        dialogue = clean(dialogue, 64);
        shop = clean(shop, 64);
        followPlayer = clean(followPlayer, 36);
        if (behavior == null || !BEHAVIORS.contains(behavior)) behavior = "WANDER";
        health = clamp(health, 1, 1024);
        damage = clamp(damage, 0, 200);
        speed = clamp(speed, 0.05, 0.8);
        wanderRadius = (int) clamp(wanderRadius, 1, 48);
        scale = clamp(scale, 0.3, 3);
        respawnSeconds = (int) clamp(respawnSeconds, 0, 86400);
        if (home != null && home.length != 3) home = null;
        if (work != null && work.length != 3) work = null;
        if (patrol == null) patrol = new ArrayList<>();
        patrol.removeIf(p -> p == null || p.length != 3);
        while (patrol.size() > MAX_PATROL) patrol.remove(patrol.size() - 1);
        return this;
    }

    private static String clean(String s, int max) {
        if (s == null) return "";
        s = s.strip();
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static double clamp(double v, double min, double max) {
        if (!(v >= min)) return min; // відсікає також NaN
        return Math.min(v, max);
    }
}
