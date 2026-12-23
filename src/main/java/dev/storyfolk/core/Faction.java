package dev.storyfolk.core;

public class Faction {
    public String name = "";
    public int start;
    public int hostileBelow = -50;
    public int killPenalty = 20;
    /** NPC цих фракцій атакуються. */
    public java.util.List<String> enemies = new java.util.ArrayList<>();
}
