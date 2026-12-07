package net.aquiferic.diversitycore.api.machine;

import net.minecraft.util.StringRepresentable;

public enum RedstoneMode implements StringRepresentable {
    DISABLED("disabled"),
    HIGH_SIGNAL("high_signal"),
    LOW_SIGNAL("low_signal");

    public static final int HIGH_SIGNAL_THRESHOLD = 7;
    public static final StringRepresentable.EnumCodec<RedstoneMode> CODEC =
        StringRepresentable.fromEnum(RedstoneMode::values);

    private final String name;

    RedstoneMode(String name) { this.name = name; }

    public boolean allowsOperation(int signal) {
        return switch (this) {
            case DISABLED -> false;
            case HIGH_SIGNAL -> signal >= HIGH_SIGNAL_THRESHOLD;
            case LOW_SIGNAL -> signal < HIGH_SIGNAL_THRESHOLD;
        };
    }

    @Override public String getSerializedName() { return name; }
}
