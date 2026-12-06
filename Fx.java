package com.wrathofnature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Small helpers shared by all disasters. */
public final class Fx {
    private Fx() {}

    /** Plays a vanilla sound by its registry path, e.g. "entity.generic.explode". Looked up by id so it works for every sound. */
    public static void sound(ServerLevel level, double x, double y, double z, String id, SoundSource src, float vol, float pitch) {
        SoundEvent ev = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.withDefaultNamespace(id));
        if (ev != null) level.playSound(null, x, y, z, ev, src, vol, pitch);
    }

    public static void puff(ServerLevel level, ParticleOptions p, double x, double y, double z, int count, double sx, double sy, double sz, double speed) {
        level.sendParticles(p, x, y, z, count, sx, sy, sz, speed);
    }

    /** Y of the first free block above the ground (leaves ignored). The column's chunk must be loaded. */
    public static int surface(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** Y of the first free block above everything, roofs and leaves included. */
    public static int top(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    /** Natural terrain that tornadoes and quakes should not simply peel away. */
    public static boolean isGround(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL);
    }

    public static boolean breakable(ServerLevel level, BlockPos pos, BlockState st, double maxHardness) {
        if (st.isAir()) return false;
        if (!st.getFluidState().isEmpty()) return false;
        if (st.hasBlockEntity()) return false;
        float h = st.getDestroySpeed(level, pos);
        return h >= 0 && h <= maxHardness;
    }
}
