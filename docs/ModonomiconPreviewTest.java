package com.november.mcphone.feature.reader.client.source;

/** Exercises both optional Modonomicon API shapes without loading Minecraft or a mod. */
public final class ModonomiconPreviewTest {
    private static final String BUTTON = "com.klikli_dev.modonomicon.client.gui.book.button.Visualize";
    private static final Object ALTAR = new String("altar");
    private static final Object OTHER = new String("altar"); // equal value, different native structure

    public record Preview(Object multiblock, int anchor) {}
    public record Layers(Object multiblock, boolean layerByLayer) {}

    public static class Api {
        static Preview current;
        public static Api get() { return new Api(); }
        public Preview getCurrentPreviewMultiblock() { return current; }
    }

    public static class LayerApi {
        public static LayerApi get() { return new LayerApi(); }
        public Layers getCurrentPreviewMultiblock() { return new Layers(ALTAR, true); }
    }

    public static class LegacyRenderer {
        public static boolean hasMultiblock;
        public static Object getMultiblock() { return ALTAR; }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        var api = ModonomiconPreview.fromApi(Api.class);
        var none = api.read();
        check(!ModonomiconPreview.wasAction(none, api.read(), null), "ordinary exit");
        Api.current = new Preview(ALTAR, 1);
        var active = api.read();
        check(ModonomiconPreview.wasAction(none, active, null), "start projection");
        Api.current = new Preview(ALTAR, 2);
        check(!ModonomiconPreview.wasAction(active, api.read(), BUTTON + "Button"),
                "looking around or focusing a button does not start a new projection");
        Api.current = new Preview(OTHER, 2);
        check(ModonomiconPreview.wasAction(active, api.read(), null), "switch structures by identity");

        var layered = ModonomiconPreview.fromApi(LayerApi.class).read();
        check(ModonomiconPreview.wasAction(active, layered, null), "change display mode");
        check(!ModonomiconPreview.wasAction(layered, layered, null), "unchanged layered preview");
        check(ModonomiconPreview.wasAction(layered, none, BUTTON + "LayersButton"), "cancel layered preview");
        check(!ModonomiconPreview.wasAction(active, none, null), "preview completed while reading");
        check(!ModonomiconPreview.wasAction(null, active, null), "unavailable on open");
        check(!ModonomiconPreview.wasAction(active, null, BUTTON + "Button"), "unavailable on exit");

        var legacy = ModonomiconPreview.fromRenderer(LegacyRenderer.class);
        check(legacy.read().multiblock() == null, "ignore stale legacy structure");
        LegacyRenderer.hasMultiblock = true;
        check(ModonomiconPreview.wasAction(none, legacy.read(), null), "legacy projection");
        check(!ModonomiconPreview.wasAction(active, legacy.read(), null), "legacy normal exit");
        LegacyRenderer.hasMultiblock = false;
        check(ModonomiconPreview.wasAction(active, legacy.read(), BUTTON + "Button"), "legacy cancel");
        System.out.println("ModonomiconPreviewTest passed");
    }
}
