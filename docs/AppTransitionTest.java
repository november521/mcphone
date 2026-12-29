import com.november.mcphone.core.client.anim.AppTransition;
import com.november.mcphone.core.client.anim.AppTransition.Frame;
import com.november.mcphone.core.client.anim.AppTransition.Icon;
import com.november.mcphone.core.client.anim.UiMotion;

/** 手机和平板的应用开合曲线、边界与反向连续性，不需要窗口或 Minecraft 实例。 */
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
        for (int ms = 1; ms <= UiMotion.APP_OPEN_MS; ms++) {
            Frame f = motion.at(1000 + ms);
            check(f.x() <= previous.x() && f.y() <= previous.y(), "near edge reversed");
            check(f.x() + f.width() + .0001 >= previous.x() + previous.width()
                    && f.y() + f.height() + .0001 >= previous.y() + previous.height(), "far edge reversed");
            check(f.x() >= 0 && f.y() >= 0 && f.x() + f.width() <= w + .0001
                    && f.y() + f.height() <= h + .0001, "outside device");
            previous = f;
        }
        long opened = 1000 + UiMotion.APP_OPEN_MS;
        check(!motion.done(opened - 1) && motion.done(opened), "opening time");
        near(previous.width(), w);
        near(previous.height(), h);
        near(previous.progress(), 1);
        motion.reverse(1500);
        check(!motion.opening() && motion.at(1500).equals(previous), "close from full size");
        long closed = 1500 + UiMotion.APP_CLOSE_MS;
        check(!motion.done(closed - 1) && motion.done(closed), "closing time");
        for (int ms = 1; ms <= UiMotion.APP_CLOSE_MS; ms++) {
            Frame f = motion.at(1500 + ms);
            check(f.width() <= previous.width() && f.height() <= previous.height(), "grew on return");
            check(f.x() >= previous.x() && f.y() >= previous.y(), "return near edge reversed");
            check(f.x() + f.width() <= previous.x() + previous.width() + .0001
                    && f.y() + f.height() <= previous.y() + previous.height() + .0001, "return far edge reversed");
            if (f.progress() <= .105f) near(f.width(), f.height());
            previous = f;
        }
        check(motion.at(closed).equals(start), "wrong landing");
        check(motion.at(9000).equals(start), "late frame");
    }

    public static void main(String[] args) {
        check(UiMotion.APP_OPEN_MS == 300 && UiMotion.APP_CLOSE_MS == 260, "app preset");
        for (int i = 0; i < 14; i++) {
            path(120, 200, new Icon(8 + i % 4 * 28, 16 + i / 4 * 29, 20));
            path(240, 168, new Icon(5 + i % 8 * 28, 16 + i / 8 * 29, 20));
        }
        path(120, 200, new Icon(24.25f, 66.5f, 16));
        path(120, 200, new Icon(103, 27, 7));
        path(240, 168, new Icon(13, 24, 4));
        AppTransition immediate = new AppTransition(120, 200, new Icon(8, 16, 20), 500, true);
        Frame initial = immediate.at(500);
        immediate.reverse(500);
        check(immediate.done(500) && immediate.at(500).equals(initial), "same-frame return blocks input");
        AppTransition phone = new AppTransition(120, 200, new Icon(92, 16, 20), 0, true);
        AppTransition tablet = new AppTransition(240, 168, new Icon(5, 16, 20), 0, true);
        near(phone.at(100).x(), 26.515123);
        near(phone.at(100).y(), 4.832787);
        near(phone.at(100).height(), 145.63115);
        near(phone.at(200).progress(), .979355);
        near(tablet.at(100).x(), 1.510246);
        near(tablet.at(100).width(), 173.54918);
        near(tablet.at(100).y(), 4.611327);
        near(tablet.at(200).progress(), .979355);
        var center = new AppTransition(120, 200, new Icon(50, 90, 20), 0, true);
        check(center.at(60).progress() > phone.at(60).progress() && phone.at(60).progress() > .4f,
                "edge launch too slow or no distance adjustment");
        tablet.reverse(500);
        near(tablet.at(600).progress(), .204652);
        // 不依赖上一帧；反向时保持位置以及一阶速度，正在收回时也能再次展开。
        Frame turning = phone.at(100);
        // 转向前后的加速度不同，用四点单侧差分减小快速弹簧的速度估计误差。
        float before = (11 * turning.width() - 18 * phone.at(99).width()
                + 9 * phone.at(98).width() - 2 * phone.at(97).width()) / 6;
        phone.reverse(100);
        check(phone.at(100).equals(turning), "jump on back");
        float after = (-11 * turning.width() + 18 * phone.at(101).width()
                - 9 * phone.at(102).width() + 2 * phone.at(103).width()) / 6;
        near(before, .57447);
        near(after, before);
        near(phone.at(101).width(), 91.70722);
        Frame returning = phone.at(187);
        near(returning.width(), 40.93926);
        phone.reverse(187);
        check(phone.at(187).equals(returning) && phone.at(188).width() < returning.width(), "jump on reopen");
        check(phone.opening() && phone.done(600), "reopen incomplete");
        near(phone.at(600).width(), 120);
        System.out.println("AppTransitionTest OK");
    }
}
