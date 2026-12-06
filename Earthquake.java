package com.wrathofnature;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The ground shakes (camera shake is done on the client), fissures tear open outwards from the epicentre,
 * and anything built from weak blocks starts to crumble from the top.
 */
public final class Earthquake extends Disaster {
    private record Fissure(double dx, double dz, int length, int width, int depth, double phase) {}

    private final double radius;
    private final List<Fissure> fissures = new ArrayList<>();
    private final int[] opened;

    public Earthquake(int id, ServerLevel level, int power, Vec3 pos) {
        super(id, DisasterType.EARTHQUAKE, level, power, pos);
        this.radius = 30.0 + this.power * 18.0;          // 48 .. 120 blocks
        this.duration = (12 + this.power * 5) * 20;      // 17 .. 37 seconds
        int count = 1 + this.power / 2;                  // 1 .. 3 fissures
        double a0 = rng.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double a = a0 + i * (Math.PI * 2 / count) + (rng.nextDouble() - 0.5) * 0.8;
            fissures.add(new Fissure(Math.cos(a), Math.sin(a),
                    (int) (radius * (0.7 + 0.3 * rng.nextDouble())),
                    1 + this.power / 2,
                    6 + this.power * 3,
                    rng.nextDouble() * 6.28));
        }
        this.opened = new int[count];
        Fx.sound(level, pos.x, pos.y, pos.z, "entity.generic.explode", SoundSource.BLOCKS, 10.0f, 0.4f);
    }

    @Override
    protected void tick() {
        double env = envelope();
        AABB box = new AABB(pos.x - radius, pos.y - 6, pos.z - radius, pos.x + radius, pos.y + 40, pos.z + radius);
        refreshDebris(box);

        if (Config.BLOCK_DAMAGE.get()) {
            openFissures();
            collapse(env);
        }
        shakeCreatures(box, env);
        effects(env);
    }

    private void openFissures() {
        double progress = Math.min(1.0, age / (duration * 0.55));
        for (int f = 0; f < fissures.size(); f++) {
            Fissure fi = fissures.get(f);
            int target = (int) (fi.length * progress);
            int guard = 0;
            while (opened[f] < target && guard++ < 4) {
                carve(fi, opened[f]);
                opened[f]++;
            }
        }
    }

    private void carve(Fissure fi, int i) {
        double wobble = Math.sin(i * 0.15 + fi.phase) * 3.0 + Math.sin(i * 0.41 + fi.phase * 2.0) * 1.2;
        double px = -fi.dz;
        double pz = fi.dx;
        double cx = pos.x + fi.dx * i + px * wobble;
        double cz = pos.z + fi.dz * i + pz * wobble;
        double taper = 1.0 - 0.65 * Math.pow(i / (double) fi.length, 2);
        int depth = Math.max(3, (int) (fi.depth * taper));
        int half = Math.max(0, (int) Math.round(fi.width * taper / 2.0));

        for (int k = -half; k <= half; k++) {
            int x = Mth.floor(cx + px * k);
            int z = Mth.floor(cz + pz * k);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            int sy = Fx.surface(level, x, z);
            int d = depth - (half > 0 && Math.abs(k) == half ? 2 : 0); // shallower, sloped edges
            for (int dy = 0; dy <= d; dy++) {
                BlockPos bp = new BlockPos(x, sy - 1 - dy, z);
                BlockState st = level.getBlockState(bp);
                if (st.isAir() || st.hasBlockEntity() || !st.getFluidState().isEmpty()) continue;
                if (st.getDestroySpeed(level, bp) < 0) break; // bedrock and friends
                if (dy == d && power >= 4 && Config.QUAKE_LAVA.get() && rng.nextInt(3) == 0) {
                    level.setBlock(bp, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
                } else {
                    level.setBlock(bp, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
            // whatever stood on the ground above the crack: grass, flowers, snow layers
            BlockPos above = new BlockPos(x, sy, z);
            BlockState up = level.getBlockState(above);
            if (!up.isAir() && up.getDestroySpeed(level, above) == 0.0f) level.removeBlock(above, false);
        }

        if (i % 3 == 0) {
            BlockState g = level.getBlockState(BlockPos.containing(cx, Fx.surface(level, Mth.floor(cx), Mth.floor(cz)) - 1, cz));
            if (!g.isAir()) {
                Fx.puff(level, new BlockParticleOption(ParticleTypes.BLOCK, g), cx, pos.y + 1.0, cz, 18, 1.5, 0.6, 1.5, 0.15);
            }
        }
        if (i % 10 == 0) Fx.sound(level, cx, pos.y, cz, "block.gravel.break", SoundSource.BLOCKS, 8.0f, 0.4f);
    }

    /** Weak blocks (wood, bricks, glass, leaves) near the epicentre shake loose, starting with the highest ones. */
    private void collapse(double env) {
        int attempts = (int) Math.min(Config.MAX_BLOCK_OPS.get(), Math.round((2 + power * 3) * env));
        double maxHardness = 0.8 + power * 1.1;
        for (int i = 0; i < attempts; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            double r = radius * Math.pow(rng.nextDouble(), 1.4);
            int x = Mth.floor(pos.x + Math.cos(a) * r);
            int z = Mth.floor(pos.z + Math.sin(a) * r);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            BlockPos bp = new BlockPos(x, Fx.top(level, x, z) - 1 - rng.nextInt(3), z);
            BlockState st = level.getBlockState(bp);
            if (!Fx.breakable(level, bp, st, maxHardness) || Fx.isGround(st)) continue;
            rip(bp, st, new Vec3((rng.nextDouble() - 0.5) * 0.2, 0.05, (rng.nextDouble() - 0.5) * 0.2));
        }
    }

    private void shakeCreatures(AABB box, double env) {
        if (age % 4 != 0) return;
        for (Entity e : level.getEntities((Entity) null, box, x -> true)) {
            if (!(e instanceof LivingEntity) || !affects(e) || !e.onGround()) continue;
            double dx = e.getX() - pos.x;
            double dz = e.getZ() - pos.z;
            double falloff = 1.0 - Math.sqrt(dx * dx + dz * dz) / radius;
            if (falloff <= 0) continue;
            if (rng.nextDouble() < 0.35 * env * falloff * (0.5 + power * 0.25)) {
                Vec3 m = e.getDeltaMovement();
                double s = 0.05 * power * falloff;
                e.setDeltaMovement(m.x + (rng.nextDouble() - 0.5) * s, 0.18 + 0.03 * power, m.z + (rng.nextDouble() - 0.5) * s);
                e.hurtMarked = true;
            }
        }
    }

    private void effects(double env) {
        if (age % 3 == 0) {
            for (int i = 0; i < 3; i++) {
                double a = rng.nextDouble() * Math.PI * 2;
                double r = radius * Math.sqrt(rng.nextDouble());
                int x = Mth.floor(pos.x + Math.cos(a) * r);
                int z = Mth.floor(pos.z + Math.sin(a) * r);
                if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
                int y = Fx.surface(level, x, z);
                BlockState g = level.getBlockState(new BlockPos(x, y - 1, z));
                if (g.isAir()) continue;
                Fx.puff(level, new BlockParticleOption(ParticleTypes.BLOCK, g), x + 0.5, y + 0.3, z + 0.5, 10, 0.8, 0.2, 0.8, 0.12);
            }
        }
        if (age % 12 == 0) {
            Fx.sound(level, pos.x, pos.y, pos.z, "ambient.cave", SoundSource.AMBIENT, 10.0f, 0.5f);
            Fx.sound(level, pos.x, pos.y, pos.z, "block.gravel.break", SoundSource.BLOCKS, (float) (6.0 + 6.0 * env), 0.35f);
        }
    }

    @Override
    public SyncPayload.Entry visual() {
        return new SyncPayload.Entry(id, type.ordinal(), pos.x, pos.y, pos.z, 0f, 0f,
                (float) radius, 0f, power, 0f, 0f, (float) envelope());
    }
}
