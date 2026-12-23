package io.github.aryan_techie.pbbattery;

import android.content.Context;

/** The three popups one after another, with sample numbers. A real reminder replaces them. */
final class Demo {
    private Demo() { }

    static void run(Context c, int low, int high) {
        Card card = Card.of(c);
        card.later(() -> card.ask(c.getString(R.string.battery_at, low), c.getString(R.string.connect),
                low, Look.RED, rows(c, false), true, () ->
        card.later(() -> card.tell(c.getString(R.string.charging), c.getString(R.string.next_reminder, low, high),
                low, true, () ->
        card.later(() -> card.ask(c.getString(R.string.battery_at, high), c.getString(R.string.disconnect),
                high, Look.GREEN, rows(c, true), true, null), 500)), 500)), 300);
    }

    private static String[][] rows(Context c, boolean on) {
        return new String[][]{
                {c.getString(R.string.charger), c.getString(on ? R.string.connected : R.string.not_connected)},
                {c.getString(on ? R.string.charging_speed : R.string.drain),
                        c.getString(R.string.both, c.getString(R.string.per_hour, on ? 41 : 6), c.getString(R.string.milliamps, on ? 1850 : 260))},
                {c.getString(on ? R.string.full_in : R.string.empty_in),
                        on ? c.getString(R.string.about_minutes, 29) : c.getString(R.string.about_hours, 3, 20)},
                {c.getString(R.string.temperature), c.getString(R.string.celsius, on ? 33 : 29)},
                {c.getString(R.string.voltage), c.getString(R.string.volts, on ? 4.21f : 3.68f)},
                {c.getString(R.string.health), c.getString(R.string.health_good)}};
    }
}
