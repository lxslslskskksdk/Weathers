package com.wrathofnature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A wandering funnel. Pulls creatures into a spiral and lifts them, peels roofs and trees off layer by layer and
 * throws the blocks around as debris. Power 1..5 is roughly EF1..EF5.
 */
public final class Tornado extends Disaster {
    private final double baseRadius;
    private final double baseHeight;
    private final double speed;
    private double heading;
    private double radius;
    private double height;

    public Tornado(int id, ServerLevel level, int power, Vec3 pos) {
        super(id, DisasterType.TORNADO, level, power, pos);
        this.baseRadius = 3.0 + this.power * 2.6;      // 5.6 .. 16 blocks
        this.baseHeight = 28.0 + this.power * 14.0;    // 42 .. 98 blocks
        this.speed = 0.16 + this.power * 0.035;        // blocks per tick (3.5 .. 6.7 per second)
        this.duration = (60 + this.power * 30) * 20;   // 1.5 .. 3.5 minutes
        this.heading = rng.nextDouble() * Math.PI * 2;
        this.radius = baseRadius;
        this.height = baseHeight;
        if (Config.FORCE_WEATHER.get()) level.setWeatherParameters(0, duration, true, true);
    }

    @Override
    protected void tick() {
        // the funnel forms at the start and ropes out at the end
        double fade = Mth.clamp(Math.min(age / 100.0, (duration - age) / 200.0), 0.05, 1.0);
        radius = baseRadius * (0.35 + 0.65 * fade);
        height = baseHeight * (0.30 + 0.70 * fade);

        move();
        pullEntities();
        if (Config.BLOCK_DAMAGE.get()) ripBlocks();
        effects();
    }

    private void move() {
        heading += (rng.nextDouble() - 0.5) * 0.05;
        double nx = pos.x + Math.cos(heading) * speed;
        double nz = pos.z + Math.sin(heading) * speed;
        if (!level.hasChunkAt(BlockPos.containing(nx, 64, nz))) {
            heading += Math.PI * 0.5; // turn away from unloaded land
            return;
        }
        double ty = Fx.surface(level, Mth.floor(nx), Mth.floor(nz));
        pos = new Vec3(nx, pos.y + (ty - pos.y) * 0.25, nz);
    }

    private void pullEntities() {
        double reach = radius * 3.2;
        AABB box = new AABB(pos.x - reach, pos.y - 3, pos.z - reach, pos.x + reach, pos.y + height, pos.z + reach);
        refreshDebris(box);

        double maxHoriz = 1.2 + power * 0.2;
        double maxUp = 0.7 + power * 0.15;

        for (Entity e : level.getEntities((Entity) null, box, x -> true)) {
            if (!affects(e)) continue;
            double dx = pos.x - e.getX();
            double dz = pos.z - e.getZ();
            double d = Math.sqrt(dx * dx + dz * dz);
            double h = e.getY() - pos.y;
            double rAt = radius * (0.30 + 0.70 * Mth.clamp(h / height, 0.0, 1.0)); // funnel radius at that height
            double reachAt = rAt * 3.0;
            if (d > reachAt) continue;

            double nx = d < 1.0e-3 ? 0 : dx / d;
            double nz = d < 1.0e-3 ? 0 : dz / d;
            double f = 1.0 - d / reachAt;
            double mass = Mth.clamp(Math.sqrt(e.getBbWidth() * e.getBbWidth() * e.getBbHeight()), 1.0, 3.5);
            double k = f / mass;

            double inward = d > rAt * 0.6 ? 0.045 * (power + 1) * k : -0.02 * k;
            double tangent = 0.06 * (1 + power * 0.45) * k;

            Vec3 m = e.getDeltaMovement();
            double vx = m.x * 0.88 + nx * inward - nz * tangent;
            double vz = m.z * 0.88 + nz * inward + nx * tangent;
            double vy = m.y;
            if (d < rAt * 1.6) vy += (0.05 + 0.028 * power) * k + 0.04;

            double hs = Math.sqrt(vx * vx + vz * vz);
            if (hs > maxHoriz) {
                vx *= maxHoriz / hs;
                vz *= maxHoriz / hs;
            }
            vy = Math.min(vy, maxUp);
            e.setDeltaMovement(vx, vy, vz);
            e.hurtMarked = true;

            if (d < rAt * 1.1 && age % 10 == 0 && Config.ENTITY_DAMAGE.get() && e instanceof LivingEntity) {
                e.hurt(level.damageSources().flyIntoWall(), dmg(1.0 + power * 1.2));
            }
        }
    }

    /** Peels from the top down, so roofs and treetops go first and the ground is only scarred by strong tornadoes. */
    private void ripBlocks() {
        int attempts = Math.min(Config.MAX_BLOCK_OPS.get(), 5 + power * 4);
        double maxHardness = 0.5 + power * 0.9;
        for (int i = 0; i < attempts; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            double r = radius * 1.3 * Math.sqrt(rng.nextDouble());
            int x = Mth.floor(pos.x + Math.cos(a) * r);
            int z = Mth.floor(pos.z + Math.sin(a) * r);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;

            int depth = rng.nextInt(1 + power * 2);
            BlockPos bp = new BlockPos(x, Fx.top(level, x, z) - 1 - depth, z);
            BlockState st = level.getBlockState(bp);
            if (!Fx.breakable(level, bp, st, maxHardness)) continue;
            if (Fx.isGround(st) && !(power >= 4 && depth == 0 && rng.nextInt(6) == 0)) continue;

            double rx = x + 0.5 - pos.x;
            double rz = z + 0.5 - pos.z;
            double d = Math.max(0.5, Math.sqrt(rx * rx + rz * rz));
            double nx = rx / d;
            double nz = rz / d;
            Vec3 v = new Vec3(-nz * (0.45 + 0.05 * power) - nx * 0.2, 0.55 + 0.1 * power, nx * (0.45 + 0.05 * power) - nz * 0.2);
            rip(bp, st, v);
        }
    }

    private void effects() {
        if (age % 2 == 0) {
            BlockState ground = level.getBlockState(BlockPos.containing(pos).below());
            if (ground.isAir()) ground = Blocks.DIRT.defaultBlockState();
            Fx.puff(level, new BlockParticleOption(ParticleTypes.BLOCK, ground), pos.x, pos.y + 0.5, pos.z,
                    10 + power * 3, radius * 0.7, 0.4, radius * 0.7, 0.25);
            Fx.puff(level, ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 1.0, pos.z, 3, radius * 0.5, 0.5, radius * 0.5, 0.1);
        }
        if (age % 8 == 0) {
            Fx.sound(level, pos.x, pos.y + 10, pos.z, "entity.ender_dragon.flap", SoundSource.WEATHER, 6.0f + power, 0.45f + rng.nextFloat() * 0.1f);
        }
        if (age % 140 == 0) {
            Fx.sound(level, pos.x, pos.y + 20, pos.z, "entity.lightning_bolt.thunder", SoundSource.WEATHER, 8.0f, 0.5f);
        }
        if (power >= 3 && rng.nextInt(120) == 0) {
            lightning(pos.x + (rng.nextDouble() - 0.5) * radius * 6, pos.z + (rng.nextDouble() - 0.5) * radius * 6);
        }
    }

    @Override
    public SyncPayload.Entry visual() {
        return new SyncPayload.Entry(id, type.ordinal(), pos.x, pos.y, pos.z,
                (float) (Math.cos(heading) * speed), (float) (Math.sin(heading) * speed),
                (float) radius, (float) height, power,
                (float) Math.cos(heading), (float) Math.sin(heading), 0.0f);
    }
}
