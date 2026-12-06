package com.wrathofnature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A wall of water that runs in a straight line through the target. It carries creatures along, sweeps weak blocks
 * away and slowly loses height once it is over land. The water itself is drawn on the client (no real water blocks
 * are placed, so nothing is left flooded afterwards).
 */
public final class Tsunami extends Disaster {
    private static final double APPROACH = 170.0; // how far before the target the wave starts

    private final double dx;
    private final double dz;
    private final double speed;
    private final double width;
    private final double thickness;
    private final double totalLength;
    private final Vec3 start;
    private double waveHeight;
    private double travelled;
    private double baseY;
    private double curHeight;

    public Tsunami(int id, ServerLevel level, int power, Vec3 target, double dirX, double dirZ) {
        super(id, DisasterType.TSUNAMI, level, power, target);
        double n = Math.sqrt(dirX * dirX + dirZ * dirZ);
        this.dx = dirX / n;
        this.dz = dirZ / n;
        this.speed = 0.6 + this.power * 0.12;           // 0.72 .. 1.2 blocks per tick
        this.width = 60.0 + this.power * 36.0;          // 96 .. 240 blocks
        this.thickness = 10.0 + this.power * 2.0;
        this.waveHeight = 8.0 + this.power * 6.0;       // 14 .. 38 blocks
        this.totalLength = APPROACH + 140.0 + this.power * 70.0;
        this.start = target.subtract(dx * APPROACH, 0, dz * APPROACH);
        this.duration = (int) (totalLength / speed) + 60;
        this.baseY = target.y;
        this.pos = new Vec3(start.x, baseY, start.z);
    }

    @Override
    protected void tick() {
        travelled += speed;
        double nx = start.x + dx * travelled;
        double nz = start.z + dz * travelled;
        boolean loaded = level.hasChunkAt(BlockPos.containing(nx, 64, nz));
        if (loaded) {
            double ty = Fx.surface(level, Mth.floor(nx), Mth.floor(nz));
            baseY += (ty - baseY) * 0.15;
        }
        pos = new Vec3(nx, baseY, nz);

        boolean overWater = loaded && !level.getBlockState(BlockPos.containing(nx, baseY - 1, nz)).getFluidState().isEmpty();
        if (!overWater && age > 80) waveHeight *= 0.9990; // loses energy on land
        curHeight = waveHeight * Math.min(1.0, age / 80.0);
        if (curHeight < 3.0 || travelled >= totalLength) {
            finish();
            return;
        }

        if (age % 2 == 0) pushEntities();
        if (Config.BLOCK_DAMAGE.get() && loaded) sweepBlocks();
        effects();
    }

    private void pushEntities() {
        double half = width / 2.0;
        double br = Math.sqrt(half * half + thickness * thickness) + 2.0;
        AABB box = new AABB(pos.x - br, baseY - 6, pos.z - br, pos.x + br, baseY + curHeight + 4, pos.z + br);
        refreshDebris(box);

        for (Entity e : level.getEntities((Entity) null, box, x -> true)) {
            if (!affects(e)) continue;
            double rx = e.getX() - pos.x;
            double rz = e.getZ() - pos.z;
            double along = rx * dx + rz * dz;
            double across = -rx * dz + rz * dx;
            if (Math.abs(across) > half || along < -thickness * 0.5 || along > thickness * 0.5) continue;
            double h = e.getY() - baseY;
            if (h < -3 || h > curHeight) continue;

            Vec3 m = e.getDeltaMovement();
            double carry = speed * 1.25;
            double vx = Mth.lerp(0.35, m.x, dx * carry);
            double vz = Mth.lerp(0.35, m.z, dz * carry);
            double vy = Mth.clamp(m.y * 0.6 + (curHeight * 0.35 - h) * 0.01, -0.2, 0.35);
            e.setDeltaMovement(vx, vy, vz);
            e.hurtMarked = true;
            e.fallDistance = 0.0f;

            if (age % 10 == 0 && Config.ENTITY_DAMAGE.get() && e instanceof LivingEntity) {
                e.hurt(level.damageSources().drown(), dmg(1.0 + power * 0.8));
            }
        }
    }

    /** Strips the leading edge of the wave across its whole width: weak blocks are washed away as debris. */
    private void sweepBlocks() {
        double half = width / 2.0;
        double front = thickness * 0.5;
        int reach = (int) Math.min(curHeight, 6 + power * 4);
        double maxHardness = 0.4 + power * 0.9;
        int step = width > 140 ? 2 : 1;
        int ops = 0;
        int cap = Config.MAX_BLOCK_OPS.get();
        Vec3 v = new Vec3(dx * speed * 1.4, 0.25, dz * speed * 1.4);

        for (int u = (int) -half; u <= half && ops < cap; u += step) {
            for (int band = 0; band < 2 && ops < cap; band++) {
                double along = front - band * speed * 1.5;
                int bx = Mth.floor(pos.x + dx * along - dz * u);
                int bz = Mth.floor(pos.z + dz * along + dx * u);
                if (!level.hasChunkAt(new BlockPos(bx, 64, bz))) continue;
                int hi = Math.min(Fx.top(level, bx, bz) - 1, (int) baseY + reach);
                int lo = Math.max((int) baseY - 1, level.getMinBuildHeight());
                for (int y = hi; y > hi - 10 && y >= lo; y--) {
                    BlockPos bp = new BlockPos(bx, y, bz);
                    BlockState st = level.getBlockState(bp);
                    if (!Fx.breakable(level, bp, st, maxHardness) || Fx.isGround(st)) continue;
                    rip(bp, st, v);
                    ops++;
                }
            }
        }
    }

    private void effects() {
        double half = width / 2.0;
        if (age % 2 == 0) {
            for (int i = 0; i < 14; i++) {
                double u = (rng.nextDouble() - 0.5) * width;
                double x = pos.x + dx * thickness * 0.5 - dz * u;
                double z = pos.z + dz * thickness * 0.5 + dx * u;
                double y = baseY + curHeight * (0.55 + 0.4 * rng.nextDouble());
                Fx.puff(level, ParticleTypes.SPLASH, x, y, z, 6, 2.0, 1.5, 2.0, 0.4);
                if (i % 3 == 0) Fx.puff(level, ParticleTypes.FALLING_WATER, x, y, z, 4, 2.0, 1.0, 2.0, 0.1);
            }
        }
        if (age % 10 == 0) {
            Fx.sound(level, pos.x, baseY + 4, pos.z, "entity.generic.splash", SoundSource.WEATHER, 10.0f, 0.35f + rng.nextFloat() * 0.1f);
        }
        // tolling warning while the wave is still far away
        if (age < 140 && age % 40 == 1) {
            Component warn = Component.translatable("msg." + WrathOfNature.MODID + ".tsunami_warning");
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(pos.x + dx * APPROACH, pos.y, pos.z + dz * APPROACH) < 450.0 * 450.0) {
                    Fx.sound(level, p.getX(), p.getY(), p.getZ(), "block.bell.use", SoundSource.MASTER, 3.0f, 0.6f);
                    if (age == 1) p.displayClientMessage(warn, false);
                }
            }
        }
    }

    @Override
    public SyncPayload.Entry visual() {
        return new SyncPayload.Entry(id, type.ordinal(), pos.x, baseY, pos.z,
                (float) (dx * speed), (float) (dz * speed),
                (float) thickness, (float) curHeight, power,
                (float) dx, (float) dz, (float) width);
    }
}
