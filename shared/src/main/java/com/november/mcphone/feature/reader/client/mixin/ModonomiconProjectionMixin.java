package com.november.mcphone.feature.reader.client.mixin;

import com.november.mcphone.feature.reader.client.source.BookSources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the native action itself. Focus and preview state can change without a button press. */
@Pseudo
@Mixin(targets = "com.klikli_dev.modonomicon.client.render.page.BookMultiblockPageRenderer", remap = false)
abstract class ModonomiconProjectionMixin {
    @Inject(method = {"handleButtonVisualize", "handleButtonVisualizeLayers"}, at = @At("RETURN"), require = 0)
    private void mcphone$onProjection(CallbackInfo ci) {
        BookSources.onModonomiconProjection();
    }
}
