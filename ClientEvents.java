package com.wrathofnature.client;

import com.wrathofnature.WrathOfNature;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Client hooks: custom geometry, camera shake and the dust/storm fog. */
@EventBusSubscriber(modid = WrathOfNature.MODID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ClientState.isEmpty()) return;
        DisasterRenderer.render(event.getPoseStack(), event.getCamera().getPosition());
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (ClientState.isEmpty() || Minecraft.getInstance().isPaused()) return;
        long now = System.nanoTime();
        Vec3 cam = event.getCamera().getPosition();
        float amp = ClientState.shake(cam.x, cam.z, now);
        if (amp < 0.001f) return;
        double t = now / 1.0e9;
        event.setPitch(event.getPitch() + (float) (noise(t, 0) * amp * 0.6));
        event.setYaw(event.getYaw() + (float) (noise(t, 1) * amp * 0.6));
        event.setRoll(event.getRoll() + (float) (noise(t, 2) * amp));
    }

    private static double noise(double t, int channel) {
        double o = channel * 1.7;
        return Math.sin(t * 41.0 + o) * 0.6 + Math.sin(t * 67.3 + o * 2.3) * 0.4;
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (ClientState.isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();
        float[] f = ClientState.fog(cam.x, cam.z, System.nanoTime());
        if (f == null) return;
        event.setRed(Mth.lerp(f[0], event.getRed(), f[1]));
        event.setGreen(Mth.lerp(f[0], event.getGreen(), f[2]));
        event.setBlue(Mth.lerp(f[0], event.getBlue(), f[3]));
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        if (ClientState.isEmpty() || event.getType() != FogType.NONE) return;
        Vec3 cam = event.getCamera().getPosition();
        float[] f = ClientState.fog(cam.x, cam.z, System.nanoTime());
        if (f == null) return;
        float k = f[0];
        float far = event.getFarPlaneDistance();
        event.setNearPlaneDistance(Mth.lerp(k, event.getNearPlaneDistance(), 0.0f));
        event.setFarPlaneDistance(Mth.lerp(k, far, Math.min(far, 70.0f)));
        event.setCanceled(true); // apply our values instead of vanilla's
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientState.clear();
    }
}
