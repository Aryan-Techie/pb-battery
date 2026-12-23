package io.github.aryan_techie.pbbattery;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.TextView;

/** Colours and small pieces shared by the popups and the settings screen. */
final class Look {
    static final int BLACK = 0xFF000000, CARD = 0xFF1C1C1E, BUTTON = 0xFF2C2C2E;
    static final int GREEN = 0xFF30D158, RED = 0xFFFF453A;
    static final int TEXT = 0xFFFFFFFF, SOFT = 0x99FFFFFF, FAINT = 0x80FFFFFF, LINE = 0x1FFFFFFF;

    private Look() { }

    /** One line of text; the size is in pixels. */
    static TextView text(Context c, CharSequence s, float size, int color, boolean strong) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        t.setTypeface(Typeface.create(strong ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }

    static GradientDrawable rounded(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }
}
