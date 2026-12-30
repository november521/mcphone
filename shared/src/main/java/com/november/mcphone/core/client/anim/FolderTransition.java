package com.november.mcphone.core.client.anim;

import com.november.mcphone.core.client.anim.AppTransition.Icon;

/** 文件夹和桌面共用同一套缩略图坐标，全部相对设备屏幕左上角。 */
public final class FolderTransition {
    public static final int PREVIEW_COUNT = 4;
    private final Icon origin;
    private final AppTransition spring;
    private final boolean landscape;

    public FolderTransition(int width, int height, Icon origin, long now, boolean opening) {
        this.origin = origin;
        this.landscape = width > height;
        this.spring = new AppTransition(width, height, origin, now, opening, true);
    }

    public boolean opening() { return spring.opening(); }
    public boolean done(long time) { return spring.done(time); }
    public void reverse(long time) { spring.reverse(time); }

    /** 预览只有四格。排在其后的应用缩入中央，不覆盖其他成员的缩略图。 */
    public static Icon destination(Icon folder, int index) {
        if (index < 0 || index >= PREVIEW_COUNT) {
            return new Icon(folder.x() + folder.size() / 2f - 2, folder.y() + folder.size() / 2f - 2, 4);
        }
        int tile = (folder.size() - 6) / 2;
        return new Icon(folder.x() + 2 + index % 2 * (tile + 2),
                folder.y() + 2 + index / 2 * (tile + 2), tile);
    }

    public Frame at(long time) {
        var p = spring.progressAt(time);
        return new Frame(origin, landscape, p.x(), p.y(), p.amount(), p.depth());
    }

    public record Tile(float x, float y, float size, float opacity) {}

    public record Frame(Icon origin, boolean landscape, float x, float y, float progress, float depth) {
        public Tile member(int index, Icon target) {
            if (index >= 0 && index < PREVIEW_COUNT) {
                Icon start = destination(origin, index);
                // 四个预览图标分行错开，避免第二排跨到第一排时相互穿过。
                float bend = switch (index) {
                    case 0 -> landscape ? -2f : 0;
                    case 1 -> landscape ? -3f : -4.75f;
                    case 2 -> landscape ? 6.25f : 1.25f;
                    default -> landscape ? 6.25f : 8.5f;
                };
                return new Tile(mix(start.x(), target.x(), x),
                        mix(start.y(), target.y(), y) + bend * 4 * progress * (1 - progress),
                        mix(start.size(), target.size(), Math.min(x, y)), 1);
            }
            // 未展示的成员和“添加”稍晚从中心出现。
            float u = Math.max(0, (x - .18f) / .82f), v = Math.max(0, (y - .18f) / .82f);
            return new Tile(mix(origin.x() + origin.size() / 2f, target.x(), u),
                    mix(origin.y() + origin.size() / 2f, target.y(), v),
                    target.size() * Math.min(u, v), UiMotion.smooth(progress, .36f, .8f));
        }

        private static float mix(float a, float b, float t) { return a + (b - a) * t; }
    }
}
