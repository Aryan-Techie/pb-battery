package io.github.aryan_techie.pbbattery;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The popup, drawn over whatever is on screen. There is only ever one: a new one replaces the old.
 * Everything is sized by the short side of the screen, so it reads the same from a desk on any phone.
 */
final class Card {
    private static final long ASK_MS = 20_000, DEMO_MS = 6_000, TELL_MS = 6_000, AFTER_TOUCH_MS = 6_000;
    /** Room around the card inside its window, so the entry animation is not cut off. */
    private static final float ROOM = 2;
    private static Card only;

    private final Context app;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeUp = this::close;
    private Context context;                            // belongs to the popup's own window
    private WindowManager windows;
    private WindowManager.LayoutParams place;
    private FrameLayout root;
    private LinearLayout box;
    private Runnable afterClose;
    private boolean closing;
    private float unit;                                 // 1% of the short side of the screen

    private Card(Context app) { this.app = app; }

    static Card of(Context c) {
        if (only == null) only = new Card(c.getApplicationContext());
        return only;
    }

    /** A reminder with its details. Returns false if Android does not allow popups. */
    boolean ask(String title, String sub, int level, int color, String[][] rows, boolean demo, Runnable afterClose) {
        if (!prepare(true)) return false;
        LinearLayout head = head(title, sub, 4.4f, new BatteryIcon(context).set(level, color, false));
        box.addView(head, new LinearLayout.LayoutParams(-1, -2));
        View gap = new View(context);
        box.addView(gap, new LinearLayout.LayoutParams(1, px(2)));
        for (String[] r : rows) if (r != null) addRow(r[0], r[1]);
        TextView hint = text(app.getString(demo ? R.string.tap_to_close_demo : R.string.tap_to_close), 2.3f, Look.FAINT, true);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, px(1.2f), 0, 0);
        box.addView(hint, new LinearLayout.LayoutParams(-1, -2));
        return show(true, demo ? DEMO_MS : ASK_MS, afterClose);
    }

    /** The small one that confirms the cable moved. */
    boolean tell(String title, String sub, int level, boolean charging, Runnable afterClose) {
        if (!prepare(false)) return false;
        box.addView(head(title, sub, 3.9f, new BatteryIcon(context).set(level, Look.GREEN, charging)));
        return show(false, TELL_MS, afterClose);
    }

    /** Runs something later, unless another popup comes first. */
    void later(Runnable r, long ms) { handler.postDelayed(r, ms); }

    /** Slides the popup away. */
    void close() {
        handler.removeCallbacks(timeUp);
        if (root == null || closing) return;
        closing = true;
        final View going = root;
        box.animate().alpha(0).translationY(unit * 10).setDuration(220).setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    if (root != going) return;
                    Runnable next = afterClose;
                    remove();
                    if (next != null) next.run();
                });
    }

    private void remove() {
        handler.removeCallbacksAndMessages(null);
        if (root != null) windows.removeViewImmediate(root);
        root = null;
        box = null;
        afterClose = null;
        closing = false;
    }

    /** Clears the old popup and starts an empty box. */
    private boolean prepare(boolean big) {
        remove();
        if (!Settings.canDrawOverlays(app)) return false;
        if (context == null) openWindowContext();
        Point screen = screen();
        unit = Math.min(screen.x, screen.y) / 100f;
        box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable back = Look.rounded(Look.BLACK, unit * (big ? 4.4f : 6.2f));
        back.setStroke(Math.max(1, px(.12f)), 0x33FFFFFF);
        box.setBackground(back);
        int p = px(big ? 2.6f : 1.9f);
        box.setPadding(p, p, p, p);
        return true;
    }

    private boolean show(boolean big, long ms, Runnable afterClose) {
        root = new FrameLayout(context) {
            @Override protected void onConfigurationChanged(Configuration c) {
                super.onConfigurationChanged(c);
                if (root != this) return;
                place.width = width(big);               // the phone was turned while the popup is open
                windows.updateViewLayout(this, place);
            }
        };
        int room = px(ROOM);
        root.setPadding(room, room, room, room);
        root.setClipToPadding(false);
        root.addView(box, new FrameLayout.LayoutParams(big ? -1 : -2, -2));
        root.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE);
        root.setOnClickListener(v -> close());
        root.setOnTouchListener(new Drag());

        place = new WindowManager.LayoutParams(width(big), -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        place.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        place.y = home();
        if (Build.VERSION.SDK_INT >= 28)                // stay in the middle when the camera hole is at one side
            place.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        place.setTitle("PB Battery popup");
        try {
            windows.addView(root, place);
        } catch (WindowManager.BadTokenException e) {   // the permission was taken away a moment ago
            root = null;
            return false;
        }
        this.afterClose = afterClose;
        box.setAlpha(0);
        box.setTranslationY(unit * 14);
        box.setScaleX(.9f);
        box.setScaleY(.9f);
        box.animate().alpha(1).translationY(0).scaleX(1).scaleY(1).setDuration(450).setInterpolator(new OvershootInterpolator(1.1f));
        handler.postDelayed(timeUp, ms);
        return true;
    }

    private LinearLayout head(String title, String sub, float size, BatteryIcon icon) {
        LinearLayout head = new LinearLayout(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(icon, new LinearLayout.LayoutParams(px(8.6f), px(8.6f)));
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(title, size, Look.TEXT, true));
        words.addView(text(sub, 3.1f, Look.SOFT, false));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.setMarginStart(px(2.2f));
        wp.setMarginEnd(px(2.4f));
        head.addView(words, wp);
        return head;
    }

    private void addRow(String name, String value) {
        View line = new View(context);
        line.setBackgroundColor(Look.LINE);
        box.addView(line, new LinearLayout.LayoutParams(-1, 1));
        LinearLayout row = new LinearLayout(context);
        row.setPadding(0, px(1.1f), 0, px(1.1f));
        row.addView(text(name, 3, Look.SOFT, false), new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(value, 3, Look.TEXT, true));
        box.addView(row);
    }

    private TextView text(String s, float size, int color, boolean strong) {
        TextView t = Look.text(context, s, unit * size, color, strong);
        t.setPadding(0, px(.3f), 0, px(.3f));
        return t;
    }

    private int px(float units) { return Math.round(unit * units); }

    /** Distance from the bottom of the usable screen. */
    private int home() { return px(3.2f - ROOM); }

    private int width(boolean big) {
        if (!big) return WindowManager.LayoutParams.WRAP_CONTENT;
        return Math.round(Math.min(screen().x * .9f, unit * 118)) + 2 * px(ROOM);
    }

    /** Android 11+ wants popups to be made with a context that belongs to a window. */
    private void openWindowContext() {
        context = app;
        if (Build.VERSION.SDK_INT >= 30) {
            Display display = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            context = app.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        windows = context.getSystemService(WindowManager.class);
    }

    @SuppressWarnings("deprecation") private Point screen() {
        Point size = new Point();
        if (Build.VERSION.SDK_INT >= 30) {
            Rect r = windows.getMaximumWindowMetrics().getBounds();
            size.set(r.width(), r.height());
        } else {
            windows.getDefaultDisplay().getRealSize(size);
        }
        return size;
    }

    /** A tap closes the popup. Dragging it sideways or down throws it away; a short drag springs back. */
    private final class Drag implements View.OnTouchListener {
        private float startX, startY, dx, dy;

        @Override public boolean onTouch(View v, MotionEvent e) {
            if (v != root || closing) return true;
            dx = e.getRawX() - startX;
            dy = Math.max(0, e.getRawY() - startY);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = e.getRawX();
                    startY = e.getRawY();
                    handler.removeCallbacks(timeUp);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    move(dx, dy);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (Math.abs(dx) + dy < unit * 3) v.performClick();
                    else if (Math.abs(dx) > unit * 14 || dy > unit * 9) close();
                    else springBack();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    springBack();
                    return true;
                default:
                    return true;
            }
        }

        private void move(float x, float y) {
            place.x = Math.round(x);
            place.y = home() - Math.round(y);
            windows.updateViewLayout(root, place);
            box.setAlpha(1 - Math.min(.7f, (Math.abs(x) + y) / (unit * 60)));
        }

        private void springBack() {
            final View held = root;
            final float x = dx, y = dy;
            ValueAnimator back = ValueAnimator.ofFloat(1, 0).setDuration(200);
            back.addUpdateListener(a -> {
                float left = (float) a.getAnimatedValue();
                if (root == held) move(x * left, y * left);
            });
            back.start();
            handler.postDelayed(timeUp, AFTER_TOUCH_MS);
        }
    }
}
