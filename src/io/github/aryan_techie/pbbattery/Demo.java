package io.github.aryan_techie.pbbattery;

import android.content.Context;

/** The three popups one after another, with sample numbers. A real reminder replaces them. */
final class Demo {
    private Demo() { }

    static void run(Context c, int low, int high) {
        Card card = Card.of(c);
        card.later(() -> card.ask(c.getString(R.string.battery_at, low), c.getString(R.string.connect),
                low, Look.RED, rows(c, false, low), true, () ->
        card.later(() -> card.tell(c.getString(R.string.charging), c.getString(R.string.next_reminder, low, high),
                low, true, () ->
        card.later(() -> card.ask(c.getString(R.string.battery_at, high), c.getString(R.string.disconnect),
                high, Look.GREEN, rows(c, true, 100 - high), true, null), 500)), 500)), 300);
    }

    /** percent is what is left to drain, or to fill. */
    private static String[][] rows(Context c, boolean on, int percent) {
        int perHour = on ? 41 : 6, minutes = percent * 60 / perHour;
        return new String[][]{
                {c.getString(R.string.charger), c.getString(on ? R.string.connected : R.string.not_connected)},
                {c.getString(on ? R.string.charging_speed : R.string.drain),
                        c.getString(R.string.both, c.getString(R.string.per_hour, perHour), c.getString(R.string.milliamps, on ? 1850 : 260))},
                percent == 0 ? null : new String[]{c.getString(on ? R.string.full_in : R.string.empty_in), Reading.duration(c, minutes)},
                {c.getString(R.string.temperature), c.getString(R.string.celsius, on ? 33 : 29)},
                {c.getString(R.string.voltage), c.getString(R.string.volts, on ? 4.21f : 3.68f)},
                {c.getString(R.string.health), c.getString(R.string.health_good)}};
    }
}
