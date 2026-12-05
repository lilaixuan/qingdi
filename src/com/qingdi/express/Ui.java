package com.qingdi.express;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class Ui {

    // 深色 / 浅色两套 Material 3 Expressive 配色。
    public static int BG = Color.parseColor("#111318");
    public static int SURFACE_LOW = Color.parseColor("#16181D");
    public static int SURFACE = Color.parseColor("#1B1E24");
    public static int SURFACE_HIGH = Color.parseColor("#24272E");
    public static int SURFACE_HIGHEST = Color.parseColor("#2C3038");
    public static int FIELD = Color.parseColor("#15171C");
    public static int PRIMARY = Color.parseColor("#AAC7FF");
    public static int PRIMARY_DARK = Color.parseColor("#8FB0E8");
    public static int ON_PRIMARY = Color.parseColor("#0A305F");
    public static int PRIMARY_CONTAINER = Color.parseColor("#284777");
    public static int CHIP_BG = Color.parseColor("#25334A");
    public static int NAV_SELECTED = Color.parseColor("#303246");
    public static int TEXT = Color.parseColor("#E2E2E9");
    public static int TEXT_2 = Color.parseColor("#C4C6D0");
    public static int MUTED = Color.parseColor("#8E9099");
    public static int FAINT = Color.parseColor("#656973");
    public static int LINE = Color.parseColor("#2A2D34");
    public static int OUTLINE = Color.parseColor("#4A4E58");
    public static int GREEN = Color.parseColor("#7EE2B8");
    public static int GREEN_BG = Color.parseColor("#17362C");
    public static int ORANGE = Color.parseColor("#FFB77C");
    public static int ORANGE_BG = Color.parseColor("#382A1D");
    public static int RED = Color.parseColor("#FFB4AB");
    public static int RED_BG = Color.parseColor("#3A2022");
    public static int BUTTON_BG = Color.parseColor("#AAC7FF");
    public static int BUTTON_BG_PRESSED = Color.parseColor("#8FB0E8");
    public static int BUTTON_DISABLED = Color.parseColor("#3B4050");
    public static int ON_BUTTON = Color.parseColor("#0A305F");

    private static boolean dark = true;

    public static boolean isDark() {
        return dark;
    }

    public static void setDark(boolean value) {
        dark = value;
        if (value) {
            BG = Color.parseColor("#111318");
            SURFACE_LOW = Color.parseColor("#16181D");
            SURFACE = Color.parseColor("#1B1E24");
            SURFACE_HIGH = Color.parseColor("#24272E");
            SURFACE_HIGHEST = Color.parseColor("#2C3038");
            FIELD = Color.parseColor("#15171C");
            PRIMARY = Color.parseColor("#AAC7FF");
            PRIMARY_DARK = Color.parseColor("#8FB0E8");
            ON_PRIMARY = Color.parseColor("#0A305F");
            PRIMARY_CONTAINER = Color.parseColor("#284777");
            CHIP_BG = Color.parseColor("#25334A");
            NAV_SELECTED = Color.parseColor("#303246");
            TEXT = Color.parseColor("#E2E2E9");
            TEXT_2 = Color.parseColor("#C4C6D0");
            MUTED = Color.parseColor("#8E9099");
            FAINT = Color.parseColor("#656973");
            LINE = Color.parseColor("#2A2D34");
            OUTLINE = Color.parseColor("#4A4E58");
            GREEN = Color.parseColor("#7EE2B8");
            GREEN_BG = Color.parseColor("#17362C");
            ORANGE = Color.parseColor("#FFB77C");
            ORANGE_BG = Color.parseColor("#382A1D");
            RED = Color.parseColor("#FFB4AB");
            RED_BG = Color.parseColor("#3A2022");
            BUTTON_BG = Color.parseColor("#AAC7FF");
            BUTTON_BG_PRESSED = Color.parseColor("#8FB0E8");
            BUTTON_DISABLED = Color.parseColor("#3B4050");
            ON_BUTTON = Color.parseColor("#0A305F");
        } else {
            BG = Color.parseColor("#F7F8FC");
            SURFACE_LOW = Color.parseColor("#F1F3F8");
            SURFACE = Color.parseColor("#FFFFFF");
            SURFACE_HIGH = Color.parseColor("#EEF1F7");
            SURFACE_HIGHEST = Color.parseColor("#E3E7F1");
            FIELD = Color.parseColor("#F7F9FD");
            PRIMARY = Color.parseColor("#3B5F9E");
            PRIMARY_DARK = Color.parseColor("#2C4C85");
            ON_PRIMARY = Color.parseColor("#FFFFFF");
            PRIMARY_CONTAINER = Color.parseColor("#D6E3FF");
            CHIP_BG = Color.parseColor("#E7EEFB");
            NAV_SELECTED = Color.parseColor("#DCE6FA");
            TEXT = Color.parseColor("#191C20");
            TEXT_2 = Color.parseColor("#44474E");
            MUTED = Color.parseColor("#6B7280");
            FAINT = Color.parseColor("#8E95A3");
            LINE = Color.parseColor("#E5E8F0");
            OUTLINE = Color.parseColor("#C4C8D2");
            GREEN = Color.parseColor("#0B7A54");
            GREEN_BG = Color.parseColor("#E3F6ED");
            ORANGE = Color.parseColor("#A8550A");
            ORANGE_BG = Color.parseColor("#FFF0DF");
            RED = Color.parseColor("#B3261E");
            RED_BG = Color.parseColor("#FDE8E6");
            BUTTON_BG = Color.parseColor("#3B5F9E");
            BUTTON_BG_PRESSED = Color.parseColor("#2C4C85");
            BUTTON_DISABLED = Color.parseColor("#E0E4EC");
            ON_BUTTON = Color.parseColor("#FFFFFF");
        }
    }

    public static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    public static TextView text(Context c, String value, float sp, int color, boolean bold) {
        TextView tv = new TextView(c);
        tv.setText(value);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setLineSpacing(dp(c, 2), 1f);
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tv;
    }

    public static TextView mono(Context c, String value, float sp, int color, boolean bold) {
        TextView tv = text(c, value, sp, color, bold);
        tv.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return tv;
    }

    public static ImageView icon(Context c, int res, float sizeDp, int tint) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        return iv;
    }

    public static GradientDrawable background(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable strokeBackground(Context c, int color, int strokeColor,
                                                    float radiusDp, float strokeDp) {
        GradientDrawable d = background(c, color, radiusDp);
        d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    public static GradientDrawable pill(Context c, int color) {
        return background(c, color, 999);
    }

    public static StateListDrawable primaryButtonBackground(Context c) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{-android.R.attr.state_enabled},
                background(c, BUTTON_DISABLED, 999));
        d.addState(new int[]{android.R.attr.state_pressed},
                background(c, BUTTON_BG_PRESSED, 999));
        d.addState(new int[]{}, background(c, BUTTON_BG, 999));
        return d;
    }

    public static void margin(View v, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (!(raw instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) raw;
        lp.setMargins(dp(v.getContext(), left), dp(v.getContext(), top),
                dp(v.getContext(), right), dp(v.getContext(), bottom));
        v.setLayoutParams(lp);
    }

    public static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    public static int statusColor(Store.Shipment s) {
        if (s.isSigned()) return GREEN;
        if (s.hasProblem()) return RED;
        if ("5".equals(s.state)) return ORANGE;
        return PRIMARY;
    }

    public static int statusBg(Store.Shipment s) {
        if (s.isSigned()) return GREEN_BG;
        if (s.hasProblem()) return RED_BG;
        if ("5".equals(s.state)) return ORANGE_BG;
        return PRIMARY_CONTAINER;
    }

    public static String fullTime(long millis) {
        if (millis <= 0) return "";
        java.text.SimpleDateFormat f =
                new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA);
        return f.format(new java.util.Date(millis));
    }
}
