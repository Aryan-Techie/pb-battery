package io.github.aryan_techie.pbbattery;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

/** Everything the app remembers: the user's choices, and where the rules were before a restart. */
final class Store {
    private final SharedPreferences choices, state;
    /** Counts phone restarts. Times measured before a restart mean nothing after it. */
    private final int boot;

    Store(Context c) {
        choices = c.getSharedPreferences("settings", Context.MODE_PRIVATE);
        state = c.getSharedPreferences("state", Context.MODE_PRIVATE);
        boot = Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    boolean on() { return choices.getBoolean("on", true); }
    int low() { return choices.getInt("low", Rules.LOW); }
    int high() { return choices.getInt("high", Rules.HIGH); }
    boolean askedNotifications() { return choices.getBoolean("asked_notifications", false); }

    void on(boolean on) { choices.edit().putBoolean("on", on).apply(); }
    void low(int percent) { choices.edit().putInt("low", percent).apply(); }
    void high(int percent) { choices.edit().putInt("high", percent).apply(); }
    void askedNotifications(boolean asked) { choices.edit().putBoolean("asked_notifications", asked).apply(); }

    void save(Rules rules, Pace pace) {
        state.edit().putInt("told", rules.told()).putInt("plugged", rules.plugged())
                .putInt("from", pace.from()).putLong("since", pace.since()).putInt("boot", boot).apply();
    }

    void restore(Rules rules, Pace pace) {
        rules.restore(state.getInt("told", 0), state.getInt("plugged", -1));
        if (state.getInt("boot", -1) == boot && state.getInt("from", -1) >= 0)
            pace.start(state.getInt("from", -1), state.getLong("since", 0));
    }
}
