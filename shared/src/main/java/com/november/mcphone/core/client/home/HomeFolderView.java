package com.november.mcphone.core.client.home;

import com.november.mcphone.api.client.app.IPhoneApp;
import com.november.mcphone.core.client.DeviceMetrics;
import com.november.mcphone.core.client.HomeLayout;
import com.november.mcphone.core.client.PhoneScreenRegistry;
import com.november.mcphone.core.client.PhoneTheme;
import com.november.mcphone.core.client.anim.AppTransition;
import com.november.mcphone.core.client.anim.FolderTransition;
import com.november.mcphone.core.client.anim.UiMotion;
import com.november.mcphone.core.client.home.HomeInput.FolderDrag;
import com.november.mcphone.platform.client.EditBoxes;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static com.november.mcphone.core.client.home.FolderPanel.ADD_TILE;
import static com.november.mcphone.core.client.home.FolderPanel.TEXT;
import static com.november.mcphone.core.client.home.FolderPanel.TITLE_SCALE;

/** 文件夹会话、分页、编辑与输入。绘制交给当帧的 FolderPanel。 */
public final class HomeFolderView {
    private static final int FOOTER_HEIGHT = 13;
    private static final int RENAME_HEIGHT = 14;
    private static final int RENAME_GAP = 2;

    private record RenameBar(int left, int top, int width, int textLeft, int textTop, int textWidth) {
        boolean contains(double x, double y) {
            return HomeFolderView.contains(x, y, left, top, width, RENAME_HEIGHT);
        }
    }

    private final HomeInput input = new HomeInput(PhoneTheme.APP_DRAG_THRESHOLD, PhoneTheme.PAGE_SWIPE_THRESHOLD);
    private final Set<String> selection = new LinkedHashSet<>();

    private String folderId;
    private AppTransition.Icon anchor;
    private FolderTransition motion;
    private boolean picker;
    private EditBox rename;
    private int page;
    private int folderPage;
    private HomeLayout.FolderGrid grid;
    private DeviceMetrics device;
    private Font font;

    /** 只记打开应用时的来源，不保留拖动、改名或选择器状态。 */
    public record Origin(String id, int page, AppTransition.Icon anchor) {}

    public Origin origin() { return new Origin(folderId, page, anchor); }
    public AppTransition.Icon anchor() { return anchor; }

    public void restore(Origin origin) {
        close();
        if (PhoneScreenRegistry.homeFolder(origin.id()) == null) return;
        folderId = origin.id();
        page = origin.page();
        anchor = origin.anchor();
    }

    public void open(String id, AppTransition.Icon icon, DeviceMetrics device, long time) {
        restore(new Origin(id, 0, icon));
        if (folderId != null && icon != null) {
            motion = new FolderTransition(device.screenW(), device.screenH(), icon, time, true);
        }
    }

    public boolean moving() { return motion != null; }

    public void finishMotion(long now) {
        if (motion == null || !motion.done(now)) return;
        if (motion.opening()) motion = null;
        else close();
    }

    public FolderTransition.Frame frame(long now) { return motion == null ? null : motion.at(now); }

    public void reverse(long now) {
        if (motion != null) motion.reverse(now);
    }

    public void collapse(long now) {
        input.cancel();
        if (motion != null) {
            if (motion.opening()) motion.reverse(now);
        } else if (anchor != null && grid != null && !picker && rename == null) {
            motion = new FolderTransition(device.screenW(), device.screenH(), anchor, now, false);
        } else {
            close();
        }
    }

    public boolean isOpen() {
        if (folderId != null && PhoneScreenRegistry.homeFolder(folderId) == null) close();
        return folderId != null;
    }

    public boolean isRenaming() {
        return rename != null;
    }

    public void close() {
        folderId = null;
        anchor = null;
        motion = null;
        grid = null;
        rename = null;
        picker = false;
        selection.clear();
        page = 0;
        input.cancel();
    }

    public void cancelInput() {
        input.cancel();
    }

    /** Back cancels the current action before leaving the folder. */
    public void back(long now) {
        if (rename != null) rename = null;
        else if (picker) closePicker();
        else if (!input.dragging()) collapse(now);
        input.cancel();
    }

    public void tick() {
        if (rename != null) EditBoxes.tick(rename);
    }

    public void render(GuiGraphics g, int left, int top, DeviceMetrics metrics, Font font,
                       int mouseX, int mouseY, float partialTick, HomeBackdrop backdrop,
                       FolderTransition.Frame frame) {
        HomeArrangement.Folder folder = PhoneScreenRegistry.homeFolder(folderId);
        if (folder == null) return;
        this.font = font;
        this.device = metrics;
        List<String> tiles = tiles(folder);
        grid = HomeLayout.folderGrid(metrics, left, top);
        page = HomeLayout.clampPage(page, tiles.size(), grid.pageSize());
        var panel = new FolderPanel(g, font, grid, partialTick, picker, selection);
        if (frame != null) {
            panel.drawExpanding(backdrop, folder.name(), tiles, page, frame, left, top);
            return;
        }
        panel.drawSurface(backdrop, rename == null ? folder.name() : null, !picker && onTitle(mouseX, mouseY), 1, 1);
        if (rename != null) drawRenameBar(g, backdrop, mouseX, mouseY, partialTick);

        String floating = input.dragging() && !ADD_TILE.equals(input.id()) ? input.id() : null;
        int pending = floating == null ? -1 : tiles.indexOf(floating);
        if (pending >= 0 && withinRows(input.x(), input.y())) {
            List<String> preview = new ArrayList<>(folder.members());
            HomeLayout.reorder(preview, pending, memberDropIndex(input.x(), input.y(), preview.size()));
            if (tiles.size() > preview.size()) preview.add(ADD_TILE);
            tiles = preview;
        }
        int hovered = rename == null && !input.dragging() ? grid.hit(mouseX, mouseY) : -1;
        panel.drawPage(tiles, page, hovered, floating, null, 1, 1);
        if (floating != null && pending >= 0) {
            int size = grid.iconSize();
            int x = Math.max(left, Math.min((int) input.x() - size / 2, left + metrics.contentWidth() - size));
            int y = Math.max(top, Math.min((int) input.y() - size / 2, top + metrics.screenH() - size));
            panel.drawTile(floating, x, y, false, 1, 1);
        }
        if (picker) {
            boolean footer = onFooter(mouseX, mouseY);
            panel.drawActions(footer && onLeft(mouseX), footer && !onLeft(mouseX));
        }
    }

    /** 从文件夹启动时原会话已经关闭。只绘制原页，不重新注册任何输入。 */
    public static void renderBehindApp(GuiGraphics g, int left, int top, DeviceMetrics metrics, Font font,
                                       float partialTick, HomeBackdrop backdrop, Origin source, String app, float depth) {
        float fade = 1 - UiMotion.smooth(depth, .04f, .87f);
        if (fade <= 0) return;
        HomeArrangement.Folder folder = PhoneScreenRegistry.homeFolder(source.id());
        if (folder == null) return;
        var grid = HomeLayout.folderGrid(metrics, left, top);
        var panel = new FolderPanel(g, font, grid, partialTick, false, Set.of());
        List<String> tiles = members(folder, PhoneScreenRegistry.homeEntries());
        int visible = HomeLayout.clampPage(source.page(), tiles.size(), grid.pageSize());
        float inset = 1 - .06f * depth;
        g.pose().pushPose();
        try {
            g.pose().translate((left + metrics.screenW() / 2f) * (1 - inset),
                    (top + metrics.screenH() / 2f) * (1 - inset), 0);
            g.pose().scale(inset, inset, 1);
            panel.drawSurface(backdrop, folder.name(), false, fade, fade);
            panel.drawPage(tiles, visible, -1, null, app, fade, fade * (1 - UiMotion.smooth(depth, 0, .26f)));
        } finally { g.pose().popPose(); }
    }

    private RenameBar renameBar() {
        int top = grid.panelTop() - RENAME_HEIGHT - RENAME_GAP;
        int textWidth = (int) (grid.titleWidth() / TITLE_SCALE);
        return new RenameBar(grid.panelLeft(), top, grid.panelWidth(), grid.titleLeft(), grid.titleY(), textWidth);
    }

    private void drawRenameBar(GuiGraphics g, HomeBackdrop backdrop, int mouseX, int mouseY, float partialTick) {
        RenameBar bar = renameBar();
        backdrop.drawRenameSurface(g, bar.left(), bar.top(), bar.width(), RENAME_HEIGHT);
        rename.setWidth(bar.textWidth());
        g.pose().pushPose();
        try {
            g.pose().translate(bar.textLeft(), bar.textTop(), 0);
            g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1);
            g.flush();
            rename.render(g, (int) ((mouseX - bar.textLeft()) / TITLE_SCALE),
                    (int) ((mouseY - bar.textTop()) / TITLE_SCALE), partialTick);
        } finally {
            g.pose().popPose();
        }
    }

    public void click(double x, double y, int button, long now) {
        if (!isOpen() || grid == null) return;
        if (button != 0 && button != 1) return;
        if (rename != null) {
            if (button != 0) return;
            RenameBar bar = renameBar();
            if (!bar.contains(x, y)) {
                saveRename();
                rename = null;
            } else {
                double textX = Math.max(0, Math.min(bar.textWidth() - 1, (x - bar.textLeft()) / TITLE_SCALE));
                rename.mouseClicked(textX, font.lineHeight / 2.0, button);
            }
            return;
        }

        if (button == 1) {
            input.cancel();
            return;
        }
        HomeArrangement.Folder folder = PhoneScreenRegistry.homeFolder(folderId);
        List<String> tiles = tiles(folder);
        if (clickPageControl(x, y, tiles.size())) return;
        if (picker && onFooter(x, y)) {
            if (onLeft(x)) savePicker();
            else closePicker();
            return;
        }

        if (!picker && onTitle(x, y)) {
            beginRename(folder.name());
            return;
        }
        if (!picker && !grid.containsPanel(x, y)) {
            collapse(now);
            return;
        }
        String id = hitTile(tiles, x, y);
        if (!picker) input.press(id, x, y);
        else if (id != null && !selection.add(id)) selection.remove(id);
    }

    /** Returns the source of the drag when the desktop should take over. */
    public FolderDrag drag(double x, double y, int button) {
        if (button != 0 || !input.pressed() || grid == null) return null;
        int step = input.drag(x, y);
        if (step != 0) stepPage(step);
        if (!input.dragging() || ADD_TILE.equals(input.id()) || grid.containsPanel(x, y)) return null;
        return leaveWithApp(input.id());
    }

    public String folderId() { return folderId; }

    /** release 确认为点击后、关闭面板前，取本页实际命中的格子（包括点图标下方名称）。 */
    public AppTransition.Icon launchIcon(double x, double y, int left, int top) {
        int slot = grid.hit(x, y);
        return new AppTransition.Icon(grid.x(slot) - left, grid.y(slot) - top, grid.iconSize());
    }

    public FolderDrag release(double x, double y, int button, Consumer<IPhoneApp> openApp) {
        if (button != 0 || !isOpen() || grid == null || !input.pressed()) return null;
        HomeArrangement.Folder folder = PhoneScreenRegistry.homeFolder(folderId);
        String hit = hitTile(tiles(folder), x, y);
        HomeInput.Release event = input.release(hit, x, y);
        if (event.clicked() && ADD_TILE.equals(event.id())) {
            folderPage = page;
            page = 0;
            picker = true;
        } else if (event.clicked()) {
            IPhoneApp app = PhoneScreenRegistry.homeApp(event.id());
            if (app != null) openApp.accept(app);
        } else if (event.dragged() && !ADD_TILE.equals(event.id())) {
            if (!grid.containsPanel(x, y)) {
                return leaveWithApp(event.id());
            } else if (withinRows(x, y)) {
                PhoneScreenRegistry.moveFolderApp(folderId, event.id(), memberDropIndex(x, y, folder.members().size()));
            }
        }
        return null;
    }

    private FolderDrag leaveWithApp(String id) {
        FolderDrag drag = new FolderDrag(folderId, id);
        close();
        return drag;
    }

    public void scroll(double horizontal, double vertical) {
        double delta = vertical != 0 ? vertical : horizontal;
        if (rename == null && delta != 0) stepPage(delta < 0 ? 1 : -1);
    }

    public boolean keyPressed(int key, int scan, int modifiers, long now) {
        if (key == 256) { back(now); return true; }
        if (moving()) return true;
        if (rename != null) {
            if (key == 257 || key == 335) saveRename();
            else rename.keyPressed(key, scan, modifiers);
            return true;
        }
        if (key == 263 || key == 262) {
            stepPage(key == 263 ? -1 : 1);
            return true;
        }
        return false;
    }

    public void charTyped(int codePoint, int modifiers) {
        if (rename == null || !Character.isValidCodePoint(codePoint)) return;
        if (Character.isBmpCodePoint(codePoint)) rename.charTyped((char) codePoint, modifiers);
        else rename.insertText(new String(Character.toChars(codePoint)));
    }

    private void beginRename(String name) {
        input.cancel();
        rename = new EditBox(font, 0, 0, renameBar().textWidth(), font.lineHeight + 1,
                Component.translatable("mcphone.home.folder.rename"));
        rename.setBordered(false);
        rename.setTextColor(TEXT);
        rename.setMaxLength(HomeArrangement.MAX_NAME_LENGTH);
        rename.setValue(name);
        EditBoxes.moveCursorToEnd(rename);
        rename.setFocused(true);
    }

    private void saveRename() {
        String name = rename.getValue().strip();
        if (name.isEmpty()) return;
        PhoneScreenRegistry.renameFolder(folderId, name);
        rename = null;
    }

    private void savePicker() {
        if (selection.isEmpty()) return;
        PhoneScreenRegistry.addFolderApps(folderId, List.copyOf(selection));
        closePicker();
    }

    private void closePicker() {
        picker = false;
        selection.clear();
        page = folderPage;
    }

    private List<String> tiles(HomeArrangement.Folder folder) {
        List<HomeArrangement.Entry> entries = PhoneScreenRegistry.homeEntries();
        if (picker) {
            return entries.stream().filter(HomeArrangement.App.class::isInstance)
                    .map(HomeArrangement.Entry::id).toList();
        }
        return members(folder, entries);
    }

    private static List<String> members(HomeArrangement.Folder folder, List<HomeArrangement.Entry> entries) {
        if (entries.stream().noneMatch(HomeArrangement.App.class::isInstance)) return folder.members();
        List<String> tiles = new ArrayList<>(folder.members());
        tiles.add(ADD_TILE);
        return tiles;
    }

    private void stepPage(int step) {
        if (grid == null || !isOpen()) return;
        int count = tiles(PhoneScreenRegistry.homeFolder(folderId)).size();
        page = HomeLayout.clampPage(page + step, count, grid.pageSize());
    }

    private int memberDropIndex(double x, double y, int count) {
        int slot = HomeLayout.slotAt(x, y, grid.left(), grid.top(), grid.pitch(), grid.rowHeight(),
                grid.columns(), grid.rows());
        return HomeLayout.dropIndex(page, slot, grid.pageSize(), count);
    }

    private String hitTile(List<String> tiles, double x, double y) {
        int slot = grid.hit(x, y);
        int index = page * grid.pageSize() + slot;
        return slot >= 0 && index < tiles.size() ? tiles.get(index) : null;
    }

    private boolean clickPageControl(double x, double y, int count) {
        if (HomeLayout.pageCount(count, grid.pageSize()) <= 1) return false;
        int center = grid.left() + grid.width() / 2;
        if (!contains(x, y, center - 34, FolderPanel.pageControlY(grid, picker) - 1, 68, font.lineHeight + 2)) return false;
        if (x < center - 12) stepPage(-1);
        if (x > center + 12) stepPage(1);
        return true;
    }

    private boolean withinRows(double x, double y) {
        return grid.containsPanel(x, y)
                && contains(x, y, grid.left() - 6, grid.top(), grid.width() + 12, grid.rows() * grid.rowHeight());
    }

    private boolean onFooter(double x, double y) {
        return contains(x, y, grid.controlsLeft(), grid.footerY(), grid.controlsWidth(), FOOTER_HEIGHT);
    }

    private boolean onTitle(double x, double y) {
        return contains(x, y, grid.titleLeft(), grid.titleY() - 3, grid.titleWidth(), 14);
    }

    private boolean onLeft(double x) {
        return x < grid.left() + grid.width() / 2.0;
    }

    private static boolean contains(double x, double y, int left, int top, int w, int h) {
        return x >= left && x < left + w && y >= top && y < top + h;
    }
}
