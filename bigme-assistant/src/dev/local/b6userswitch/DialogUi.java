package dev.local.b6userswitch;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class DialogUi {
    static final int ROW_HEIGHT = 48;
    static final int ROW_INSET = 12;

    static void prepare(Activity activity) {
        activity.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window = activity.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setWindowAnimations(0);
        activity.setFinishOnTouchOutside(true);
    }

    static LinearLayout list(Context context) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        return panel;
    }

    static LinearLayout panel(Activity activity) {
        LinearLayout panel = list(activity);
        int padding = dp(activity, 24);
        panel.setPadding(padding, padding, padding, padding);
        return panel;
    }

    static void addRow(LinearLayout list, View row) {
        if (list.getChildCount() != 0) {
            divider(list, ROW_INSET);
        }
        list.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    static void divider(LinearLayout list, int inset) {
        View line = new View(list.getContext());
        line.setBackgroundColor(Color.BLACK);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 1);
        int margin = dp(list.getContext(), inset);
        params.setMarginStart(margin);
        params.setMarginEnd(margin);
        list.addView(line, params);
    }

    static StateListDrawable rowBackground() {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(0xffdddddd));
        background.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(0xffbbbbbb));
        background.addState(new int[0], new ColorDrawable(Color.TRANSPARENT));
        return background;
    }

    static Button action(Context context, CharSequence text) {
        Button button = new Button(context);
        button.setText(text);
        button.setTextSize(17);
        button.setTextColor(Color.BLACK);
        button.setAllCaps(false);
        button.setMinHeight(dp(context, ROW_HEIGHT));
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setPaddingRelative(dp(context, ROW_INSET), 0, dp(context, ROW_INSET), 0);
        button.setStateListAnimator(null);
        button.setBackgroundTintList(null);
        button.setBackground(rowBackground());
        return button;
    }

    static void show(Activity activity, CharSequence title, View content, boolean done) {
        show(activity, title, content, done, 296);
    }

    static void show(Activity activity, CharSequence title, View content, boolean done, int widthDp) {
        LinearLayout frame = list(activity);
        int radius = dp(activity, 10);
        int stroke = dp(activity, 1);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(Color.WHITE);
        fill.setCornerRadius(radius);
        frame.setBackground(fill);
        frame.setClipToOutline(true);
        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.TRANSPARENT);
        border.setCornerRadius(radius);
        border.setStroke(stroke, Color.BLACK);
        frame.setForeground(border);
        frame.setPadding(stroke, stroke, stroke, stroke);

        TextView heading = new TextView(activity);
        heading.setText(title);
        heading.setTextColor(Color.BLACK);
        heading.setTextSize(16);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setMinHeight(dp(activity, 40));
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPaddingRelative(dp(activity, ROW_INSET), 0, dp(activity, ROW_INSET), 0);
        if (Build.VERSION.SDK_INT >= 28) {
            heading.setAccessibilityHeading(true);
        }
        frame.addView(heading);
        divider(frame, ROW_INSET);

        frame.addView(content, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, done ? 1 : 0));
        if (done) {
            divider(frame, ROW_INSET);
            Button button = action(activity, "完成");
            button.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            button.setOnClickListener(view -> activity.finish());
            frame.addView(button);
        }
        activity.setTitle(title);
        activity.setContentView(frame);
        int maxWidth = activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 32);
        activity.getWindow().setLayout(Math.min(dp(activity, widthDp), maxWidth), LayoutParams.WRAP_CONTENT);
    }

    static int dp(Context context, int size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }
}
