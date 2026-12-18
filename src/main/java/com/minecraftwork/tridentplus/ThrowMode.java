package com.minecraftwork.tridentplus;

/**
 * The two throwing modes stored on an enhanced trident.
 */
public enum ThrowMode {
    NORMAL("normal", "普通", "§f"),
    ORBIT("orbit", "环绕", "§d");

    private final String key;
    private final String label;
    private final String color;

    ThrowMode(String key, String label, String color) {
        this.key = key;
        this.label = label;
        this.color = color;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public String color() {
        return color;
    }

    public ThrowMode next() {
        return this == NORMAL ? ORBIT : NORMAL;
    }

    public static ThrowMode fromStored(String value) {
        if (value != null) {
            for (ThrowMode mode : values()) {
                if (mode.key.equalsIgnoreCase(value) || mode.name().equalsIgnoreCase(value)) {
                    return mode;
                }
            }
        }
        return NORMAL;
    }
}
