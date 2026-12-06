package com.wrathofnature;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A long, huge storm: forced thunderstorm weather, a gale that shoves everything standing under open sky,
 * frequent lightning around players and (from power 3) torn-off leaves. The dark cloud deck is drawn on the client.
 */
public final class Storm extends Disaster {
    private final double radius;
    private double windAngle;
    private int gustTimer = 100;
    private int gustLeft;

    public Storm(int id, ServerLevel level, int power, Vec3 pos) {
        super(id, DisasterType.STORM, level, power, pos);
        this.radius = 110.0 + this.power * 55.0;          // 165 .. 385 blocks
        this.duration = (120 + this.power * 60) * 20;     // 3 .. 7 minutes
        this.windAngle = rng.nextDouble() * Math.PI * 2;
    }

    @Override
    protected void tick() {
        if (Config.FORCE_WEATHER.get() && age % 400 == 1) level.setWeatherParameters(0, 1200, true, true);

        windAngle += (rng.nextDouble() - 0.5) * 0.01;
        pos = pos.add(Math.cos(windAngle) * 0.04, 0, Math.sin(windAngle) * 0.04);

        gusts();
        wind();
        lightningStrikes();
        if (Config.BLOCK_DAMAGE.get() && power >= 3) stripLeaves();
    }

    private void gusts() {
        if (gustLeft > 0) {
            gustLeft--;
            return;
        }
        if (--gustTimer <= 0) {
            gustLeft = 50 + rng.nextInt(60);
            gustTimer = 200 + rng.nextInt(300);
            for (ServerPlayer p : players()) {
                Fx.sound(level, p.getX(), p.getY() + 4, p.getZ(), "entity.ender_dragon.flap", SoundSource.WEATHER, 5.0f, 0.3f);
            }
        }
    }

    private List<ServerPlayer> players() {
        return level.players().stream().filter(p -> p.distanceToSqr(pos.x, pos.y, pos.z) <= radius * radius).toList();
    }

    private void wind() {
        double strength = (0.003 + 0.0016 * power) * (gustLeft > 0 ? 3.2 : 1.0);
        double wx = Math.cos(windAngle) * strength;
        double wz = Math.sin(windAngle) * strength;
        Set<Integer> done = new HashSet<>();
        for (ServerPlayer p : players()) {
            AABB box = p.getBoundingBox().inflate(48.0, 24.0, 48.0);
            for (Entity e : level.getEntities((Entity) null, box, x -> x instanceof LivingEntity)) {
                if (!affects(e) || !done.add(e.getId())) continue;
                if (!level.canSeeSky(e.blockPosition())) continue; // sheltered
                double mass = Mth.clamp(Math.sqrt(e.getBbWidth() * e.getBbWidth() * e.getBbHeight()), 1.0, 3.5);
                double k = (e.onGround() ? 0.6 : 1.0) / mass;
                Vec3 m = e.getDeltaMovement();
                double lift = (power >= 4 && gustLeft > 0 && !e.onGround()) ? 0.02 : 0.0;
                e.setDeltaMovement(m.x + wx * k, m.y + lift, m.z + wz * k);
                e.hurtMarked = true;
            }
        }
    }

    private void lightningStrikes() {
        if (rng.nextDouble() >= 0.0035 * power) return;
        List<ServerPlayer> near = players();
        if (near.isEmpty()) return;
        ServerPlayer p = near.get(rng.nextInt(near.size()));
        double a = rng.nextDouble() * Math.PI * 2;
        double r = rng.nextInt(20) == 0 ? 0.0 : 8.0 + rng.nextDouble() * 40.0; // rarely right on top of the player
        lightning(p.getX() + Math.cos(a) * r, p.getZ() + Math.sin(a) * r);
    }

    private void stripLeaves() {
        List<ServerPlayer> near = players();
        if (near.isEmpty()) return;
        ServerPlayer p = near.get(rng.nextInt(near.size()));
        for (int i = 0; i < power - 1; i++) {
            int x = Mth.floor(p.getX() + (rng.nextDouble() - 0.5) * 80.0);
            int z = Mth.floor(p.getZ() + (rng.nextDouble() - 0.5) * 80.0);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            int top = Fx.top(level, x, z);
            for (int y = top - 1; y > top - 5; y--) {
                BlockPos bp = new BlockPos(x, y, z);
                BlockState st = level.getBlockState(bp);
                if (st.is(BlockTags.LEAVES)) {
                    level.destroyBlock(bp, false);
                    break;
                }
            }
        }
    }

    @Override
    public SyncPayload.Entry visual() {
        return new SyncPayload.Entry(id, type.ordinal(), pos.x, pos.y, pos.z,
                (float) (Math.cos(windAngle) * 0.04), (float) (Math.sin(windAngle) * 0.04),
                (float) radius, (float) (110 + power * 10), power,
                (float) Math.cos(windAngle), (float) Math.sin(windAngle), 0.0f);
    }
}
