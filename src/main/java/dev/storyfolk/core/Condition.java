package dev.storyfolk.core;

/** type: flag, quest, item, reputation, level, time */
public class Condition {
    public String type;
    public String id;
    public String value;
    public int amount = 1;
    public boolean not;
}
