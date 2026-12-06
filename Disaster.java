package com.wrathofnature;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One running disaster. Ticked by {@link DisasterManager}; describes itself to clients through {@link #visual()}. */
public abstract class Disaster {
    public final int id;
    public final DisasterType type;
    public final ServerLevel level;
    public final int power;

    protected Vec3 pos;
    protected int age;
    protected int duration = 1200;
    protected int debris;
    protected final RandomSource rng;
    private boolean finished;

    protected Disaster(int id, DisasterType type, ServerLevel level, int power, Vec3 pos) {
        this.id = id;
        this.type = type;
        this.level = level;
        this.power = Mth.clamp(power, 1, 5);
        this.pos = pos;
        this.rng = level.getRandom();
    }

    public final void tickOnce() {
        if (finished) return;
        age++;
        tick();
        if (age >= duration) finish();
    }

    public final boolean isFinished() {
        return finished;
    }

    public final void finish() {
        if (!finished) {
            finished = true;
            onEnd();
        }
    }

    protected void onEnd() {}

    protected abstract void tick();

    /** What clients need to draw this disaster. */
    public abstract SyncPayload.Entry visual();

    public Vec3 position() {
        return pos;
    }

    public int age() {
        return age;
    }

    public int duration() {
        return duration;
    }

    /** 0..1: ramps up at the start and fades out at the end. */
    protected double envelope() {
        double up = Math.min(1.0, age / (duration * 0.12 + 1));
        double down = Math.min(1.0, (duration - age) / (duration * 0.2 + 1));
        return Mth.clamp(Math.min(up, down), 0.0, 1.0);
    }

    protected boolean affects(Entity e) {
        if (e.isRemoved() || e.isPassenger()) return false;
        if (e instanceof Player p) return !p.isSpectator() && !p.isCreative();
        return e instanceof LivingEntity || e instanceof FallingBlockEntity || e instanceof ItemEntity;
    }

    /** Cheap periodic recount of this disaster's flying blocks, so it can stay under the config cap. */
    protected void refreshDebris(AABB box) {
        if (age % 10 == 1) debris = level.getEntitiesOfClass(FallingBlockEntity.class, box).size();
    }

    /** Tears a block out of the world: soft ones just vanish, solid ones become flying debris. */
    protected void rip(BlockPos p, BlockState st, Vec3 v) {
        float hard = st.getDestroySpeed(level, p);
        if (hard <= 0.05f || debris >= Config.MAX_DEBRIS.get()) {
            level.removeBlock(p, false);
            return;
        }
        FallingBlockEntity fb = FallingBlockEntity.fall(level, p, st);
        fb.setDeltaMovement(v);
        fb.hurtMarked = true;
        fb.dropItem = Config.DEBRIS_DROPS.get();
        debris++;
    }

    protected void lightning(double x, double z) {
        if (!level.hasChunkAt(BlockPos.containing(x, 64, z))) return;
        int y = Fx.top(level, Mth.floor(x), Mth.floor(z));
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(x, y, z);
        level.addFreshEntity(bolt);
    }

    protected float dmg(double base) {
        return (float) (base * Config.DAMAGE_MULT.get());
    }
}
