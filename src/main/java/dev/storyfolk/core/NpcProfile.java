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
    /** Старе поле з версій до 0.5.0: читається лише для перенесення в onAttack. */
    public Boolean retaliates;

    public static final List<String> ON_ATTACK = List.of("FIGHT", "FLEE", "NOTHING");
    public static final List<String> ANIMATIONS = List.of("NONE", "SIT", "SNEAK");
    public static final List<String> JOBS = List.of("NONE", "HEALER");
    public static final int DROP_SLOTS = 9;

    // вигляд
    public boolean showName = true;
    public boolean glowing;
    public boolean invisible;
    // характеристики
    public double regen = 1;
    public double combatRegen;
    public double aggroRange = 32;
    public int meleeDelay = 20;
    public double meleeReach;
    public double knockback;
    public int rangedDelay = 30;
    public double rangedSpread = 4;
    public double knockbackResist;
    public double arrowResist;
    public double meleeResist;
    public double explosionResist;
    public boolean fireImmune;
    public boolean fallImmune;
    public boolean drownImmune;
    public boolean potionImmune;
    // ШІ
    public String onAttack = "FIGHT";
    public String animation = "NONE";
    public boolean openDoors = true;
    public boolean swim = true;
    public boolean lookAtPlayers = true;
    // репліки та робота
    public String interactLines = "";
    public String attackLines = "";
    public String killLines = "";
    public String deathLines = "";
    public String job = "NONE";
    // інвентар: предмети у вигляді SNBT
    public List<String> equipment = new ArrayList<>();
    public List<String> drops = new ArrayList<>();
    public List<Integer> dropChances = new ArrayList<>();
    public int xp;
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
        if (retaliates != null) {
            if (!retaliates) onAttack = "NOTHING";
            retaliates = null;
        }
        if (onAttack == null || !ON_ATTACK.contains(onAttack)) onAttack = "FIGHT";
        if (animation == null || !ANIMATIONS.contains(animation)) animation = "NONE";
        if (job == null || !JOBS.contains(job)) job = "NONE";
        interactLines = clean(interactLines, 600);
        attackLines = clean(attackLines, 600);
        killLines = clean(killLines, 600);
        deathLines = clean(deathLines, 600);
        regen = clamp(regen, 0, 100);
        combatRegen = clamp(combatRegen, 0, 100);
        aggroRange = clamp(aggroRange, 4, 64);
        meleeDelay = (int) clamp(meleeDelay, 5, 200);
        meleeReach = clamp(meleeReach, 0, 6);
        knockback = clamp(knockback, 0, 5);
        rangedDelay = (int) clamp(rangedDelay, 5, 200);
        rangedSpread = clamp(rangedSpread, 0, 20);
        knockbackResist = clamp(knockbackResist, 0, 100);
        arrowResist = clamp(arrowResist, 0, 100);
        meleeResist = clamp(meleeResist, 0, 100);
        explosionResist = clamp(explosionResist, 0, 100);
        xp = (int) clamp(xp, 0, 1000);
        if (equipment == null) equipment = new ArrayList<>();
        if (drops == null) drops = new ArrayList<>();
        if (dropChances == null) dropChances = new ArrayList<>();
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
