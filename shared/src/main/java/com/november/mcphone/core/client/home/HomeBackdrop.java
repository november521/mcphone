package com.november.mcphone.core.client.home;

import com.mojang.blaze3d.platform.NativeImage;
import com.november.mcphone.MCphone;
import com.november.mcphone.core.client.DeviceMetrics;
import com.november.mcphone.core.client.DefaultWallpaper;
import com.november.mcphone.core.client.GuiUtil;
import com.november.mcphone.core.client.HomeLayout.FolderGrid;
import com.november.mcphone.core.client.ImageCodec;
import com.november.mcphone.core.client.PhoneTheme;
import com.november.mcphone.core.net.NetworkHandler;
import com.november.mcphone.feature.settings.client.WallpaperStore;
import com.november.mcphone.platform.client.PhoneDesktopCapture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.function.IntBinaryOperator;

/** A blurred crop of the last home page and the translucent folder panel drawn over it. */
public final class HomeBackdrop {
    private static final int SAMPLE_STEP = 3;
    // 240 宽的平板缩至 93.6% 且支点偏到最外侧，最多需补 10.67 个逻辑像素。
    private static final int BORDER = 4;
    static final int BLEED = BORDER * SAMPLE_STEP;
    private static final int[] BLUR_WEIGHTS = {1, 4, 6, 4, 1};
    private static final int RENAME_RADIUS = 6;
    private static final int PANEL_TEXTURE_SCALE = 4;
    private static final int PANEL_TINT_ABGR = 0x00E2D5CB;
    private static final int PANEL_FILL_ALPHA = 39;
    private static final int PANEL_RIM_ALPHA = 55;
    private ImageCodec.Texture panel;
    private ImageCodec.Texture renameSurface;
    private ImageCodec.Texture desktop;
    private DesktopRegion lastDesktop;
    private DeviceMetrics capturedMetrics;
    private int generation;

    record DesktopRegion(float left, float top, float right, float bottom,
                         int windowWidth, int windowHeight, DeviceMetrics metrics) {
        Rectangle crop(int frameWidth, int frameHeight) {
            float scaleX = frameWidth / (float) windowWidth;
            float scaleY = frameHeight / (float) windowHeight;
            int x = Math.round(left * scaleX), y = Math.round(top * scaleY);
            int endX = Math.round(right * scaleX), endY = Math.round(bottom * scaleY);
            if (x < 0 || y < 0 || endX <= x || endY <= y || endX > frameWidth || endY > frameHeight) return null;
            return new Rectangle(x, y, endX - x, endY - y);
        }
    }

    record DesktopPixels(int contentTop, int contentRight, int contentBottom) {
        static DesktopPixels of(DeviceMetrics metrics, int left, int top, int width, int height) {
            return new DesktopPixels(
                    top + roundOffset(PhoneTheme.STATUS_BAR_HEIGHT, height, metrics.screenH()),
                    left + roundOffset(metrics.contentWidth(), width, metrics.screenW()),
                    top + roundOffset(metrics.screenH() - metrics.bottomNavHeight(), height, metrics.screenH()));
        }

        boolean hasDesktopAt(int x, int y) {
            return x < contentRight && y >= contentTop && y < contentBottom;
        }
    }

    public void rememberDesktop(int x, int y, DeviceMetrics metrics, float scale, int windowWidth, int windowHeight) {
        float centerX = x + metrics.screenW() / 2;
        float centerY = y + metrics.screenH() / 2;
        lastDesktop = new DesktopRegion(
                centerX + (x - centerX) * scale, centerY + (y - centerY) * scale,
                centerX + (x + metrics.screenW() - centerX) * scale,
                centerY + (y + metrics.screenH() - centerY) * scale,
                windowWidth, windowHeight, metrics);
    }

    public void captureDesktop(Rectangle2D hiddenCell) {
        clearDesktop();
        DesktopRegion region = lastDesktop;
        if (region == null || region.windowWidth() <= 0 || region.windowHeight() <= 0) return;
        var target = Minecraft.getInstance().getMainRenderTarget();
        Rectangle crop = region.crop(target.width, target.height);
        if (crop == null) return;
        var wallpaper = WallpaperStore.findEntry(NetworkHandler.WakeholderData.get());
        // 从发起请求起就记录尺寸，异步回读尚未完成时 clearDesktop 也能使它失效。
        capturedMetrics = region.metrics();
        int request = generation;
        try {
            PhoneDesktopCapture.capture(crop, readAbgr -> {
                if (request != generation) return;
                desktop = blurDesktop(readAbgr, crop, region.metrics(), wallpaper, hiddenCell);
            });
        } catch (RuntimeException e) {
            MCphone.LOGGER.warn("[MCphone] Could not capture the desktop", e);
        }
    }

    public boolean hasDesktop(DeviceMetrics metrics) {
        return desktop != null && metrics.equals(capturedMetrics);
    }

    public void drawDesktop(GuiGraphics g, int x, int y, float opacity) {
        GuiUtil.drawTexture(g, desktop.location(), x - BLEED, y - BLEED, desktop.width(), desktop.height(),
                desktop.width(), desktop.height(), opacity);
    }

    /** 从已有的模糊桌面取一行，补回应用窗口圆角外的像素。只借用纹理，不另行截图。 */
    public void drawDesktopStrip(GuiGraphics g, int x, int y, int width, float u, float v) {
        float left = Math.max(0, Math.min(u + BLEED, desktop.width() - width));
        float top = Math.max(0, Math.min(v + BLEED, desktop.height() - 1));
        GuiUtil.drawTexture(g, desktop.location(), x, y, width, 1,
                left, top, width, 1, desktop.width(), desktop.height());
    }

    public void clearDesktop() {
        if (capturedMetrics == null) return;
        capturedMetrics = null;
        generation++;
        ImageCodec.release(desktop);
        desktop = null;
    }

    public void drawFrostedPanel(GuiGraphics g, FolderGrid grid, float opacity) {
        if (opacity <= 0) return;
        if (panel == null) panel = createFrostedTexture(FolderGrid.PANEL_RADIUS);
        GuiUtil.withTextureOpacity(g, opacity, () -> drawFrostedSurface(g, panel, grid.panelLeft(), grid.panelTop(),
                grid.panelWidth(), grid.panelHeight(), FolderGrid.PANEL_RADIUS));
    }

    void drawRenameSurface(GuiGraphics g, int x, int y, int width, int height) {
        if (renameSurface == null) renameSurface = createFrostedTexture(RENAME_RADIUS);
        drawFrostedSurface(g, renameSurface, x, y, width, height, RENAME_RADIUS);
    }

    private static void drawFrostedSurface(GuiGraphics g, ImageCodec.Texture texture,
                                           int x, int y, int width, int height, int radius) {
        int designSize = texture.width() / PANEL_TEXTURE_SCALE;
        GuiUtil.drawNineSliceScaled(g, texture.location(), x, y, width, height, texture.width(), texture.height(),
                designSize, designSize, radius);
    }

    public void close() {
        clearDesktop();
        lastDesktop = null;
        ImageCodec.release(panel);
        panel = null;
        ImageCodec.release(renameSurface);
        renameSurface = null;
    }

    private static ImageCodec.Texture blurDesktop(IntBinaryOperator readAbgr, Rectangle crop, DeviceMetrics metrics,
                                                   WallpaperStore.WallpaperEntry wallpaper, Rectangle2D hiddenCell) {
        int screenWidth = metrics.screenW();
        int screenHeight = metrics.screenH();
        int width = Math.max(1, screenWidth / SAMPLE_STEP);
        int height = Math.max(1, screenHeight / SAMPLE_STEP);
        BufferedImage wallpaperPixels = wallpaper == null
                ? DefaultWallpaper.forScreen(screenWidth, screenHeight).sample(width, height)
                : WallpaperStore.sampleScreen(wallpaper, screenWidth, screenHeight,
                width, height, PhoneTheme.COLOR_SCREEN_BG);
        BufferedImage small = sampleDesktop(readAbgr, crop.width, crop.height, metrics, wallpaperPixels, hiddenCell);
        return uploadDesktop(small, screenWidth + 2 * BLEED, screenHeight + 2 * BLEED);
    }

    static BufferedImage sampleDesktop(IntBinaryOperator readAbgr, int frameWidth, int frameHeight, DeviceMetrics metrics,
                                       BufferedImage wallpaperPixels, Rectangle2D hiddenCell) {
        DesktopPixels pixels = DesktopPixels.of(metrics, 0, 0, frameWidth, frameHeight);
        int width = wallpaperPixels.getWidth(), height = wallpaperPixels.getHeight();
        int paddedW = width + 2 * BORDER, paddedH = height + 2 * BORDER;
        var small = new BufferedImage(paddedW, paddedH, BufferedImage.TYPE_INT_RGB);
        int[] sampled = ((DataBufferInt) small.getRaster().getDataBuffer()).getBankData()[0];
        for (int y = -BORDER; y < height + BORDER; y++) {
            int y0 = y * frameHeight / height, y1 = (y + 1) * frameHeight / height;
            for (int x = -BORDER; x < width + BORDER; x++) {
                // 先延展壁纸再模糊，缩小时四边仍被同一张纹理覆盖。最外圈不采外壳内圆角。
                int base = wallpaperPixels.getRGB(Math.max(0, Math.min(width - 1, x)),
                        Math.max(0, Math.min(height - 1, y)));
                int index = (y + BORDER) * paddedW + x + BORDER;
                // 展开时原位不能再有一份模糊的图标和名称。先补回壁纸再做模糊，避免留下色块。
                if (x <= 0 || x >= width - 1 || y <= 0 || y >= height - 1 || hiddenCell != null
                        && hiddenCell.contains((x + .5f) * metrics.screenW() / width, (y + .5f) * metrics.screenH() / height)) {
                    sampled[index] = base;
                } else {
                    sampled[index] = sample(readAbgr, pixels, x * frameWidth / width, y0, (x + 1) * frameWidth / width, y1, base);
                }
            }
        }
        int[] scratch = new int[sampled.length];
        blur(sampled, scratch, paddedW, paddedH, true);
        blur(scratch, sampled, paddedW, paddedH, false);
        return small;
    }

    private static int roundOffset(int logical, int pixelSize, int logicalSize) {
        return Math.round(logical * (float) pixelSize / logicalSize);
    }

    private static int sample(IntBinaryOperator readAbgr, DesktopPixels pixels, int x0, int y0, int x1, int y1,
                              int wallpaperArgb) {
        int r = 0, g = 0, b = 0;
        // Four evenly spaced samples per axis also work when a crop is smaller than the sample grid.
        for (int y = 0; y < 4; y++) {
            int sy = y0 + (2 * y + 1) * (y1 - y0) / 8;
            for (int x = 0; x < 4; x++) {
                int sx = x0 + (2 * x + 1) * (x1 - x0) / 8;
                // Rebuild the wallpaper under the live system glyphs before the single blur pass.
                if (pixels.hasDesktopAt(sx, sy)) {
                    int color = readAbgr.applyAsInt(sx, sy);
                    r += color & 255;
                    g += color >> 8 & 255;
                    b += color >> 16 & 255;
                } else {
                    r += wallpaperArgb >> 16 & 255;
                    g += wallpaperArgb >> 8 & 255;
                    b += wallpaperArgb & 255;
                }
            }
        }
        return (r / 16 << 16) | (g / 16 << 8) | b / 16;
    }

    private static void blur(int[] input, int[] output, int width, int height, boolean horizontal) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int r = 0, g = 0, b = 0;
                for (int i = 0; i < BLUR_WEIGHTS.length; i++) {
                    int offset = i - BLUR_WEIGHTS.length / 2;
                    int sx = horizontal ? Math.max(0, Math.min(width - 1, x + offset)) : x;
                    int sy = horizontal ? y : Math.max(0, Math.min(height - 1, y + offset));
                    int color = input[sy * width + sx];
                    int weight = BLUR_WEIGHTS[i];
                    r += (color >> 16 & 255) * weight;
                    g += (color >> 8 & 255) * weight;
                    b += (color & 255) * weight;
                }
                output[y * width + x] = (r / 16 << 16) | (g / 16 << 8) | b / 16;
            }
        }
    }

    private static ImageCodec.Texture uploadDesktop(BufferedImage small, int width, int height) {
        // 只转换小图，沿用游戏的原生缩放。纹理仍保持每个逻辑像素一个采样点，供圆角复用。
        NativeImage pixels = new NativeImage(width, height, false);
        try (NativeImage input = ImageCodec.toNative(small)) {
            input.resizeSubRectTo(0, 0, input.getWidth(), input.getHeight(), pixels);
        } catch (RuntimeException | Error e) {
            pixels.close();
            throw e;
        }
        return ImageCodec.upload(pixels, "home_folder_desktop_");
    }

    private static ImageCodec.Texture createFrostedTexture(int radius) {
        int designSize = 2 * radius + 4;
        int size = designSize * PANEL_TEXTURE_SCALE;
        double halfSize = designSize / 2.0;
        double flatExtent = halfSize - radius;
        NativeImage image = new NativeImage(size, size, false);
        for (int y = 0; y < size; y++) {
            double dy = Math.max(0, Math.abs((y + 0.5) / PANEL_TEXTURE_SCALE - halfSize) - flatExtent);
            for (int x = 0; x < size; x++) {
                double dx = Math.max(0, Math.abs((x + 0.5) / PANEL_TEXTURE_SCALE - halfSize) - flatExtent);
                double distance = Math.hypot(dx, dy) - radius;
                double coverage = Math.max(0, Math.min(1, 0.5 - distance * PANEL_TEXTURE_SCALE));
                double rim = Math.max(0, Math.min(1, (distance + 0.75) * PANEL_TEXTURE_SCALE));
                int alpha = (int) Math.round(coverage * (PANEL_FILL_ALPHA + (PANEL_RIM_ALPHA - PANEL_FILL_ALPHA) * rim));
                image.setPixelRGBA(x, y, alpha << 24 | PANEL_TINT_ABGR);
            }
        }
        return ImageCodec.upload(image, "home_folder_frosted_panel_");
    }
}
