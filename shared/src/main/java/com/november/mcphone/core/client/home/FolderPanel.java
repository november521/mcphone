package com.november.mcphone.core.client.home;

import com.november.mcphone.MCphone;
import com.november.mcphone.api.client.app.IPhoneApp;
import com.november.mcphone.core.client.GuiUtil;
import com.november.mcphone.core.client.HomeLayout;
import com.november.mcphone.core.client.PhoneScreenRegistry;
import com.november.mcphone.core.client.UnreadBadge;
import com.november.mcphone.core.client.anim.AppTransition;
import com.november.mcphone.core.client.anim.FolderTransition;
import com.november.mcphone.platform.ResourceIds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Set;

import static com.november.mcphone.core.client.GuiUtil.withOpacity;
import static com.november.mcphone.core.client.anim.UiMotion.smooth;

/** 一帧的文件夹绘制。只读布局和选择，不持有输入、拖动或改名会话。 */
final class FolderPanel {
    static final int TEXT = 0xFFF5F6F8;
    private static final int ACCENT = 0xFFC3DEFF;
    private static final int MUTED_TEXT = 0xFFB9C3D6;
    private static final int HOVER = 0x445883BF;
    private static final int SELECTED = 0x895691CE;
    private static final int ADD_ICON_TEXTURE_SIZE = 40;
    private static final ResourceLocation ADD_ICON =
            ResourceIds.create(MCphone.MODID, "textures/phone/home_folder_add.png");
    private static final ResourceLocation ADD_ICON_HOVER =
            ResourceIds.create(MCphone.MODID, "textures/phone/home_folder_add_hover.png");
    static final String ADD_TILE = "+"; // App IDs always contain a namespace.
    static final float TITLE_SCALE = 1.25f;

    private final GuiGraphics g;
    private final Font font;
    private final HomeLayout.FolderGrid grid;
    private final float tick;
    private final boolean picker;
    private final Set<String> selection;

    FolderPanel(GuiGraphics g, Font font, HomeLayout.FolderGrid grid, float tick, boolean picker, Set<String> selection) {
        this.g = g;
        this.font = font;
        this.grid = grid;
        this.tick = tick;
        this.picker = picker;
        this.selection = selection;
    }

    void drawSurface(HomeBackdrop backdrop, String title, boolean hovered, float opacity, float titleOpacity) {
        backdrop.drawFrostedPanel(g, grid, opacity);
        if (title == null || titleOpacity < .02f) return;
        g.pose().pushPose();
        try {
            g.pose().translate(grid.titleLeft(), grid.titleY(), 0);
            g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1);
            String text = picker ? label("mcphone.home.folder.choose") : title;
            g.drawString(font, GuiUtil.truncate(font, text, (int) (grid.titleWidth() / TITLE_SCALE)), 0, 0,
                    withOpacity(hovered ? ACCENT : TEXT, titleOpacity), !picker);
        } finally { g.pose().popPose(); }
    }

    void drawExpanding(HomeBackdrop backdrop, String title, List<String> tiles, int page,
                       FolderTransition.Frame frame, int left, int top) {
        float q = frame.progress();
        var start = frame.origin();
        g.pose().pushPose();
        try {
            float dx = (left + start.x() - grid.panelLeft()) * (1 - frame.x());
            float dy = (top + start.y() - grid.panelTop()) * (1 - frame.y());
            g.pose().translate(dx, dy, 0);
            float sx = frame.x() + (1 - frame.x()) * start.size() / grid.panelWidth();
            float sy = frame.y() + (1 - frame.y()) * start.size() / grid.panelHeight();
            g.pose().translate(grid.panelLeft() * (1 - sx), grid.panelTop() * (1 - sy), 0);
            g.pose().scale(sx, sy, 1);
            drawSurface(backdrop, title, false, smooth(q, 0, .19f), smooth(q, .55f, .95f));
        } finally { g.pose().popPose(); }
        float text = smooth(q, .61f, .94f);
        int first = page * grid.pageSize();
        int end = Math.min(tiles.size(), first + grid.pageSize());
        for (int i = first; i < end; i++) {
            String id = tiles.get(i);
            var target = new AppTransition.Icon(grid.x(i - first) - left, grid.y(i - first) - top, grid.iconSize());
            var tile = frame.member(ADD_TILE.equals(id) ? -1 : i, target);
            if (tile.opacity() <= 0) continue;
            g.pose().pushPose();
            try {
                g.pose().translate(left + tile.x(), top + tile.y(), 0);
                g.pose().scale(tile.size() / grid.iconSize(), tile.size() / grid.iconSize(), 1);
                drawTile(id, 0, 0, false, tile.opacity(), text);
            } finally { g.pose().popPose(); }
        }
        drawPagination(tiles.size(), page, text);
    }

    /** 静止和应用后方的文件夹共用布局。浮动图标留占位，启动图标仅保留淡出的名字。 */
    void drawPage(List<String> tiles, int page, int hovered, String floating, String app, float fade, float caption) {
        int first = page * grid.pageSize();
        int end = Math.min(tiles.size(), first + grid.pageSize());
        for (int i = first; i < end; i++) {
            String id = tiles.get(i);
            int slot = i - first;
            int x = grid.x(slot), y = grid.y(slot);
            if (id.equals(floating)) {
                g.fill(x, y, x + grid.iconSize(), y + grid.iconSize(), HOVER);
            } else if (id.equals(app)) {
                drawTile(id, x, y, false, 0, caption);
            } else {
                drawTile(id, x, y, hovered == slot, fade, fade);
            }
        }
        if (floating == null) drawPagination(tiles.size(), page, fade);
    }

    void drawTile(String id, int x, int y, boolean hovered, float opacity, float caption) {
        int size = grid.iconSize();
        IPhoneApp app = ADD_TILE.equals(id) ? null : PhoneScreenRegistry.homeApp(id);
        if (app == null && !ADD_TILE.equals(id)) return;
        if (opacity > 0) {
            if (app == null) {
                GuiUtil.drawTexture(g, hovered ? ADD_ICON_HOVER : ADD_ICON, x, y, size, size,
                        ADD_ICON_TEXTURE_SIZE, ADD_ICON_TEXTURE_SIZE, opacity);
            } else {
                boolean selected = selection.contains(id);
                if (selected || hovered) {
                    g.fill(x - 2, y - 2, x + size + 2, y + size + 2, selected ? SELECTED : HOVER);
                }
                GuiUtil.drawAppIcon(g, app, x, y, size, tick, opacity);
            }
        }
        if (app != null && opacity >= .95f && caption >= .9f) {
            UnreadBadge.drawOnIcon(g, font, UnreadBadge.count(app), x, y, size);
        }
        if (caption <= .02f) return;
        String name = app == null ? label("mcphone.home.folder.add") : app.getDisplayName().getString();
        GuiUtil.drawIconLabel(g, font, name, x, y, size, grid.pitch() - 2, grid.labelScale(),
                withOpacity(TEXT, caption), true);
    }

    void drawActions(boolean confirmHover, boolean cancelHover) {
        String done = label("mcphone.home.folder.done");
        String cancel = label("mcphone.gui.cancel");
        g.drawString(font, done, grid.controlsLeft(), grid.footerY() + 2,
                selection.isEmpty() ? MUTED_TEXT : confirmHover ? ACCENT : TEXT, true);
        g.drawString(font, cancel, grid.controlsLeft() + grid.controlsWidth() - font.width(cancel), grid.footerY() + 2,
                cancelHover ? ACCENT : TEXT, true);
    }

    static int pageControlY(HomeLayout.FolderGrid grid, boolean picker) {
        return picker ? grid.footerY() - 10 : grid.footerY() + 2;
    }

    private void drawPagination(int count, int page, float opacity) {
        if (opacity < .02f) return;
        int pages = HomeLayout.pageCount(count, grid.pageSize());
        if (pages <= 1) return;
        String marker = (page + 1) + "/" + pages;
        int y = pageControlY(grid, picker);
        int x = grid.left() + grid.width() / 2;
        drawCenteredLabel(marker, x, y, withOpacity(TEXT, opacity));
        drawCenteredLabel("<", x - 26, y, withOpacity(page > 0 ? TEXT : MUTED_TEXT, opacity));
        drawCenteredLabel(">", x + 26, y, withOpacity(page + 1 < pages ? TEXT : MUTED_TEXT, opacity));
    }

    private void drawCenteredLabel(String label, int x, int y, int color) {
        g.drawString(font, label, x - font.width(label) / 2, y, color, true);
    }

    private static String label(String key) {
        return Component.translatable(key).getString();
    }
}
