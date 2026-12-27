package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.GameFont;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.function.Predicate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPackResourceManager.class)
abstract class GameFontMixin {
    @Unique private volatile Resource ghost$sheet;
    @Unique private volatile String ghost$path;

    @Inject(method = "listResourceStacks", at = @At("RETURN"), cancellable = true)
    private void ghost$font(String folder, Predicate<Identifier> filter,
            CallbackInfoReturnable<Map<Identifier, List<Resource>>> cir) {
        if (!"font".equals(folder)) return;
        var sheet = GameFont.sheet();
        if (sheet == null) return;
        var key = Identifier.fromNamespaceAndPath("minecraft", "font/default.json");
        var stack = cir.getReturnValue().get(key);
        if (stack == null || stack.isEmpty()) return;
        var source = stack.get(0).source();
        ghost$path = sheet.path();
        ghost$sheet = new Resource(source, () -> new ByteArrayInputStream(sheet.data()));
        var providers = new ArrayList<>(stack);
        providers.add(new Resource(source, () -> new ByteArrayInputStream(sheet.json())));
        var result = new LinkedHashMap<>(cir.getReturnValue());
        result.put(key, providers);
        cir.setReturnValue(result);
    }

    @Inject(method = "getResource", at = @At("HEAD"), cancellable = true)
    private void ghost$image(Identifier id, CallbackInfoReturnable<Optional<Resource>> cir) {
        if (ghost$sheet != null && "ghostvisuals".equals(id.getNamespace())
                && id.getPath().equals(ghost$path))
            cir.setReturnValue(Optional.of(ghost$sheet));
    }
}
