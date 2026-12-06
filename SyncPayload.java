package com.wrathofnature;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: every active disaster of the player's dimension, a few times a second. */
public record SyncPayload(List<Entry> entries) implements CustomPacketPayload {

    public static final Type<SyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WrathOfNature.MODID, "sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> CODEC = StreamCodec.of(SyncPayload::write, SyncPayload::read);

    /**
     * @param type   ordinal of {@link DisasterType}
     * @param vx,vz  movement per tick, lets the client extrapolate smoothly
     * @param radius tornado: funnel radius; tsunami: wave thickness; quake/storm: area radius
     * @param height tornado: funnel height; tsunami: wave height; storm: cloud height above the ground
     * @param dx,dz  heading (tornado, tsunami) or wind direction (storm)
     * @param extra  tsunami: wave width; quake: current intensity 0..1
     */
    public record Entry(int id, int type, double x, double y, double z, float vx, float vz,
                        float radius, float height, float power, float dx, float dz, float extra) {}

    private static void write(RegistryFriendlyByteBuf b, SyncPayload p) {
        b.writeVarInt(p.entries.size());
        for (Entry e : p.entries) {
            b.writeVarInt(e.id);
            b.writeByte(e.type);
            b.writeDouble(e.x);
            b.writeDouble(e.y);
            b.writeDouble(e.z);
            b.writeFloat(e.vx);
            b.writeFloat(e.vz);
            b.writeFloat(e.radius);
            b.writeFloat(e.height);
            b.writeFloat(e.power);
            b.writeFloat(e.dx);
            b.writeFloat(e.dz);
            b.writeFloat(e.extra);
        }
    }

    private static SyncPayload read(RegistryFriendlyByteBuf b) {
        int n = b.readVarInt();
        List<Entry> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(new Entry(b.readVarInt(), b.readByte(), b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()));
        }
        return new SyncPayload(list);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
