package com.wrathofnature;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public enum DisasterType {
    TORNADO("tornado"),
    EARTHQUAKE("earthquake"),
    TSUNAMI("tsunami"),
    STORM("storm");

    public final String key;

    DisasterType(String key) {
        this.key = key;
    }

    public static DisasterType byKey(String s) {
        String k = s.toLowerCase(Locale.ROOT);
        for (DisasterType t : values()) {
            if (t.key.equals(k)) return t;
        }
        return null;
    }

    public static List<String> keys() {
        return Arrays.stream(values()).map(t -> t.key).toList();
    }
}
