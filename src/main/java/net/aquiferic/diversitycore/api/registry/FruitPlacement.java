package net.aquiferic.diversitycore.api.registry;

import net.minecraft.util.StringRepresentable;

public enum FruitPlacement implements StringRepresentable {
    SURFACE_RANDOM("surface_random"),
    UNDER_CROWN("under_crown");

    private final String name;

    FruitPlacement(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
