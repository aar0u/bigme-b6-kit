package dev.local.b6userswitch;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Method;

import static dev.local.b6userswitch.DialogUi.dp;

final class FrontlightDialog {
    private static final int[] LEVELS = {
        0, 2, 20, 30, 40, 50, 60, 70, 80, 90, 102, 108, 114, 120, 126, 132,
        138, 144, 150, 156, 162, 168, 174, 180, 188, 192, 198, 204, 206, 208,
        210, 212, 214, 216, 218, 220, 222
    };
    private final Activity activity;
    private Object frontlight;
    private Method cold;
    private Method warm;

    private FrontlightDialog(Activity activity) {
        this.activity = activity;
        try {
            Class<?> type = Class.forName("android.hwebook.Xrzebook");
            frontlight = type.getDeclaredConstructor().newInstance();
            cold = type.getMethod("setColdlight", int.class);
            warm = type.getMethod("setWarmlight", int.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            frontlight = null;
        }
    }

    static void show(Activity activity) {
        if (!Settings.System.canWrite(activity)) {
            Toast.makeText(activity, "请家长启用亮度设置权限。", Toast.LENGTH_LONG).show();
            activity.finish();
            return;
        }
        FrontlightDialog controls = new FrontlightDialog(activity);
        LinearLayout panel = DialogUi.panel(activity);
        controls.addSlider(panel, "冷光", "screen_brightness_cold", 210, controls.cold);
        controls.addSlider(panel, "暖光", "screen_brightness_warm", 0, controls.warm);
        DialogUi.show(activity, "亮度调节", panel, true);
    }

    private void addSlider(LinearLayout panel, String name, String key, int fallback, Method setter) {
        Context context = panel.getContext();
        int level = closestLevel(Settings.System.getInt(activity.getContentResolver(), key, fallback));
        TextView title = new TextView(context);
        title.setTextSize(18);
        title.setText(name + " " + level);
        panel.addView(title);
        SeekBar slider = new SeekBar(context);
        slider.setContentDescription(name);
        slider.setMinimumHeight(dp(context, 56));
        slider.setPadding(dp(context, 18), 0, dp(context, 18), 0);
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[]{android.R.attr.state_pressed}, knob(context, 0xffdddddd));
        thumb.addState(new int[]{android.R.attr.state_focused}, knob(context, 0xffdddddd));
        thumb.addState(new int[0], knob(context, Color.WHITE));
        slider.setThumbTintList(null);
        slider.setThumb(thumb);
        slider.setSplitTrack(false);
        slider.setProgressTintList(ColorStateList.valueOf(Color.BLACK));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(0xffbdbdbd));
        slider.setMax(LEVELS.length - 1);
        slider.setProgress(level);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean dragging;
            private boolean changed;
            private boolean applied;

            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                title.setText(name + " " + progress);
                applied = preview(setter, LEVELS[progress]);
                changed = dragging;
                if (!dragging) {
                    save(key, LEVELS[progress], applied);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                dragging = true;
                changed = false;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (changed) {
                    save(key, LEVELS[bar.getProgress()], applied);
                }
            }
        });
        panel.addView(slider);
    }

    private static GradientDrawable knob(Context context, int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setSize(dp(context, 32), dp(context, 32));
        drawable.setStroke(dp(context, 2), Color.BLACK);
        drawable.setColor(color);
        return drawable;
    }

    private static int closestLevel(int value) {
        int best = 0;
        for (int i = 1; i < LEVELS.length; i++) {
            if (Math.abs((long) LEVELS[i] - value) < Math.abs((long) LEVELS[best] - value)) {
                best = i;
            }
        }
        return best;
    }

    private boolean preview(Method setter, int value) {
        if (frontlight == null) {
            return false;
        }
        try {
            return ((Integer) setter.invoke(frontlight, value)) >= 0;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            frontlight = null;
            return false;
        }
    }

    private void save(String key, int value, boolean applied) {
        try {
            if (Settings.System.putInt(activity.getContentResolver(), key, value)) {
                if (!applied) {
                    Toast.makeText(activity, "亮度已保存，下次唤醒时生效。", Toast.LENGTH_LONG).show();
                }
                return;
            }
        } catch (RuntimeException error) {
            // The settings provider can reject writes independently of the app op.
        }
        Toast.makeText(activity, "亮度未能保存。", Toast.LENGTH_LONG).show();
    }
}
