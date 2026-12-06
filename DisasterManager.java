package com.wrathofnature;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Owns every running disaster, ticks them and keeps clients in sync. Disasters are not saved: a restart ends them. */
@EventBusSubscriber(modid = WrathOfNature.MODID)
public final class DisasterManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<Disaster> ACTIVE = new ArrayList<>();
    private static final Set<ResourceKey<Level>> SYNCING = new HashSet<>();
    private static int nextId = 1;

    private DisasterManager() {}

    /** Starts a disaster; returns null when the server is already at its configured limit. */
    public static Disaster start(ServerLevel level, DisasterType type, int power, Vec3 at, Vec3 dir) {
        if (ACTIVE.size() >= Config.MAX_ACTIVE.get()) return null;
        power = Mth.clamp(power, 1, 5);

        int bx = Mth.floor(at.x), bz = Mth.floor(at.z);
        double y = at.y;
        if (level.hasChunkAt(new net.minecraft.core.BlockPos(bx, 64, bz))) y = Fx.surface(level, bx, bz);
        Vec3 pos = new Vec3(at.x, y, at.z);

        double dx = dir != null ? dir.x : level.getRandom().nextDouble() - 0.5;
        double dz = dir != null ? dir.z : level.getRandom().nextDouble() - 0.5;
        if (dx * dx + dz * dz < 1.0e-6) dx = 1.0;

        int id = nextId++;
        Disaster d = switch (type) {
            case TORNADO -> new Tornado(id, level, power, pos);
            case EARTHQUAKE -> new Earthquake(id, level, power, pos);
            case TSUNAMI -> new Tsunami(id, level, power, pos, dx, dz);
            case STORM -> new Storm(id, level, power, pos);
        };
        ACTIVE.add(d);

        Component msg = Component.translatable("msg." + WrathOfNature.MODID + ".start." + type.key, power);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(pos.x, pos.y, pos.z) < 500.0 * 500.0) p.displayClientMessage(msg, true);
        }
        return d;
    }

    public static int stopAll() {
        int n = ACTIVE.size();
        for (Disaster d : new ArrayList<>(ACTIVE)) d.finish();
        return n;
    }

    public static List<Disaster> active() {
        return ACTIVE;
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ResourceKey<Level> key = level.dimension();
        if (ACTIVE.isEmpty() && !SYNCING.contains(key)) return;

        List<SyncPayload.Entry> visuals = new ArrayList<>();
        for (Iterator<Disaster> it = ACTIVE.iterator(); it.hasNext();) {
            Disaster d = it.next();
            if (d.level != level) continue;
            try {
                d.tickOnce();
            } catch (Throwable t) {
                LOGGER.error("Disaster {} #{} crashed and was stopped", d.type.key, d.id, t);
                d.finish();
            }
            if (d.isFinished()) {
                it.remove();
                continue;
            }
            visuals.add(d.visual());
        }

        if (level.getGameTime() % 2 == 0) {
            if (!visuals.isEmpty()) {
                SYNCING.add(key);
                PacketDistributor.sendToPlayersInDimension(level, new SyncPayload(visuals));
            } else if (SYNCING.remove(key)) {
                PacketDistributor.sendToPlayersInDimension(level, new SyncPayload(List.of()));
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE.clear();
        SYNCING.clear();
    }
}
