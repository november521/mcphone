package com.november.mcphone.core.client.anim;

/**
 * 轻快版的解析弹簧。坐标相对于屏幕左上角，时间来自单调时钟，独立于 tick 与帧率。
 * 每个轴的两条边共享进度，边角图标靠外的一条边不会先往内走再折返。
 */
public final class AppTransition {
    public record Icon(float x, float y, int size) {}

    public record Frame(float x, float y, float width, float height, float progress, float depth) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    private record Value(double position, double velocity) {}
    private record State(Value horizontal, Value vertical, Value depth) {
        double progress() { return clamp((horizontal.position + vertical.position) * 0.5); }
    }

    private static final Value ZERO = new Value(0, 0), ONE = new Value(1, 0);
    private static final State ICON = new State(ZERO, ZERO, ZERO), FULL = new State(ONE, ONE, ONE);
    private final int screenW, screenH;
    private final Icon icon;
    private final double distanceFactor;
    private long start;
    private double duration, pace;
    private boolean opening;
    private State from;

    public AppTransition(int width, int height, Icon icon, long now, boolean opening) {
        this.screenW = width;
        this.screenH = height;
        this.icon = icon;
        double dx = width - icon.size, dy = height - icon.size;
        double travel = Math.hypot(Math.max(icon.x, dx - icon.x), Math.max(icon.y, dy - icon.y));
        distanceFactor = Math.max(0.59, Math.min(1.0, 0.56 * Math.hypot(dx, dy) / travel));
        begin(opening ? ICON : FULL, now, opening);
    }

    public boolean opening() { return opening; }
    public boolean done(long now) { return now - start >= duration; }

    public void reverse(long now) {
        begin(sample(now), now, !opening);
    }

    private void begin(State current, long now, boolean expand) {
        from = current;
        start = now;
        opening = expand;
        double gap = expand ? 1 - current.progress() : current.progress();
        double speed = Math.max(Math.abs(current.depth.velocity),
                Math.max(Math.abs(current.horizontal.velocity), Math.abs(current.vertical.velocity)));
        duration = gap == 0 && speed == 0 ? 0 : (expand ? UiMotion.APP_OPEN_MS : UiMotion.APP_CLOSE_MS)
                * (0.74 + 0.26 * Math.sqrt(clamp(gap + speed / 20)));
        pace = 1 - (1 - distanceFactor) * gap * (expand ? 1 : 0.79);
    }

    public Frame at(long now) {
        State state = sample(now);
        double x = clamp(state.horizontal.position), y = clamp(state.vertical.position);
        return new Frame((float) (icon.x * (1 - x)), (float) (icon.y * (1 - y)),
                (float) (icon.size + (screenW - icon.size) * x),
                (float) (icon.size + (screenH - icon.size) * y),
                (float) state.progress(), (float) clamp(state.depth.position));
    }

    private State sample(long now) {
        if (done(now)) return opening ? FULL : ICON;
        if (now <= start) return from;
        double u = (now - start) / duration;
        // 长行程在起步阶段减速，后段逐渐追平；反向时换算速度也要用同一个时间导数。
        double ramp = (1 - pace) * u * u;
        double seconds = (now - start) * 0.001 * (pace + ramp);
        double rate = pace + 3 * ramp;
        double end = clamp((u - 0.76) / 0.24);
        double tail = 1 - end * end * (3 - 2 * end);
        double slope = -6 * end * (1 - end) * 1000 / (0.24 * duration);
        double w = 22.5 * (opening ? 1 : 1.116);
        return new State(
                spring(from.horizontal, w * (screenW > screenH ? 1 : 1.026), 0.95, seconds, rate, tail, slope),
                spring(from.vertical, w * (screenW > screenH ? 1.026 : 1), 0.95, seconds, rate, tail, slope),
                spring(from.depth, w * 1.15, 0.96, seconds, rate, tail, slope));
    }

    private Value spring(Value initial, double omega, double damping, double t, double rate,
                         double tail, double slope) {
        double goal = opening ? 1 : 0;
        double a = omega * damping, b = omega * Math.sqrt(1 - damping * damping);
        double d = initial.position - goal, e = (initial.velocity / pace + a * d) / b;
        double decay = Math.exp(-a * t), sin = Math.sin(b * t), cos = Math.cos(b * t);
        double delta = decay * (d * cos + e * sin);
        double velocity = (decay * b * (e * cos - d * sin) - a * delta) * rate;
        return new Value(goal + delta * tail, velocity * tail + delta * slope);
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
