package com.astravisuals.client.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The game's own skin cleanup: converts old 64x32 skins and fixes the see-through base layer. */
@Mixin(SkinTextureDownloader.class)
public interface SkinProcessInvoker {
    @Invoker("processLegacySkin")
    static NativeImage ghostvisuals$process(NativeImage image, String url) {
        throw new AssertionError();
    }
}
