package com.november.mcphone.feature.reader.client.source;

import java.lang.reflect.Method;

/** Only the projected structure and display mode are stable while the player looks around. */
record ModonomiconPreview(Object multiblock, boolean layerByLayer) {
    private static final String PACKAGE = "com.klikli_dev.modonomicon.";
    private static final String BUTTON = PACKAGE + "client.gui.book.button.";
    private static final ModonomiconPreview NONE = new ModonomiconPreview(null, false);
    private static final Reader READER = resolve();

    interface Reader {
        ModonomiconPreview read() throws ReflectiveOperationException;
    }

    // null means an unsupported or failing API, distinct from a known inactive preview.
    static ModonomiconPreview capture() {
        try {
            return READER.read();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    static boolean wasAction(ModonomiconPreview before, ModonomiconPreview after, String focusedWidget) {
        if (before == null || after == null) return false;
        if (after.multiblock == null) {
            // A completed build can disappear on its own. Only a button press toggles it off.
            return before.multiblock != null && ((BUTTON + "VisualizeButton").equals(focusedWidget)
                    || (BUTTON + "VisualizeLayersButton").equals(focusedWidget));
        }
        // Modonomicon creates new preview data on every query but reuses the multiblock itself.
        return before.multiblock != after.multiblock || before.layerByLayer != after.layerByLayer;
    }

    private static Reader resolve() {
        try {
            return fromApi(Class.forName(PACKAGE + "api.ModonomiconAPI"));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Older versions only expose the active flag and structure on the client renderer.
        }
        try {
            return fromRenderer(Class.forName(PACKAGE + "client.render.MultiblockPreviewRenderer"));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return () -> null;
        }
    }

    static Reader fromApi(Class<?> api) throws ReflectiveOperationException {
        Method get = api.getMethod("get");
        Method current = api.getMethod("getCurrentPreviewMultiblock");
        Class<?> data = current.getReturnType();
        Method block = data.getMethod("multiblock");
        Method layers = findLayerMode(data);
        return () -> {
            Object preview = current.invoke(get.invoke(null));
            return preview == null ? NONE : new ModonomiconPreview(block.invoke(preview),
                    layers != null && Boolean.TRUE.equals(layers.invoke(preview)));
        };
    }

    private static Method findLayerMode(Class<?> data) {
        try {
            return data.getMethod("layerByLayer");
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    static Reader fromRenderer(Class<?> renderer) throws ReflectiveOperationException {
        var active = renderer.getField("hasMultiblock");
        Method block = renderer.getMethod("getMultiblock");
        // getMultiblock() can retain the previous structure even after cancellation.
        return () -> active.getBoolean(null) ? new ModonomiconPreview(block.invoke(null), false) : NONE;
    }
}
