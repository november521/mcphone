package com.november.mcphone.feature.reader.client.mixin;

import com.november.mcphone.feature.reader.client.source.BookSources;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Exercise the real callback without requiring a game, world or Modonomicon on the test classpath. */
public final class ModonomiconPreviewTest {
    public static void main(String[] args) throws ReflectiveOperationException {
        var callback = ModonomiconProjectionMixin.class.getDeclaredMethod("mcphone$onProjection", CallbackInfo.class);
        var injection = callback.getAnnotation(Inject.class);
        if (injection.require() != 0 || !List.of(injection.method()).containsAll(
                List.of("handleButtonVisualize", "handleButtonVisualizeLayers"))) {
            throw new AssertionError("Support both projection buttons without requiring either");
        }

        var field = BookSources.class.getDeclaredField("MODONOMICON");
        field.setAccessible(true);
        var source = field.get(null);
        var pending = source.getClass().getDeclaredField("pendingReturn");
        pending.setAccessible(true);
        var constructor = pending.getType().getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        // No Minecraft objects are needed. The callback must discard the whole return target untouched.
        pending.set(source, constructor.newInstance(null, null, null));
        callback.setAccessible(true);
        var renderer = new ModonomiconProjectionMixin() {};
        callback.invoke(renderer, new CallbackInfo("handleButtonVisualize", false));
        if (pending.get(source) != null) throw new AssertionError("Projection would reopen the phone");
        callback.invoke(renderer, new CallbackInfo("handleButtonVisualizeLayers", false));
        if (pending.get(source) != null) throw new AssertionError("Standalone projection created a return target");
        System.out.println("ModonomiconPreviewTest passed");
    }
}
