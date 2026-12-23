package io.github.aryan_techie.pbbattery;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** A battery in a dark circle, filled to its level. Drawn in a 40 x 40 box and scaled to the view. */
final class BatteryIcon extends View {
    private static final float LEFT = 10.6f, RIGHT = 27.4f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bolt = new Path();
    private int level, color = Look.GREEN;
    private boolean charging;

    BatteryIcon(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);   // the text next to it says the same
        bolt.moveTo(20.6f, 11.6f);
        bolt.lineTo(14.6f, 21);
        bolt.lineTo(18.6f, 21);
        bolt.lineTo(17.6f, 28.4f);
        bolt.lineTo(23.6f, 19);
        bolt.lineTo(19.6f, 19);
        bolt.close();
    }

    BatteryIcon set(int level, int color, boolean charging) {
        this.level = Math.max(0, Math.min(100, level));
        this.color = color;
        this.charging = charging;
        invalidate();
        return this;
    }

    @Override protected void onDraw(Canvas g) {
        g.scale(getWidth() / 40f, getHeight() / 40f);
        fill(Look.BUTTON);
        g.drawCircle(20, 20, 20, paint);
        fill(Look.SOFT);
        g.drawRoundRect(31, 17.6f, 32.8f, 22.4f, .9f, .9f, paint);
        fill(color);
        g.drawRoundRect(LEFT, 15.6f, LEFT + Math.max(2.4f, (RIGHT - LEFT) * level / 100), 24.4f, 1.9f, 1.9f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f);
        paint.setColor(Look.SOFT);
        g.drawRoundRect(8.5f, 13.5f, 29.5f, 26.5f, 3.6f, 3.6f, paint);
        if (!charging) return;
        fill(Look.TEXT);
        g.drawPath(bolt, paint);
    }

    private void fill(int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }
}
