import com.november.mcphone.core.client.anim.AppTransition.Icon;
import com.november.mcphone.core.client.anim.FolderTransition;
import com.november.mcphone.core.client.anim.UiMotion;

/** 展开、归位和反向都从同一组缩略图位置取样。 */
public class FolderTransitionTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void near(float actual, double expected) {
        check(Math.abs(actual - expected) < .001, "expected " + expected + ", got " + actual);
    }

    private static void path(int w, int h, Icon origin, int columns) {
        var motion = new FolderTransition(w, h, origin, 0, true);
        var start = motion.at(0);
        var full = motion.at(240);
        check(!motion.done(239) && motion.done(240), "opening time");
        near(start.depth(), 0);
        near(full.depth(), 1);
        for (int i = 0; i < columns * columns; i++) {
            var target = new Icon(20 + i % columns * 25, 30 + i / columns * 25, 20);
            var small = start.member(i, target);
            var end = full.member(i, target);
            if (i < 4) {
                near(small.x(), origin.x() + 2 + 9 * (i % 2));
                near(small.y(), origin.y() + 2 + 9 * (i / 2));
                near(small.size(), 7);
                near(small.opacity(), 1);
            } else {
                near(small.opacity(), 0);
                near(motion.at(20).member(i, target).opacity(), 0);
            }
            near(end.x(), target.x());
            near(end.y(), target.y());
            near(end.size(), 20);
            near(end.opacity(), 1);
        }
        var center = new Icon(origin.x() + 8, origin.y() + 8, 4);
        check(FolderTransition.destination(origin, 4).equals(center)
                && FolderTransition.destination(origin, 16).equals(center), "hidden slot");
        // 基准取自轻快版 HTML，手机和平板分别取靠右、靠左的图标。
        boolean tablet = w > h;
        var early = motion.at(60);
        near(early.x(), tablet ? .522557 : .557267);
        near(early.y(), tablet ? .536680 : .543023);
        near(early.depth(), tablet ? .596543 : .617204);
        motion.reverse(250);
        check(!motion.opening() && motion.at(250).equals(full), "start collapsing");
        near(motion.at(320).x(), tablet ? .255643 : .229493);
        check(!motion.done(439) && motion.done(440) && motion.at(440).equals(start), "back to preview");

        var quick = new FolderTransition(w, h, origin, 0, true);
        float before = (3 * early.x() - 4 * quick.at(59).x() + quick.at(58).x()) / 2;
        quick.reverse(60);
        check(quick.at(60).equals(early), "jump on back");
        near((-3 * early.x() + 4 * quick.at(61).x() - quick.at(62).x()) / 2, before);
        var turning = quick.at(125);
        quick.reverse(125);
        check(quick.at(125).equals(turning) && quick.at(126).x() < turning.x(), "jump on reopen");
        check(quick.opening() && quick.at(400).equals(full), "reopen incomplete");
    }

    public static void main(String[] args) {
        check(UiMotion.FOLDER_OPEN_MS == 240 && UiMotion.FOLDER_CLOSE_MS == 190, "folder preset");
        path(120, 200, new Icon(92, 16, 20), 3);
        path(240, 168, new Icon(5, 16, 20), 4);
        System.out.println("FolderTransitionTest OK");
    }
}
