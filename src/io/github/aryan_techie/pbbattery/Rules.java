package io.github.aryan_techie.pbbattery;

/**
 * Decides what to say and when. No Android code here, so every rule is tested on a computer.
 *
 * Feed it every battery reading, and feed it again when {@link #recheck} says so.
 */
final class Rules {
    enum Say { NOTHING, CONNECT, DISCONNECT, CHARGING, STOPPED }

    /** Default limits, and the range the settings screen allows. The two ranges never meet. */
    static final int LOW = 20, HIGH = 80, STEP = 5;
    static final int LOW_MIN = 5, LOW_MAX = 50, HIGH_MIN = 55, HIGH_MAX = 100;

    /**
     * How long the battery must stay past a limit, with the cable untouched, before the app asks.
     * A smart plug or a switched USB port may act on the same limit by itself, and a loose cable
     * may flicker. Neither needs a person.
     */
    static final long GRACE = 60_000;

    /** Further reminders after the first one, when nobody reacted. */
    private static final int[] LOWER = {15, 10, 5}, HIGHER = {90, 100};

    /** The level must come back this far inside the limits before the same reminder can repeat. */
    private static final int SLACK = 3;

    private int low = LOW, high = HIGH;
    /** The limit already reminded about since the cable last moved; 0 = none. */
    private int told;
    /** 1 = on the charger, 0 = not, -1 = never seen. */
    private int plugged = -1;
    /** False until the first reading after a start. */
    private boolean seen;
    /** When the reminder that is now waiting became due; -1 = none is waiting. */
    private long dueSince = -1;

    int low() { return low; }
    int high() { return high; }
    int told() { return told; }
    int plugged() { return plugged; }

    void limits(int low, int high) {
        this.low = Math.max(LOW_MIN, Math.min(LOW_MAX, low));
        this.high = Math.max(HIGH_MIN, Math.min(HIGH_MAX, high));
    }

    /** Continues where the app was before it, or the phone, restarted. */
    void restore(int told, int plugged) {
        this.told = told;
        this.plugged = plugged;
    }

    /** What the battery needs at this moment, ignoring what was already said. */
    Say needs(int level, boolean on) {
        return limit(level, on) == 0 ? Say.NOTHING : on ? Say.DISCONNECT : Say.CONNECT;
    }

    /** Takes a reading and returns what to show now. A returned reminder counts as shown. */
    Say reading(int level, boolean on, long now) {
        int side = on ? 1 : 0;
        boolean moved = side != plugged;
        // The cable moving is an answer only if the app asked, and only if it saw it happen.
        boolean answered = moved && seen && told != 0;
        seen = true;
        if (moved) {
            plugged = side;
            told = 0;
            dueSince = -1;
        } else if (on ? level < high - SLACK : level > low + SLACK) {
            told = 0;
        }

        int limit = limit(level, on);
        boolean due = limit != 0 && (told == 0 || (on ? limit > told : limit < told));
        if (!due) dueSince = -1;
        else if (dueSince < 0) dueSince = now;

        if (answered) return on ? Say.CHARGING : Say.STOPPED;
        if (!due || now - dueSince < GRACE) return Say.NOTHING;
        told = limit;
        dueSince = -1;
        return on ? Say.DISCONNECT : Say.CONNECT;
    }

    /** Milliseconds until {@link #reading} must be called again, or -1 if only a new reading matters. */
    long recheck(long now) {
        return dueSince < 0 ? -1 : Math.max(0, dueSince + GRACE - now);
    }

    /** The furthest limit this level has passed; 0 = the battery is fine. */
    private int limit(int level, boolean on) {
        int passed = 0;
        if (on) {
            if (level >= high) passed = high;
            for (int x : HIGHER) if (x > high && level >= x) passed = x;
        } else {
            if (level <= low) passed = low;
            for (int x : LOWER) if (x < low && level <= x) passed = x;
        }
        return passed;
    }
}
