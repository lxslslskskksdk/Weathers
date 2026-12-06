package com.wrathofnature;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue BLOCK_DAMAGE = B
            .comment("Disasters destroy blocks (rip them out, carve fissures, sweep them away). Turn off for a visual-only mode.")
            .define("blockDamage", true);
    public static final ModConfigSpec.BooleanValue ENTITY_DAMAGE = B
            .comment("Disasters hurt creatures and players. Entities are still pushed around when off.")
            .define("entityDamage", true);
    public static final ModConfigSpec.BooleanValue DEBRIS_DROPS = B
            .comment("Flung blocks drop items when they break instead of just vanishing.")
            .define("debrisDrops", false);
    public static final ModConfigSpec.BooleanValue QUAKE_LAVA = B
            .comment("Strong earthquakes (power 4+) expose lava at the bottom of their fissures.")
            .define("quakeLava", true);
    public static final ModConfigSpec.BooleanValue FORCE_WEATHER = B
            .comment("Tornadoes and storms switch the weather to a thunderstorm.")
            .define("forceWeather", true);
    public static final ModConfigSpec.IntValue MAX_BLOCK_OPS = B
            .comment("Upper limit of block operations one disaster may do per tick (performance valve).")
            .defineInRange("maxBlockOpsPerTick", 120, 1, 2000);
    public static final ModConfigSpec.IntValue MAX_DEBRIS = B
            .comment("How many flying block entities one disaster may keep alive at a time.")
            .defineInRange("maxDebrisPerDisaster", 160, 0, 2000);
    public static final ModConfigSpec.IntValue MAX_ACTIVE = B
            .comment("How many disasters may run at the same time on the server.")
            .defineInRange("maxActiveDisasters", 6, 1, 32);
    public static final ModConfigSpec.DoubleValue DAMAGE_MULT = B
            .comment("Multiplier for all damage dealt to creatures.")
            .defineInRange("damageMultiplier", 1.0, 0.0, 10.0);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
