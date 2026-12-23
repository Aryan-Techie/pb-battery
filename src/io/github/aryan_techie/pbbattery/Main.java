package io.github.aryan_techie.pbbattery;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import io.github.aryan_techie.pbbattery.Rules.Say;

/** The only screen: the battery now, the two limits, the permissions and a demo. */
public final class Main extends Activity {
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT, FULL = ViewGroup.LayoutParams.MATCH_PARENT;
    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };
    private Store store;
    private BatteryIcon icon;
    private TextView level, now;
    private Limit low, high;
    private Permission popups, notifications, background;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new Store(this);
        boolean wide = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout left = column(), right = column();

        left.addView(header());
        low = new Limit(R.string.connect_at, Look.RED, Rules.LOW_MIN, Rules.LOW_MAX);
        high = new Limit(R.string.disconnect_at, Look.GREEN, Rules.HIGH_MIN, Rules.HIGH_MAX);
        left.addView(card(onOff(), low.view, high.view), gap(16));

        right.addView(label(getString(R.string.permissions), 15, Look.SOFT, true), inset());
        popups = new Permission(R.string.popups, R.string.popups_about, R.string.allow, R.string.allowed, this::openPopups);
        notifications = new Permission(R.string.notifications, R.string.notifications_about, R.string.allow, R.string.allowed, this::openNotifications);
        background = new Permission(R.string.background, R.string.background_about, R.string.turn_off, R.string.is_off, this::openBackground);
        right.addView(card(popups.view, notifications.view, background.view), gap(10));
        right.addView(button(R.string.show_demo, this::demo), gap(12));
        right.addView(label(getString(R.string.version, versionName()), 13, Look.FAINT, false), inset());

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int pad = dp(20);
        page.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(wide ? 0 : FULL, WRAP, wide ? 1 : 0);
        if (wide) second.setMarginStart(dp(20));
        else second.topMargin = dp(28);
        page.addView(left, new LinearLayout.LayoutParams(wide ? 0 : FULL, WRAP, wide ? 1 : 0));
        page.addView(right, second);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Look.BLACK);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(page);
        if (Build.VERSION.SDK_INT >= 30) scroll.setOnApplyWindowInsetsListener((v, in) -> {   // Android 15+ draws under the system bars
            Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return in;
        });
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        refresh();
        if (store.on()) Watch.sync(this);
    }

    @Override protected void onPause() {
        super.onPause();
        unregisterReceiver(battery);
    }

    private void refresh() {
        boolean canPop = Settings.canDrawOverlays(this), canNotify = getSystemService(NotificationManager.class).areNotificationsEnabled();
        popups.set(canPop);
        notifications.set(canNotify);
        background.set(getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()));
        low.set(store.low(), store.on());
        high.set(store.high(), store.on());

        Reading r = Reading.now(this);
        if (r == null) return;                          // no battery, for example on some emulators
        Rules rules = new Rules();
        rules.limits(store.low(), store.high());
        icon.set(r.level, rules.needs(r.level, r.on) == Say.CONNECT ? Look.RED : Look.GREEN, r.on);
        level.setText(getString(R.string.percent, r.level));
        boolean hidden = store.on() && !canPop && !canNotify;
        now.setTextColor(hidden ? Look.RED : Look.SOFT);
        now.setText(!store.on() ? getString(R.string.now_off) : hidden ? getString(R.string.now_hidden)
                : getString(r.on ? R.string.now_charging : R.string.now_draining, r.on ? store.high() : store.low()));
    }

    private void changed() {
        Watch.sync(this);
        refresh();
    }

    private void demo() {
        if (Settings.canDrawOverlays(this)) Demo.run(getApplicationContext(), store.low(), store.high());
        else Toast.makeText(this, R.string.demo_needs_popups, Toast.LENGTH_LONG).show();
    }

    // Permissions: each row opens the matching Android screen, also when it is already allowed.

    private void openPopups() {
        open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, itself()));
    }

    private void openNotifications() {
        boolean canAsk = Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && (!store.askedNotifications() || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS));
        if (canAsk) {
            store.askedNotifications(true);
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else {                                        // older Android, or refused before: only the settings can change it
            open(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    private void openBackground() {
        boolean free = getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        open(free ? new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                : new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, itself()));
    }

    /** Some phones leave these screens out; the app's own page always exists. */
    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, itself()));
        }
    }

    private Uri itself() { return Uri.fromParts("package", getPackageName(), null); }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    // The pieces of the screen.

    private View header() {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        icon = new BatteryIcon(this);
        head.addView(icon, new LinearLayout.LayoutParams(dp(68), dp(68)));
        LinearLayout words = column();
        level = label("", 44, Look.TEXT, true);
        now = label("", 16, Look.SOFT, false);
        now.setSingleLine(false);
        words.addView(level);
        words.addView(now);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
        p.setMarginStart(dp(16));
        head.addView(words, p);
        return head;
    }

    private View onOff() {
        Switch s = new Switch(this);
        s.setText(R.string.reminders);
        s.setTextSize(18);
        s.setTextColor(Look.TEXT);
        s.setMinHeight(dp(60));
        s.setPadding(dp(16), 0, dp(12), 0);
        s.setSaveEnabled(false);                        // the store knows better than the saved screen
        s.setChecked(store.on());
        s.setOnCheckedChangeListener((v, on) -> {
            store.on(on);
            changed();
        });
        return s;
    }

    private View button(int text, Runnable action) {
        TextView b = label(getString(text), 18, Look.TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(56));
        b.setBackground(Look.rounded(Look.CARD, dp(18)));
        press(b, action);
        return b;
    }

    /** Rows on a dark card with thin lines between them. */
    private View card(View... rows) {
        LinearLayout card = column();
        card.setBackground(Look.rounded(Look.CARD, dp(18)));
        card.setClipToOutline(true);
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) {
                View line = new View(this);
                line.setBackgroundColor(Look.LINE);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(FULL, 1);
                p.setMarginStart(dp(16));
                card.addView(line, p);
            }
            card.addView(rows[i], new LinearLayout.LayoutParams(FULL, WRAP));
        }
        return card;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(16), dp(8), dp(12), dp(8));
        return row;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView label(CharSequence s, int sp, int color, boolean strong) {
        return Look.text(this, s, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics()), color, strong);
    }

    private LinearLayout.LayoutParams gap(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(FULL, WRAP);
        p.topMargin = dp(top);
        return p;
    }

    private LinearLayout.LayoutParams inset() {
        LinearLayout.LayoutParams p = gap(12);
        p.setMarginStart(dp(16));
        return p;
    }

    private void press(View v, Runnable action) {
        TypedArray a = obtainStyledAttributes(new int[]{android.R.attr.selectableItemBackground});
        v.setForeground(a.getDrawable(0));
        a.recycle();
        v.setClipToOutline(true);
        v.setOnClickListener(x -> action.run());
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /** One limit with a button on each side. */
    private final class Limit {
        final LinearLayout view = row();
        private final TextView value, less, more;
        private final int min, max;
        private final boolean isLow;

        Limit(int name, int color, int min, int max) {
            this.min = min;
            this.max = max;
            isLow = color == Look.RED;
            String title = getString(name);
            view.addView(label(title, 18, Look.TEXT, false), new LinearLayout.LayoutParams(0, WRAP, 1));
            less = step("\u2212", getString(R.string.lower, title), -Rules.STEP);
            more = step("+", getString(R.string.raise, title), Rules.STEP);
            value = label("", 28, color, true);
            value.setGravity(Gravity.CENTER);
            value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            LinearLayout.LayoutParams round = new LinearLayout.LayoutParams(dp(48), dp(48));
            view.addView(less, round);
            view.addView(value, new LinearLayout.LayoutParams(Math.max(dp(88), Math.round(value.getPaint().measureText("100%")) + dp(16)), WRAP));
            view.addView(more, round);
        }

        private TextView step(String sign, String about, int by) {
            TextView b = label(sign, 26, Look.TEXT, false);
            b.setGravity(Gravity.CENTER);
            b.setBackground(Look.rounded(Look.BUTTON, dp(24)));
            b.setContentDescription(about);
            press(b, () -> {
                int next = Math.max(min, Math.min(max, (isLow ? store.low() : store.high()) + by));
                if (isLow) store.low(next);
                else store.high(next);
                changed();
            });
            return b;
        }

        void set(int percent, boolean on) {
            value.setText(getString(R.string.percent, percent));
            view.setAlpha(on ? 1 : .45f);
            enable(less, on && percent > min);
            enable(more, on && percent < max);
        }

        private void enable(View b, boolean on) {
            b.setEnabled(on);
            b.setAlpha(on || !store.on() ? 1 : .35f);
        }
    }

    /** One permission: what it is for, and its state. */
    private final class Permission {
        final LinearLayout view = row();
        private final TextView state;
        private final int missing, given;

        Permission(int name, int about, int missing, int given, Runnable action) {
            this.missing = missing;
            this.given = given;
            LinearLayout words = column();
            words.addView(label(getString(name), 18, Look.TEXT, false));
            TextView why = label(getString(about), 14, Look.SOFT, false);
            why.setSingleLine(false);
            why.setPadding(0, dp(3), 0, 0);
            words.addView(why);
            state = label("", 16, Look.TEXT, true);
            state.setGravity(Gravity.CENTER);
            state.setMinHeight(dp(36));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
            p.setMarginEnd(dp(12));
            view.addView(words, p);
            view.addView(state);
            press(view, action);
        }

        void set(boolean ok) {
            state.setText(ok ? "\u2713 " + getString(given) : getString(missing));
            state.setTextColor(ok ? Look.SOFT : Look.BLACK);
            state.setBackground(ok ? null : Look.rounded(Look.GREEN, dp(18)));
            state.setPadding(ok ? 0 : dp(16), 0, ok ? dp(4) : dp(16), 0);
        }
    }
}
