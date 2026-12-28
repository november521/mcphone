package com.november.mcphone.core.client;

import com.november.mcphone.api.client.app.IPhoneApp;
import com.november.mcphone.core.client.anim.AppTransition;
import com.november.mcphone.core.client.anim.AppTransition.Frame;
import com.november.mcphone.core.client.anim.AppTransition.Icon;
import com.november.mcphone.core.client.home.HomeBackdrop;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** 一次桌面启动的绘制状态。页面、导航和附属生命周期仍由 PhoneScreen 持有。 */
final class AppTransitionRenderer {
    private final IPhoneApp app;
    private final String desktopId;
    private final DeviceMetrics device;
    private AppTransition motion;
    private boolean landingOnFolder;

    AppTransitionRenderer(IPhoneApp app, String desktopId, DeviceMetrics device, Icon icon) {
        this.app = app;
        this.desktopId = desktopId;
        this.device = device;
        motion = new AppTransition(device.screenW(), device.screenH(), icon, now(), true);
    }

    static long now() { return System.nanoTime() / 1_000_000L; }
    boolean moving() { return motion != null; }
    boolean closing() { return moving() && !motion.opening(); }
    boolean done(long time) { return moving() && motion.done(time); }
    void finishOpen() { motion = null; }

    boolean close(HomeGrid grid, long time) {
        if (closing()) return !done(time);
        if (moving() && !done(time)) {
            motion.reverse(time);
            return true;
        }
        // 展开后的文件夹已经关闭，回程落在桌面的文件夹上。应用卸载后不猜落点。
        Icon target = grid.iconFor(desktopId, true);
        if (target == null) return false;
        landingOnFolder = PhoneScreenRegistry.homeFolder(desktopId) != null;
        motion = new AppTransition(device.screenW(), device.screenH(), target, time, false);
        return true;
    }

    void reopenAt(double x, double y, long time) {
        if (closing() && motion.at(time).contains(x, y)) motion.reverse(time);
    }

    void draw(GuiGraphics g, int left, int top, Font font, float tick, HomeGrid grid,
              HomeBackdrop backdrop, long time, Runnable page) {
        Frame frame = motion.at(time);
        int w = device.screenW(), h = device.screenH();
        float q = frame.progress(), depth = frame.depth();
        float x = left + frame.x(), y = top + frame.y();
        float cx = x + frame.width() / 2, cy = y + frame.height() / 2;
        float scale = Math.max(frame.width() / w, frame.height() / h);
        float iconOpacity = 1 - smooth(q, .02f, .156f);

        // 壁纸已经在下层铺好。只缩桌面，状态栏、导航键、机壳都留在原坐标。
        float zoom = 1 - .064f * depth;
        float pivotX = left + w * .35f + (cx - left) * .3f;
        float pivotY = top + h * .35f + (cy - top) * .3f;
        g.pose().pushPose();
        try {
            g.pose().translate(pivotX * (1 - zoom), pivotY * (1 - zoom), 0);
            g.pose().scale(zoom, zoom, 1);
            float blur = smooth(depth, .024f, .52f);
            if (blur < 1 || !backdrop.drawDesktop(g, left, top, device)) {
                grid.renderBehindApp(g, left, top, device, font, tick, desktopId);
                if (blur > 0 && blur < 1) {
                    g.setColor(1, 1, 1, blur);
                    try { backdrop.drawDesktop(g, left, top, device); }
                    finally { g.setColor(1, 1, 1, 1); }
                }
            }
        } finally {
            g.pose().popPose();
        }
        g.fill(left, top, left + w, top + h, shade(.32f * depth));

        // 用矩阵保留亚像素位置，最后只在 GuiUtil 换算窗口裁剪时取整一次。
        if (q > .006f) {
            g.pose().pushPose();
            try {
                g.pose().translate(x, y, 0);
                g.pose().scale(frame.width() / w, frame.height() / h, 1);
                GuiUtil.enableScissor(g, 0, 0, w, h);
            } finally {
                g.pose().popPose();
            }
            try {
                g.pose().pushPose();
                try {
                    g.pose().translate(cx, cy, 0);
                    g.pose().scale(scale, scale, 1);
                    g.pose().translate(-left - w / 2f, -top - h / 2f, 0);
                    float reveal = smooth(q, .006f, .108f);
                    if (reveal < 1) g.setColor(1, 1, 1, reveal);
                    try { PhoneChassis.drawScreenBackground(g, left, top, w, h); }
                    finally { if (reveal < 1) g.setColor(1, 1, 1, 1); }
                    if (q > .108f) {
                        page.run();
                        if (q < .27f) g.fill(left, top, left + w, top + h, shade(1 - smooth(q, .108f, .27f)));
                    }
                } finally {
                    g.pose().popPose();
                }
                roundCorners(g, backdrop, frame, left, top, pivotX - left, pivotY - top, zoom);
            } finally {
                GuiUtil.disableScissor(g);
            }
        }
        if (iconOpacity > 0) {
            int size = PhoneTheme.APP_ICON_SIZE;
            float side = Math.min(Math.min(frame.width(), frame.height()), size * (1 + .25f * smooth(q, 0, .16f)));
            g.pose().pushPose();
            try {
                g.pose().translate(cx - side / 2, cy - side / 2, 0);
                g.pose().scale(side / size, side / size, 1);
                var folder = landingOnFolder ? PhoneScreenRegistry.homeFolder(desktopId) : null;
                if (folder != null) grid.drawFolderImage(g, folder.members(), 0, 0, size, iconOpacity);
                else HomeDragIcon.draw(g, app, 0, 0, size, tick, iconOpacity);
            } finally {
                g.pose().popPose();
            }
        }
    }

    // 裁剪只有矩形。沿圆弧补回后方桌面，无需重复调用有状态的页面 render。
    private void roundCorners(GuiGraphics g, HomeBackdrop backdrop, Frame frame, int left, int top,
                              float pivotX, float pivotY, float zoom) {
        float q = frame.progress();
        if (q >= .99f) return;
        int radius = Math.round(2.75f + (device.landscape() ? 16 : 20) * q * (1 - q));
        int l = Math.round(frame.x()), t = Math.round(frame.y());
        int r = Math.round(frame.x() + frame.width()), b = Math.round(frame.y() + frame.height());
        float light = 1 - .3f * frame.depth();
        g.setColor(light, light, light, 1 - smooth(q, .8f, 1));
        try {
            for (int i = 0; i < radius; i++) {
                double dy = radius - i - .5;
                int n = radius - (int) Math.round(Math.sqrt(radius * radius - dy * dy));
                if (n == 0) break;
                float u0 = pivotX + (l - pivotX) / zoom;
                float u1 = pivotX + (r - n - pivotX) / zoom;
                float v0 = pivotY + (t + i - pivotY) / zoom;
                float v1 = pivotY + (b - i - 1 - pivotY) / zoom;
                backdrop.drawDesktopStrip(g, device, left + l, top + t + i, n, u0, v0);
                backdrop.drawDesktopStrip(g, device, left + r - n, top + t + i, n, u1, v0);
                backdrop.drawDesktopStrip(g, device, left + l, top + b - i - 1, n, u0, v1);
                backdrop.drawDesktopStrip(g, device, left + r - n, top + b - i - 1, n, u1, v1);
            }
        } finally {
            g.setColor(1, 1, 1, 1);
        }
    }

    private static int shade(float opacity) {
        return (Math.round(255 * opacity) << 24) | 0x090F28;
    }

    private static float smooth(float q, float start, float end) {
        float t = Math.max(0, Math.min(1, (q - start) / (end - start)));
        return t * t * (3 - 2 * t);
    }
}
