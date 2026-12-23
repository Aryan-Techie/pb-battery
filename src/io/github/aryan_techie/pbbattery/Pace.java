package io.github.aryan_techie.pbbattery;

/** How fast the battery fills or drains, measured since the cable last moved. No Android code. */
final class Pace {
    /** Before this much time and change, any figure would be a guess. */
    private static final long MIN_TIME = 10 * 60_000;
    private static final int MIN_CHANGE = 2;

    private int from = -1;
    private long since;

    int from() { return from; }
    long since() { return since; }
    boolean started() { return from >= 0; }

    void start(int level, long now) {
        from = level;
        since = now;
    }

    /** Percent per hour, or 0 if it is too early to tell. */
    double perHour(int level, long now) {
        long time = now - since;
        int change = Math.abs(level - from);
        if (!started() || time < MIN_TIME || change < MIN_CHANGE) return 0;
        return change * 3_600_000.0 / time;
    }

    /** Minutes until full (charging) or empty (draining), or -1 if unknown. */
    int minutesLeft(int level, boolean on, long now) {
        double rate = perHour(level, now);
        boolean rightWay = on ? level > from : level < from;
        if (rate <= 0 || !rightWay) return -1;
        return (int) Math.round((on ? 100 - level : level) / rate * 60);
    }

    /**
     * Battery current in mA. Android documents microamps, but some phones report milliamps, and
     * phones that cannot measure it answer with an extreme value. Returns -1 if unknown.
     */
    static int milliamps(long raw) {
        if (raw == 0 || raw == Long.MIN_VALUE || raw == Integer.MIN_VALUE) return -1;
        long size = Math.abs(raw);
        if (size > 10_000) size /= 1000;                // no phone battery moves 10 A
        return size > 10_000 ? -1 : (int) size;
    }
}
