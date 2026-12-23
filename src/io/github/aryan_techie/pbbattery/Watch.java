package io.github.aryan_techie.pbbattery;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import io.github.aryan_techie.pbbattery.Rules.Say;

/** Listens to Android's battery messages and shows the reminders. No polling, no network. */
public final class Watch extends Service {
    private static final String TAG = "PBBattery", STATUS = "status", REMINDERS = "reminders";
    private static final int STATUS_ID = 1, REMINDER_ID = 2;
    /** Android 14+ lets people swipe the status entry away. Then it stays away until the app is opened again. */
    private static final String SWIPED = "swiped";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Rules rules = new Rules();
    private final Pace pace = new Pace();
    private final Runnable again = () -> take(Reading.now(this));
    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { take(Reading.of(i)); }
    };
    private Store store;
    private Card card;
    private NotificationManager notifications;
    private PowerManager power;
    private PowerManager.WakeLock awake;
    private boolean listening, swiped;
    private String status;

    /** Starts, stops or updates the service to match the settings. */
    static void sync(Context c) { c.startForegroundService(new Intent(c, Watch.class)); }

    @Override public void onCreate() {
        store = new Store(this);
        card = Card.of(this);
        power = getSystemService(PowerManager.class);
        awake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pbbattery:grace");
        awake.setReferenceCounted(false);
        notifications = getSystemService(NotificationManager.class);
        channel(STATUS, R.string.channel_status, R.string.channel_status_about, NotificationManager.IMPORTANCE_LOW);
        channel(REMINDERS, R.string.channel_reminders, R.string.channel_reminders_about, NotificationManager.IMPORTANCE_HIGH);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (listening && i != null && SWIPED.equals(i.getAction())) {
            swiped = true;
            return START_STICKY;
        }
        swiped = false;
        rules.limits(store.low(), store.high());
        Reading now = Reading.now(this);
        status = now == null ? getString(R.string.status_waiting) : describe(now);
        try {
            startForeground(STATUS_ID, statusEntry());
        } catch (IllegalStateException e) {             // Android 12+ may refuse this after it stopped the app itself
            Log.w(TAG, "not allowed to run in the background", e);
            notifications.notify(REMINDER_ID, reminder(getString(R.string.blocked), getString(R.string.blocked_about)));
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!store.on()) {
            Log.i(TAG, "reminders are off");
            notifications.cancel(REMINDER_ID);
            card.close();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (listening) {
            take(now);                                  // the limits may have changed
        } else {
            listening = true;
            store.restore(rules, pace);
            Log.i(TAG, "listening, limits " + rules.low() + "% and " + rules.high() + "%");
            registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));    // answers at once
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (listening) unregisterReceiver(battery);
        handler.removeCallbacksAndMessages(null);
        if (awake.isHeld()) awake.release();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    private void take(Reading r) {
        if (r == null) return;
        long now = SystemClock.elapsedRealtime();
        boolean moved = rules.plugged() != (r.on ? 1 : 0);
        Say say = rules.reading(r.level, r.on, now);
        if (moved || !pace.started()) pace.start(r.level, now);
        store.save(rules, pace);
        checkAgain(rules.recheck(now));
        updateStatus(r);
        if (moved) notifications.cancel(REMINDER_ID);
        if (say != Say.NOTHING) show(say, r);
        else if (moved) card.close();                   // whatever it says is no longer true
    }

    private void show(Say say, Reading r) {
        Log.i(TAG, say + " at " + r.level + "%");
        if (say == Say.CHARGING || say == Say.STOPPED) {
            boolean on = say == Say.CHARGING;
            card.tell(getString(on ? R.string.charging : R.string.stopped),
                    getString(R.string.next_reminder, r.level, on ? rules.high() : rules.low()), r.level, on, null);
            return;
        }
        boolean low = say == Say.CONNECT;
        String title = getString(R.string.battery_at, r.level), sub = getString(low ? R.string.connect : R.string.disconnect);
        boolean visible = power.isInteractive() && !getSystemService(KeyguardManager.class).isKeyguardLocked();
        lightScreen();
        boolean shown = card.ask(title, sub, r.level, low ? Look.RED : Look.GREEN, r.rows(this, pace), false, null);
        if (shown && visible) return;
        Log.i(TAG, "popup may not be seen, sending a notification too");
        notifications.notify(REMINDER_ID, reminder(title, sub));
    }

    /** Calls the rules again after the grace period, and keeps the processor awake until then. */
    private void checkAgain(long wait) {
        handler.removeCallbacks(again);
        if (wait < 0) {
            if (awake.isHeld()) awake.release();
            return;
        }
        awake.acquire(wait + 5_000);
        handler.postDelayed(again, wait);
    }

    @SuppressWarnings("deprecation") private void lightScreen() {
        if (power.isInteractive()) return;
        power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "pbbattery:screen").acquire(20_000);
    }

    private void channel(String id, int name, int about, int importance) {
        NotificationChannel c = new NotificationChannel(id, getString(name), importance);
        c.setDescription(getString(about));
        c.setShowBadge(false);
        notifications.createNotificationChannel(c);
    }

    private void updateStatus(Reading r) {
        String now = describe(r);
        if (now.equals(status)) return;
        status = now;
        if (!swiped) notifications.notify(STATUS_ID, statusEntry());
    }

    private String describe(Reading r) {
        switch (rules.needs(r.level, r.on)) {
            case CONNECT: return getString(R.string.status_connect, r.level);
            case DISCONNECT: return getString(R.string.status_disconnect, r.level);
            default: return getString(r.on ? R.string.status_charging : R.string.status_level, r.level);
        }
    }

    private Notification statusEntry() {
        PendingIntent gone = PendingIntent.getService(this, 0, new Intent(this, Watch.class).setAction(SWIPED), PendingIntent.FLAG_IMMUTABLE);
        return entry(STATUS, getString(R.string.app), status).setOngoing(true).setDeleteIntent(gone).build();
    }

    private Notification reminder(String title, String text) {
        return entry(REMINDERS, title, text).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER).build();
    }

    private Notification.Builder entry(String channel, String title, String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, Main.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, channel).setSmallIcon(R.drawable.status).setColor(Look.GREEN)
                .setContentTitle(title).setContentText(text).setShowWhen(false).setContentIntent(open);
    }
}
