package com.wrathofnature.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/**
 * Translucent, unlit, double-sided colour quads that do not write depth. That lets several layers of "smoke"
 * and water blend into each other without the hard cut-outs a depth-writing type would give.
 * (Extends RenderStateShard only to reach its protected state constants.)
 */
public final class WrathRenderTypes extends RenderStateShard {
    private WrathRenderTypes(String name, Runnable setup, Runnable clear) {
        super(name, setup, clear);
    }

    public static final RenderType SMOKE = RenderType.create(
            "wrathofnature_smoke",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            262144,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
}
