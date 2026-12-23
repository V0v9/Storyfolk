package dev.storyfolk.core;

import java.util.ArrayList;
import java.util.List;

public class Shop {
    public String title = "";
    public String faction = "";
    public int discountReputation = 50;
    public int discountPercent;
    public List<Trade> trades = new ArrayList<>();

    public static class Trade {
        public String item;
        public int count = 1;
        public String priceItem = "minecraft:emerald";
        public int price = 1;
        public int dailyLimit;
        public List<Condition> conditions = new ArrayList<>();
    }

    public int priceFor(Trade trade, int reputation) {
        boolean discounted = faction != null && !faction.isEmpty() && reputation >= discountReputation;
        int percent = discounted ? Math.max(0, Math.min(90, discountPercent)) : 0;
        return Math.max(1, trade.price - trade.price * percent / 100);
    }
}
