package dev.local.b6userswitch;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Method;

import dev.local.b6userswitch.FrontlightSettings.Channel;

import static dev.local.b6userswitch.DialogUi.dp;
import static dev.local.b6userswitch.FrontlightSettings.LEVELS;

final class FrontlightDialog {
    private static final ColorStateList CONTROL_FILL = new ColorStateList(
            new int[][]{{android.R.attr.state_pressed}, {android.R.attr.state_focused}, {}},
            new int[]{0xffdddddd, 0xffdddddd, Color.WHITE});
    private static final ColorStateList BUTTON_INK = new ColorStateList(
            new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{0xff757575, Color.BLACK});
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
        Bundle values;
        try {
            values = FrontlightSettings.read(activity.getContentResolver());
            if (values == null) throw new IllegalStateException("Missing owner brightness");
        } catch (RuntimeException error) {
            Toast.makeText(activity, "无法读取机主亮度。", Toast.LENGTH_LONG).show();
            activity.finish();
            return;
        }
        FrontlightDialog controls = new FrontlightDialog(activity);
        LinearLayout panel = DialogUi.panel(activity);
        controls.addSlider(panel, Channel.COLD, controls.cold, values.getInt(Channel.COLD.name()));
        controls.addSlider(panel, Channel.WARM, controls.warm, values.getInt(Channel.WARM.name()));
        DialogUi.show(activity, "亮度调节", panel, true, 368);
    }

    private void addSlider(LinearLayout panel, Channel channel, Method setter, int initialValue) {
        Context context = panel.getContext();
        String name = channel.label;
        int level = closestLevel(initialValue);
        TextView title = new TextView(context);
        title.setTextSize(16);
        title.setTextColor(Color.BLACK);
        title.setText(name);
        panel.addView(title);
        SeekBar slider = new SeekBar(context);
        slider.setContentDescription(name);
        slider.setMinimumHeight(dp(context, 56));
        slider.setPadding(dp(context, 18), 0, dp(context, 18), 0);
        LevelThumb thumb = new LevelThumb(context, level);
        slider.setThumbTintList(null);
        slider.setThumb(thumb);
        slider.setSplitTrack(false);
        slider.setProgressTintList(null);
        slider.setProgressBackgroundTintList(null);
        slider.setProgressDrawable(track(context));
        slider.setMax(LEVELS.length - 1);
        slider.setProgress(level);
        Button minus = stepButton(context, "−", "降低" + name + "一档");
        Button plus = stepButton(context, "+", "提高" + name + "一档");
        minus.setEnabled(level > 0);
        plus.setEnabled(level < slider.getMax());
        minus.setOnClickListener(view -> slider.incrementProgressBy(-1));
        plus.setOnClickListener(view -> slider.incrementProgressBy(1));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean dragging;
            private Boolean pendingPreviewApplied;

            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                thumb.setPosition(progress);
                minus.setEnabled(progress > 0);
                plus.setEnabled(progress < bar.getMax());
                int value = LEVELS[progress];
                boolean applied = preview(setter, value);
                if (dragging && fromUser) {
                    pendingPreviewApplied = applied;
                } else {
                    pendingPreviewApplied = null;
                    save(channel, progress, applied);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                dragging = true;
                pendingPreviewApplied = null;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (pendingPreviewApplied != null) {
                    save(channel, bar.getProgress(), pendingPreviewApplied);
                    pendingPreviewApplied = null;
                }
            }
        });
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int buttonSize = dp(context, DialogUi.ROW_HEIGHT);
        row.addView(minus, new LinearLayout.LayoutParams(buttonSize, buttonSize));
        row.addView(slider, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        row.addView(plus, new LinearLayout.LayoutParams(buttonSize, buttonSize));
        panel.addView(row);
    }

    private static Button stepButton(Context context, String text, String description) {
        Button button = DialogUi.action(context, text);
        button.setGravity(Gravity.CENTER);
        button.setPadding(0, 0, 0, 0);
        button.setTextSize(22);
        button.setTextColor(BUTTON_INK);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setStroke(dp(context, 2), BUTTON_INK);
        circle.setColor(CONTROL_FILL);
        button.setBackground(new InsetDrawable(circle, dp(context, 10)));
        button.setContentDescription(description);
        return button;
    }

    private static Drawable track(Context context) {
        int thickness = dp(context, 8);
        GradientDrawable outline = new GradientDrawable();
        outline.setColor(Color.WHITE);
        outline.setCornerRadius(thickness / 2f);
        outline.setStroke(dp(context, 2), Color.BLACK);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(Color.BLACK);
        fill.setCornerRadius(thickness / 2f);
        LayerDrawable track = new LayerDrawable(new Drawable[]{
                outline, new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)});
        track.setId(0, android.R.id.background);
        track.setId(1, android.R.id.progress);
        for (int i = 0; i < track.getNumberOfLayers(); i++) {
            track.setLayerHeight(i, thickness);
            track.setLayerGravity(i, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
        }
        return track;
    }

    private static final class LevelThumb extends GradientDrawable {
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float baselineOffset;
        private String label;

        LevelThumb(Context context, int position) {
            setShape(OVAL);
            setSize(dp(context, 32), dp(context, 32));
            setStroke(dp(context, 2), Color.BLACK);
            setColor(CONTROL_FILL);
            text.setColor(Color.BLACK);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTextSize(dp(context, 16));
            baselineOffset = -(text.ascent() + text.descent()) / 2f;
            setPosition(position);
        }

        void setPosition(int position) {
            label = Integer.toString(position);
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            super.draw(canvas);
            canvas.drawText(label, getBounds().exactCenterX(), getBounds().exactCenterY() + baselineOffset, text);
        }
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

    private void save(Channel channel, int index, boolean applied) {
        try {
            if (FrontlightSettings.save(activity.getContentResolver(), channel, index)) {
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
