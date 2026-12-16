package com.trapicheocity.worldgen.city;

public record CityConfig(
        int cityHeight,
        int mesaRange,
        int mesaHeight,
        int aceraWidth,
        int stairWidth,
        int stairBottom,
        int stairTop,
        int stairLength,
        int lampHeight
) {
    public static CityConfig defaults() {
        int cityHeight = 64;
        int mesaRange = 5;
        int mesaHeight = 8;
        int aceraWidth = 3;
        int stairWidth = aceraWidth;
        int stairBottom = cityHeight + 1;
        int stairTop = cityHeight + mesaHeight - 1;
        int stairLength = stairTop - stairBottom;
        int lampHeight = cityHeight + 5;
        return new CityConfig(cityHeight, mesaRange, mesaHeight, aceraWidth, stairWidth,
                stairBottom, stairTop, stairLength, lampHeight);
    }

    public int periodBlocks() {
        return mesaRange * 16;
    }

    public int mesaSizeBlocks() {
        return periodBlocks() - 16;
    }
}
