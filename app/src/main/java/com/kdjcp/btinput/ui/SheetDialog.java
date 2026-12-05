package com.kdjcp.btinput.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A dark rounded bottom sheet with a title, close button and scrollable body. */
public final class SheetDialog {

    private SheetDialog() {
    }

    public static Dialog show(Activity activity, String title, View body) {
        Context context = activity;
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Ui.SURFACE);
        background.setCornerRadii(new float[]{
                Ui.dpf(context, 26), Ui.dpf(context, 26),
                Ui.dpf(context, 26), Ui.dpf(context, 26),
                0, 0, 0, 0
        });
        root.setBackground(background);
        root.setPadding(Ui.dp(context, 20), Ui.dp(context, 8),
                Ui.dp(context, 20), Ui.dp(context, 22));

        View handle = new View(context);
        handle.setBackground(Ui.rounded(0xFF3A4A68, 2, context));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(
                Ui.dp(context, 44), Ui.dp(context, 4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = Ui.dp(context, 12);
        root.addView(handle, handleLp);

        LinearLayout header = Ui.row(context);
        TextView heading = Ui.title(context, title, 20);
        header.addView(heading, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView close = Ui.text(context, "×", 26, Ui.TEXT_DIM, false);
        close.setGravity(Gravity.CENTER);
        close.setBackground(Ui.ripple(Ui.rounded(Ui.SURFACE_2, 18, context),
                0x33FFFFFF));
        close.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                Ui.dp(context, 36), Ui.dp(context, 36));
        header.addView(close, closeLp);
        root.addView(header);

        View gap = new View(context);
        root.addView(gap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 14)));

        MaxHeightScrollView scroll = new MaxHeightScrollView(context);
        int max = (int) (context.getResources().getDisplayMetrics().heightPixels * 0.72f);
        scroll.setMaxHeight(max);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(body, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.BOTTOM;
            lp.dimAmount = 0.62f;
            lp.windowAnimations = android.R.style.Animation_Dialog;
            window.setAttributes(lp);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }

    private static final class MaxHeightScrollView extends ScrollView {
        private int maxHeight;

        MaxHeightScrollView(Context context) {
            super(context);
        }

        void setMaxHeight(int maxHeight) {
            this.maxHeight = maxHeight;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int capped = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
            super.onMeasure(widthMeasureSpec, capped);
        }
    }
}
