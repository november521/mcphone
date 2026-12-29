package com.november.mcphone.core.client.home;

import com.november.mcphone.core.client.DeviceMetrics;
import com.november.mcphone.core.client.DefaultWallpaper;
import com.november.mcphone.feature.settings.client.WallpaperStore;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;

public final class HomeBackdropTest {
    public static void main(String[] args) {
        checkChromeExcludedFromCapture();
        checkWallpaperFillsAllEdges();
        checkCrop();
        checkPaddedDesktop(DeviceMetrics.PHONE);
        checkPaddedDesktop(DeviceMetrics.TABLET);
        System.out.println("Home backdrop tests passed");
    }

    private static void checkChromeExcludedFromCapture() {
        var phone = HomeBackdrop.DesktopPixels.of(DeviceMetrics.PHONE, 35, 22, 360, 600);
        check(!phone.hasDesktopAt(100, 63), "Phone status glyphs must not be sampled");
        check(phone.hasDesktopAt(100, 64), "Phone desktop starts below status");
        check(phone.hasDesktopAt(100, 579), "Last desktop row is sampled");
        check(!phone.hasDesktopAt(100, 580), "Phone navigation glyphs must not be sampled");

        var tablet = HomeBackdrop.DesktopPixels.of(DeviceMetrics.TABLET, 35, 22, 720, 504);
        check(tablet.hasDesktopAt(712, 525), "Tablet desktop reaches the bottom");
        check(!tablet.hasDesktopAt(713, 525), "Tablet side navigation glyphs must not be sampled");
    }

    private static void checkCrop() {
        var phone = new HomeBackdrop.DesktopRegion(190, 70, 310, 270, 500, 340, DeviceMetrics.PHONE);
        check(phone.crop(1000, 680).equals(new Rectangle(380, 140, 240, 400)), "Only read the phone rectangle");
        var tablet = new HomeBackdrop.DesktopRegion(100.5f, 65.5f, 400.5f, 275.5f, 500, 340, DeviceMetrics.TABLET);
        check(tablet.crop(999, 679).equals(new Rectangle(201, 131, 599, 419)), "Round opposite edges independently");
        var invalid = new HomeBackdrop.DesktopRegion(-2, 0, 118, 200, 500, 340, DeviceMetrics.PHONE);
        check(invalid.crop(1000, 680) == null, "An offscreen crop cannot start a GPU read");
    }

    private static void checkPaddedDesktop(DeviceMetrics device) {
        int w = device.screenW(), h = device.screenH();
        int fw = w * 2, fh = h * 2;
        var wallpaper = new BufferedImage(w / 3, h / 3, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < wallpaper.getHeight(); y++) {
            for (int x = 0; x < wallpaper.getWidth(); x++) wallpaper.setRGB(x, y, 0xFFFFFFFF);
        }
        var image = HomeBackdrop.sampleDesktop((x, y) -> {
            if (x < 0 || x >= fw || y < 0 || y >= fh) throw new AssertionError("Read outside captured device");
            boolean frame = x < 5 || y < 5 || x >= fw - 5 || y >= fh - 5;
            boolean sourceIcon = Math.abs(x - w) < 12 && Math.abs(y - h) < 12;
            return frame || sourceIcon ? 0xFF000000 : 0xFFFFFFFF;
        }, fw, fh, device, wallpaper, new Rectangle(w / 2 - 10, h / 2 - 10, 20, 20));
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                check(image.getRGB(x, y) == 0xFFFFFFFF, "Bezel and moving icon must not bleed into blurred wallpaper");
            }
        }
        int pad = HomeBackdrop.BLEED;
        check(pad * .936 >= .064 * .65 * Math.max(w, h), "Cover the largest offset of the scaled desktop");
        var blue = HomeBackdrop.sampleDesktop((x, y) -> 0xFFFF0000, fw, fh, device, wallpaper, null);
        check(blue.getRGB(blue.getWidth() / 2, blue.getHeight() / 2) == 0xFF0000FF, "ABGR capture keeps channels");
        var gradient = DefaultWallpaper.forScreen(w, h).sample(w / 3, h / 3);
        check(gradient.getRGB(0, 0) != gradient.getRGB(w / 3 - 1, h / 3 - 1), "Default wallpaper keeps its gradient");
    }

    private static void checkWallpaperFillsAllEdges() {
        int[] stripes = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFAA00};
        BufferedImage source = new BufferedImage(6, 8, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                source.setRGB(x, y, stripes[y / 2]);
            }
        }
        var wallpaper = new WallpaperStore.WallpaperEntry("fixture.png", "fixture", null, 6, 8, source);
        var tablet = WallpaperStore.sampleScreen(wallpaper, 6, 4, 6, 4, 0xFF101020);
        check(tablet.getRGB(0, 0) == stripes[1], "Tablet top uses the centered wallpaper crop");
        check(tablet.getRGB(5, 3) == stripes[2], "Tablet navigation-side bottom uses the same crop");

        var phone = WallpaperStore.sampleScreen(wallpaper, 6, 8, 6, 8, 0xFF101020);
        check(phone.getRGB(0, 0) == stripes[0], "Phone status uses the top of the wallpaper");
        check(phone.getRGB(5, 7) == stripes[3], "Phone navigation uses the bottom of the wallpaper");
        var fallback = WallpaperStore.sampleScreen(null, 6, 8, 6, 8, 0xFF101020);
        check(fallback.getRGB(5, 7) == 0xFF101020, "Default background fills the complete image");
        source.setRGB(0, 0, 0x00FF00FF);
        source.setRGB(1, 0, 0x80FF0000);
        var transparent = WallpaperStore.sampleScreen(wallpaper, 6, 8, 6, 8, 0xFF0000FF);
        check(transparent.getRGB(0, 0) == 0xFF0000FF, "A transparent PNG keeps the background");
        check(transparent.getRGB(1, 0) == 0xFF80007F, "Partially transparent wallpaper uses source-over");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
