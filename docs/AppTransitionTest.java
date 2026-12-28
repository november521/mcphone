import com.november.mcphone.core.client.anim.AppTransition;
import com.november.mcphone.core.client.anim.AppTransition.Frame;
import com.november.mcphone.core.client.anim.AppTransition.Icon;
import com.november.mcphone.core.client.anim.UiMotion;

/** 不需要窗口或 Minecraft 实例。基准坐标来自 V3 轻快版，HTML 的四个像素对应界面一格。 */
public class AppTransitionTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void near(float actual, double expected) {
        check(Math.abs(actual - expected) < .001, "expected " + expected + ", got " + actual);
    }

    private static void path(int w, int h, Icon icon) {
        AppTransition motion = new AppTransition(w, h, icon, 1000, true);
        Frame start = motion.at(1000);
        near(start.x(), icon.x());
        near(start.y(), icon.y());
        near(start.width(), icon.size());
        near(start.height(), icon.size());
        check(start.contains(icon.x() + 1, icon.y() + 1), "icon hit");
        check(!start.contains(icon.x() - 1, icon.y() + 1), "outside hit");
        Frame previous = start;
        for (int ms = 1; ms <= 385; ms++) {
            Frame f = motion.at(1000 + ms);
            check(f.x() <= previous.x() && f.y() <= previous.y(), "near edge reversed");
            check(f.x() + f.width() + .0001 >= previous.x() + previous.width()
                    && f.y() + f.height() + .0001 >= previous.y() + previous.height(), "far edge reversed");
            check(f.x() >= 0 && f.y() >= 0 && f.x() + f.width() <= w + .0001
                    && f.y() + f.height() <= h + .0001, "outside device");
            previous = f;
        }
        check(!motion.done(1384) && motion.done(1385), "opening time");
        near(previous.width(), w);
        near(previous.height(), h);
        near(previous.progress(), 1);
        motion.reverse(1500);
        check(!motion.opening() && motion.at(1500).equals(previous), "close from full size");
        check(!motion.done(1817) && motion.done(1818), "closing time");
        check(motion.at(1818).equals(start), "wrong landing");
        check(motion.at(9000).equals(start), "late frame");
    }

    public static void main(String[] args) {
        check(UiMotion.APP_OPEN_MS == 385 && UiMotion.APP_CLOSE_MS == 318, "fast preset");
        for (int i = 0; i < 14; i++) {
            path(120, 200, new Icon(8 + i % 4 * 28, 16 + i / 4 * 29, 20));
            path(240, 168, new Icon(5 + i % 8 * 28, 16 + i / 8 * 29, 20));
        }
        path(120, 200, new Icon(24.25f, 66.5f, 16));
        AppTransition immediate = new AppTransition(120, 200, new Icon(8, 16, 20), 500, true);
        Frame initial = immediate.at(500);
        immediate.reverse(500);
        check(immediate.done(500) && immediate.at(500).equals(initial), "same-frame return blocks input");
        AppTransition phone = new AppTransition(120, 200, new Icon(92, 16, 20), 0, true);
        AppTransition tablet = new AppTransition(240, 168, new Icon(5, 16, 20), 0, true);
        near(phone.at(100).x(), 50.9098);
        near(phone.at(100).y(), 9.0648);
        near(phone.at(200).progress(), .860568);
        near(tablet.at(100).x(), 2.9198);
        near(tablet.at(100).y(), 9.1363);
        near(tablet.at(200).progress(), .850851);
        tablet.reverse(500);
        near(tablet.at(600).progress(), .445952);
        // 不依赖上一帧；反向时保持位置以及一阶速度，正在收回时也能再次展开。
        Frame turning = phone.at(100);
        // 转向前后的加速度不同，分别用三点单侧差分估计同一时刻的速度。
        float before = (3 * turning.width() - 4 * phone.at(99).width() + phone.at(98).width()) / 2;
        phone.reverse(100);
        check(phone.at(100).equals(turning), "jump on back");
        float after = (-3 * turning.width() + 4 * phone.at(101).width() - phone.at(102).width()) / 2;
        near(before, .55947);
        near(after, before);
        near(phone.at(101).width(), 65.2001);
        Frame returning = phone.at(187);
        near(returning.width(), 44.9089);
        phone.reverse(187);
        check(phone.at(187).equals(returning) && phone.at(188).width() < returning.width(), "jump on reopen");
        check(phone.opening() && phone.done(600), "reopen incomplete");
        near(phone.at(600).width(), 120);
        System.out.println("AppTransitionTest OK");
    }
}
