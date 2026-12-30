package com.november.mcphone.core.client;

import com.november.mcphone.api.client.app.IPhoneApp;
import com.november.mcphone.core.client.HomeGrid.DesktopTransform;
import com.november.mcphone.core.client.anim.AppTransition;
import com.november.mcphone.core.client.anim.AppTransition.Frame;
import com.november.mcphone.core.client.anim.AppTransition.Icon;
import com.november.mcphone.core.client.anim.FolderTransition;
import com.november.mcphone.core.client.home.HomeBackdrop;
import com.november.mcphone.core.client.home.HomeFolderView;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import static com.november.mcphone.core.client.anim.UiMotion.smooth;

/** 一次桌面启动的绘制状态。页面、导航和附属生命周期仍由 PhoneScreen 持有。 */
final class AppTransitionRenderer {
    private final IPhoneApp app;
    private final String desktopId;
    private final DeviceMetrics device;
    private AppTransition motion;
    private HomeFolderView.Origin source;
    private boolean tucked;

    AppTransitionRenderer(IPhoneApp app, String desktopId, DeviceMetrics device, Icon icon,
                          HomeFolderView.Origin source) {
        this.app = app;
        this.desktopId = desktopId;
        this.device = device;
        this.source = source;
        motion = new AppTransition(device.screenW(), device.screenH(), icon, now(), true);
    }

    static long now() { return System.nanoTime() / 1_000_000L; }
    boolean moving() { return motion != null; }
    boolean closing() { return moving() && !motion.opening(); }
    boolean done(long time) { return moving() && motion.done(time); }
    HomeFolderView.Origin source() { return source; }
    void finishOpen() {
        motion = null;
        source = null;
    }

    boolean close(HomeGrid grid, long time) {
        if (closing()) return !done(time);
        if (moving() && !done(time)) {
            motion.reverse(time);
            return true;
        }
        // 已经完成展开，按当前桌面重新定位。途中反向则继续走上面的原路径。
        finishOpen();
        Icon target = grid.iconFor(desktopId, true);
        if (target == null) return false;
        tucked = false;
        var folder = PhoneScreenRegistry.homeFolder(desktopId);
        if (folder != null) {
            int index = folder.members().indexOf(app.getId().toString());
            if (index < 0) return false;
            target = FolderTransition.destination(target, index);
            tucked = index >= FolderTransition.PREVIEW_COUNT;
        }
        motion = new AppTransition(device.screenW(), device.screenH(), target, time, false);
        return true;
    }

    void reopenAt(double x, double y, long time) {
        if (closing() && motion.at(time).contains(x, y)) motion.reverse(time);
    }

    DesktopTransform desktopTransform(Frame frame) {
        // 文件夹自己管理后方桌面。其余路径共用深度曲线，收回和途中反向都沿原进度走。
        if (source != null || frame.depth() == 0) return DesktopTransform.STILL;
        return DesktopTransform.shrink(device, frame.x() + frame.width() / 2, frame.y() + frame.height() / 2,
                frame.depth(), smooth(frame.depth(), .024f, .52f));
    }

    void draw(GuiGraphics g, int left, int top, Font font, float tick, HomeGrid grid,
              HomeBackdrop backdrop, long time, Runnable page) {
        Frame frame = motion.at(time);
        int w = device.screenW(), h = device.screenH();
        float q = frame.progress(), depth = frame.depth();
        float x = left + frame.x(), y = top + frame.y();
        float cx = x + frame.width() / 2, cy = y + frame.height() / 2;
        float iconOpacity = 1 - smooth(q, .115f, .345f);
        if (tucked) iconOpacity *= smooth(q, .003f, .075f);
        String id = app.getId().toString();
        var transform = desktopTransform(frame);

        if (source != null) {
            grid.renderBehindFolder(g, left, top, device, font, tick, backdrop, source.id(), source.anchor(), 1);
            HomeFolderView.renderBehindApp(g, left, top, device, font, tick, backdrop, source, id, depth);
            g.fill(left, top, left + w, top + h, shade(.20f * depth));
        } else {
            // 变换只作用于背景。桌面放大时，前景仍独立缩回留空的图标或预览格。
            grid.renderDesktop(g, left, top, device, font, tick, backdrop, id, q, transform, null);
            g.fill(left, top, left + w, top + h, shade(.32f * depth));
        }

        if (q > .095f) {
            GuiUtil.enableScissor(g, x, y, x + frame.width(), y + frame.height());
            try {
                drawWindow(g, frame, left, top, cx, cy, page);
                roundCorners(g, backdrop, frame, left, top, transform);
            } finally { GuiUtil.disableScissor(g); }
        }
        if (iconOpacity > 0) {
            int size = PhoneTheme.APP_ICON_SIZE;
            float side = Math.min(frame.width(), frame.height());
            g.pose().pushPose();
            try {
                g.pose().translate(cx - side / 2, cy - side / 2, 0);
                g.pose().scale(side / size, side / size, 1);
                GuiUtil.drawAppIcon(g, app, 0, 0, size, tick, iconOpacity);
            } finally {
                g.pose().popPose();
            }
        }
    }

    private void drawWindow(GuiGraphics g, Frame frame, int left, int top, float cx, float cy, Runnable page) {
        int w = device.screenW(), h = device.screenH();
        float scale = Math.max(frame.width() / w, frame.height() / h);
        float q = frame.progress();
        g.pose().pushPose();
        try {
            g.pose().translate(cx, cy, 0);
            g.pose().scale(scale, scale, 1);
            g.pose().translate(-left - w / 2f, -top - h / 2f, 0);
            GuiUtil.withTextureOpacity(g, smooth(q, .095f, .18f),
                    () -> PhoneChassis.drawScreenBackground(g, left, top, w, h));
            if (q > .15f) {
                page.run();
                if (q < .36f) g.fill(left, top, left + w, top + h, shade(1 - smooth(q, .15f, .36f)));
            }
        } finally { g.pose().popPose(); }
    }

    // 裁剪只有矩形。沿圆弧补回后方桌面，无需重复调用有状态的页面 render。
    private void roundCorners(GuiGraphics g, HomeBackdrop backdrop, Frame frame, int left, int top,
                              DesktopTransform transform) {
        float q = frame.progress();
        if (q >= .99f || !backdrop.hasDesktop(device)) return;
        int radius = Math.round(Math.min(frame.width(), frame.height()) * .16f * (1 - smooth(q, .12f, .94f)));
        if (radius < 1) return;
        int l = Math.round(frame.x()), t = Math.round(frame.y());
        int r = Math.round(frame.x() + frame.width()), b = Math.round(frame.y() + frame.height());
        float light = source == null ? 1 - .3f * frame.depth() : .6f - .1f * frame.depth();
        g.setColor(light, light, light, smooth(q, .095f, .18f));
        try {
            for (int i = 0; i < radius; i++) {
                double dy = radius - i - .5;
                int n = radius - (int) Math.round(Math.sqrt(radius * radius - dy * dy));
                if (n == 0) break;
                float u0 = transform.sourceX(l), u1 = transform.sourceX(r - n);
                float v0 = transform.sourceY(t + i), v1 = transform.sourceY(b - i - 1);
                backdrop.drawDesktopStrip(g, left + l, top + t + i, n, u0, v0);
                backdrop.drawDesktopStrip(g, left + r - n, top + t + i, n, u1, v0);
                backdrop.drawDesktopStrip(g, left + l, top + b - i - 1, n, u0, v1);
                backdrop.drawDesktopStrip(g, left + r - n, top + b - i - 1, n, u1, v1);
            }
        } finally {
            g.setColor(1, 1, 1, 1);
        }
    }

    private static int shade(float opacity) {
        return (Math.round(255 * opacity) << 24) | 0x090F28;
    }

}
