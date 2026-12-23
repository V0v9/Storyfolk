package dev.storyfolk.core;

/** Те, що логіці потрібно знати про гру. */
public interface GameContext {
    int countItem(String itemId);

    int level();

    boolean isDay();

    long nowSeconds();
}
