package com.kdjcp.btinput.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Tiny programmatic design-system used by every screen. */
public final class Ui {

    public static final int BG = 0xFF070B14;
    public static final int SURFACE = 0xFF101827;
    public static final int SURFACE_2 = 0xFF17223A;
    public static final int SURFACE_3 = 0xFF1E2A44;
    public static final int BORDER = 0xFF2A3A5A;
    public static final int PRIMARY = 0xFF6E8BFF;
    public static final int PRIMARY_DARK = 0xFF4C67D8;
    public static final int TEAL = 0xFF43D9C5;
    public static final int TEXT = 0xFFF2F6FF;
    public static final int TEXT_DIM = 0xFFA7B4CC;
    public static final int MUTED = 0xFF71809B;
    public static final int DANGER = 0xFFFF6B81;
    public static final int SUCCESS = 0xFF4ADE80;

    private Ui() {
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static float dpf(Context context, float value) {
        return value * context.getResources().getDisplayMetrics().density;
    }

    public static TextView text(Context context, String value, float sizeSp,
                                int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setTypeface(Typeface.create("sans-serif", bold
                ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }

    public static TextView title(Context context, String value, float sizeSp) {
        TextView view = text(context, value, sizeSp, TEXT, true);
        view.setLetterSpacing(0.01f);
        return view;
    }

    public static GradientDrawable rounded(int fill, float radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dpf(context, radiusDp));
        return drawable;
    }

    public static GradientDrawable roundedStroke(Context context, int fill,
                                                 int stroke, float strokeDp,
                                                 float radiusDp) {
        GradientDrawable drawable = rounded(fill, radiusDp, context);
        drawable.setStroke(Math.max(1, dp(context, strokeDp)), stroke);
        return drawable;
    }

    public static Drawable ripple(Drawable content, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
    }

    public static TextView button(Context context, String label, boolean primary) {
        TextView view = text(context, label, 13, primary ? 0xFF0A1020 : TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(context, 16), dp(context, 10),
                dp(context, 16), dp(context, 10));
        view.setMinHeight(dp(context, 40));
        if (primary) {
            view.setBackground(ripple(rounded(PRIMARY, 12, context), 0x44FFFFFF));
        } else {
            view.setBackground(ripple(
                    roundedStroke(context, SURFACE_2, BORDER, 1, 12),
                    0x22FFFFFF));
        }
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    public static TextView smallButton(Context context, String label, boolean primary) {
        TextView view = text(context, label, 11.5f,
                primary ? 0xFF0A1020 : TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(context, 12), dp(context, 7),
                dp(context, 12), dp(context, 7));
        view.setBackground(primary
                ? ripple(rounded(PRIMARY, 9, context), 0x44FFFFFF)
                : ripple(roundedStroke(context, SURFACE_2, BORDER, 1, 9),
                0x22FFFFFF));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    public static LinearLayout row(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static LinearLayout column(Context context) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    public static View spacer(Context context, int heightDp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(context, heightDp)));
        return view;
    }

    public static View hSpacer(Context context, int widthDp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                dp(context, widthDp), 1, 0));
        return view;
    }

    public static View dot(Context context, int color, int sizeDp) {
        View dot = new View(context);
        dot.setBackground(rounded(color, sizeDp / 2f, context));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(context, sizeDp), dp(context, sizeDp));
        dot.setLayoutParams(lp);
        return dot;
    }

    public static void margins(View view, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        if (!(raw instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) raw;
        Context context = view.getContext();
        lp.setMargins(dp(context, left), dp(context, top),
                dp(context, right), dp(context, bottom));
        view.setLayoutParams(lp);
    }

    public static void padding(View view, int left, int top, int right, int bottom) {
        Context context = view.getContext();
        view.setPadding(dp(context, left), dp(context, top),
                dp(context, right), dp(context, bottom));
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams matchWeight(float weight) {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, weight);
    }

    public static Switch switchView(Context context, boolean checked) {
        Switch toggle = new Switch(context);
        toggle.setChecked(checked);
        toggle.setShowText(false);
        toggle.setButtonTintList(ColorStateList.valueOf(PRIMARY));
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        toggle.setThumbTintList(new ColorStateList(states,
                new int[]{PRIMARY, 0xFFB6C3DB}));
        toggle.setTrackTintList(new ColorStateList(states,
                new int[]{0x996E8BFF, 0xFF33415E}));
        toggle.setPadding(0, 0, 0, 0);
        return toggle;
    }

    public static LinearLayout switchRow(Context context, String title,
                                         String subtitle, boolean checked) {
        LinearLayout row = row(context);
        row.setMinimumHeight(dp(context, 58));
        LinearLayout labels = column(context);
        labels.addView(text(context, title, 14, TEXT, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(context, subtitle, 11, MUTED, false);
            sub.setPadding(0, dp(context, 4), 0, 0);
            labels.addView(sub);
        }
        row.addView(labels, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        Switch toggle = switchView(context, checked);
        row.addView(toggle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        row.setTag(toggle);
        return row;
    }

    public static Switch switchInRow(LinearLayout row) {
        Object tag = row.getTag();
        return tag instanceof Switch ? (Switch) tag : null;
    }

    public static LinearLayout seekRow(Context context, String title,
                                       int min, int max, int progress,
                                       String suffix) {
        LinearLayout column = column(context);
        LinearLayout header = row(context);
        TextView label = text(context, title, 13, TEXT, true);
        TextView value = text(context, progress + suffix, 12, PRIMARY, true);
        value.setGravity(Gravity.END);
        header.addView(label, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        header.addView(value);
        column.addView(header);
        SeekBar bar = new SeekBar(context);
        bar.setMax(max - min);
        bar.setProgress(progress - min);
        bar.setPadding(0, dp(context, 6), 0, 0);
        bar.setProgressTintList(ColorStateList.valueOf(PRIMARY));
        bar.setThumbTintList(ColorStateList.valueOf(PRIMARY));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF33415E));
        column.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 34)));
        column.setTag(new Object[]{bar, value, min, suffix});
        return column;
    }

    public static SeekBar seekBarInRow(LinearLayout row) {
        Object tag = row.getTag();
        return tag instanceof Object[] ? (SeekBar) ((Object[]) tag)[0] : null;
    }

    public static TextView seekValueInRow(LinearLayout row) {
        Object tag = row.getTag();
        return tag instanceof Object[] ? (TextView) ((Object[]) tag)[1] : null;
    }

    public static int seekMinInRow(LinearLayout row) {
        Object tag = row.getTag();
        return tag instanceof Object[] ? (Integer) ((Object[]) tag)[2] : 0;
    }

    public static String seekSuffixInRow(LinearLayout row) {
        Object tag = row.getTag();
        return tag instanceof Object[] ? (String) ((Object[]) tag)[3] : "";
    }

    public static View divider(Context context) {
        View divider = new View(context);
        divider.setBackgroundColor(0xFF202C45);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 0.7f)));
        lp.topMargin = dp(context, 10);
        lp.bottomMargin = dp(context, 10);
        divider.setLayoutParams(lp);
        return divider;
    }

    public static void toast(Context context, String message) {
        android.widget.Toast.makeText(context, message,
                android.widget.Toast.LENGTH_SHORT).show();
    }
}
