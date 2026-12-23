package io.github.aryan_techie.pbbattery;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.SystemClock;

/** One battery reading, taken from Android's own battery message. */
final class Reading {
    final int level;
    final boolean on;
    private final int temperature, voltage, health;

    private Reading(int level, boolean on, int temperature, int voltage, int health) {
        this.level = level;
        this.on = on;
        this.temperature = temperature;
        this.voltage = voltage;
        this.health = health;
    }

    /** Null if the message has no level. */
    static Reading of(Intent i) {
        if (i == null) return null;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level < 0 || scale <= 0) return null;
        return new Reading(level * 100 / scale, i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
                i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0), i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0),
                i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0));
    }

    /** Android keeps the last battery message, so this answers at once. */
    static Reading now(Context c) {
        return of(c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
    }

    /** The details under a reminder: name, value. A null row is left out. */
    String[][] rows(Context c, Pace pace) {
        return new String[][]{
                {c.getString(R.string.charger), c.getString(on ? R.string.connected : R.string.not_connected)},
                speed(c, pace),
                timeLeft(c, pace),
                {c.getString(R.string.temperature), c.getString(R.string.celsius, Math.round(temperature / 10f))},
                {c.getString(R.string.voltage), c.getString(R.string.volts, voltage / 1000f)},
                {c.getString(R.string.health), c.getString(healthText())}};
    }

    private String[] speed(Context c, Pace pace) {
        long rate = Math.round(pace.perHour(level, SystemClock.elapsedRealtime()));
        int ma = Pace.milliamps(c.getSystemService(BatteryManager.class)
                .getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
        String perHour = c.getString(R.string.per_hour, rate), current = c.getString(R.string.milliamps, ma);
        if (rate <= 0 && ma < 0) return null;
        return new String[]{c.getString(on ? R.string.charging_speed : R.string.drain),
                rate <= 0 ? current : ma < 0 ? perHour : c.getString(R.string.both, perHour, current)};
    }

    private String[] timeLeft(Context c, Pace pace) {
        int m = pace.minutesLeft(level, on, SystemClock.elapsedRealtime());
        if (m <= 0) return null;
        return new String[]{c.getString(on ? R.string.full_in : R.string.empty_in), duration(c, m)};
    }

    static String duration(Context c, int minutes) {
        return minutes < 60 ? c.getString(R.string.about_minutes, minutes)
                : c.getString(R.string.about_hours, minutes / 60, minutes % 60);
    }

    private int healthText() {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return R.string.health_good;
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return R.string.health_hot;
            case BatteryManager.BATTERY_HEALTH_COLD: return R.string.health_cold;
            case BatteryManager.BATTERY_HEALTH_DEAD: return R.string.health_dead;
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return R.string.health_voltage;
            default: return R.string.health_unknown;
        }
    }
}
