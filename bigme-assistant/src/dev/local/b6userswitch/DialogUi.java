package dev.local.b6userswitch;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

final class DialogUi {
    static LinearLayout panel(Activity activity) {
        LinearLayout panel = new LinearLayout(activity);
        int padding = dp(activity, 24);
        panel.setPadding(padding, padding, padding, padding);
        panel.setOrientation(LinearLayout.VERTICAL);
        return panel;
    }

    static void show(Activity activity, CharSequence title, View content, boolean done) {
        LinearLayout frame = new LinearLayout(activity);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                done ? 1 : 0));
        if (done) {
            Button button = new Button(activity, null, android.R.attr.borderlessButtonStyle);
            button.setText("完成");
            button.setTextColor(Color.BLACK);
            button.setOnClickListener(view -> activity.finish());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.gravity = Gravity.END;
            params.setMarginEnd(dp(activity, 8));
            frame.addView(button, params);
        }
        activity.setTitle(title);
        activity.setContentView(frame);
        activity.setFinishOnTouchOutside(true);
    }

    static int dp(Context context, int size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }
}
