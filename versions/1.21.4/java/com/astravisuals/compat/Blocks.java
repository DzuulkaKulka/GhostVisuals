package com.astravisuals.compat;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogParameters;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/** The blocks of numbers that the newest game gives to every shader, filled from what this game knows. */
final class Blocks {
    private static final Map<String, Blocks> ALL = new HashMap<>();
    private static final ByteBuffer NEXT = MemoryUtil.memCalloc(256);
    private static final float FAR = 1e9f;

    private final GpuBuffer buffer = new GpuBuffer(256);
    private final ByteBuffer sent = MemoryUtil.memCalloc(256);
    private boolean filled;

    static GpuBuffer of(String name) {
        MemoryUtil.memSet(NEXT, 0);
        NEXT.clear();
        switch (name) {
            case "DynamicTransforms" -> {
                RenderSystem.getModelViewMatrix().get(0, NEXT);
                float[] color = RenderSystem.getShaderColor();
                for (int i = 0; i < 4; i++) NEXT.putFloat(64 + i * 4, color[i]);
                Matrix4f texture = RenderSystem.getTextureMatrix();
                texture.get(96, NEXT);
            }
            case "Projection" -> RenderSystem.getProjectionMatrix().get(0, NEXT);
            case "Fog" -> {
                FogParameters fog = RenderSystem.getShaderFog();
                NEXT.putFloat(0, fog.red()).putFloat(4, fog.green()).putFloat(8, fog.blue()).putFloat(12, fog.alpha());
                boolean round = fog.shape() == FogShape.SPHERE;
                boolean none = fog.start() >= fog.end();
                NEXT.putFloat(16, round && !none ? fog.start() : FAR).putFloat(20, round && !none ? fog.end() : FAR * 2);
                NEXT.putFloat(24, round || none ? FAR : fog.start()).putFloat(28, round || none ? FAR * 2 : fog.end());
                NEXT.putFloat(32, fog.end()).putFloat(36, fog.end());
            }
            case "Globals" -> {
                var window = Minecraft.getInstance().getWindow();
                NEXT.putFloat(32, window.getWidth()).putFloat(36, window.getHeight());
                NEXT.putFloat(40, 1).putFloat(44, RenderSystem.getShaderGameTime());
            }
            default -> {
                return null;
            }
        }
        Blocks block = ALL.computeIfAbsent(name, key -> new Blocks());
        if (!block.filled || NEXT.mismatch(block.sent) >= 0) {
            MemoryUtil.memCopy(NEXT, block.sent);
            block.buffer.write(NEXT);
            block.filled = true;
        }
        return block.buffer;
    }
}
