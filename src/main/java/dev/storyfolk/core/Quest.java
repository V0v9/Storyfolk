package dev.storyfolk.core;

import java.util.ArrayList;
import java.util.List;

public class Quest {
    public String title = "";
    public String description = "";
    public boolean repeatable;
    public long cooldownSeconds;
    public List<Condition> requires = new ArrayList<>();
    public List<Objective> objectives = new ArrayList<>();
    public List<Action> rewards = new ArrayList<>();

    /** type: kill, collect, talk, visit */
    public static class Objective {
        public String type = "kill";
        public String target = "";
        public int count = 1;
        public String text;
        public int x;
        public int y;
        public int z;
        public int radius = 4;
    }
}
