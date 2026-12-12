package dev.local.b6userswitch;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.TaskInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

final class RecentTasksDialog {
    private final Activity activity;
    private final ActivityManager manager;
    private final Field taskUser;
    private final Drawable.ConstantState switchIcon;
    private final Drawable.ConstantState stopIcon;

    private RecentTasksDialog(Activity activity) throws ReflectiveOperationException {
        this.activity = activity;
        manager = activity.getSystemService(ActivityManager.class);
        taskUser = TaskInfo.class.getField("userId");
        switchIcon = stockIcon("com.xrz.sys.control", "control_process_manage_bk");
        stopIcon = stockIcon("com.xrz.settings", "xrz_app_clear");
    }

    static void show(Activity activity) {
        try {
            new RecentTasksDialog(activity).showList();
        } catch (ReflectiveOperationException | RuntimeException error) {
            Toast.makeText(activity, "无法读取本账号的最近任务。", Toast.LENGTH_SHORT).show();
            activity.finish();
        }
    }

    private List<Task> ownTasks() throws IllegalAccessException {
        int user = MainActivity.currentUser();
        List<Task> result = new ArrayList<>();
        PackageManager packages = activity.getPackageManager();
        for (ActivityManager.RecentTaskInfo info : manager.getRecentTasks(32, ActivityManager.RECENT_IGNORE_UNAVAILABLE)) {
            if (!SwitchRoute.ownsTask(user, taskUser.getInt(info)) || !info.isRunning || info.taskId < 0
                    || info.baseActivity == null || (info.baseIntent != null && info.baseIntent.hasCategory(Intent.CATEGORY_HOME))) {
                continue;
            }
            String pkg = info.baseActivity.getPackageName();
            if (pkg.equals(activity.getPackageName()) || pkg.equals("com.ebook.wifitransferbook")
                    || pkg.equals("com.android.systemui") || pkg.equals("android")) {
                continue;
            }
            try {
                ActivityInfo visible = packages.getActivityInfo(info.baseActivity, 0);
                result.add(new Task(info.taskId, info.baseActivity, visible.applicationInfo.loadLabel(packages)));
            } catch (PackageManager.NameNotFoundException unavailable) {
                continue;
            }
        }
        return result;
    }

    private void showList() throws IllegalAccessException {
        LinearLayout rows = DialogUi.panel(activity);
        ScrollView scroll = new ScrollView(rows.getContext());
        scroll.addView(rows);
        renderRows(rows);
        DialogUi.show(activity, "本账号的最近任务", scroll, true);
    }

    private boolean renderRows(LinearLayout rows) throws IllegalAccessException {
        List<Task> tasks = ownTasks();
        rows.removeAllViews();
        if (tasks.isEmpty()) {
            TextView empty = new TextView(rows.getContext());
            empty.setText("没有可管理的任务。");
            rows.addView(empty);
            return false;
        }
        for (Task task : tasks) {
            LinearLayout row = new LinearLayout(rows.getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(rows.getContext());
            name.setText(task.name);
            name.setTextSize(18);
            name.setTextColor(Color.BLACK);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            addAction(row, true, "切换到 " + task.name, () -> runAction(task, false, rows));
            addAction(row, false, "停止 " + task.name, () -> runAction(task, true, rows));
            rows.addView(row);
        }
        return true;
    }

    private void addAction(LinearLayout row, boolean switchTask, String label, Runnable action) {
        ImageButton button = new ImageButton(row.getContext());
        button.setContentDescription(label);
        button.setTooltipText(label);
        int[][] states = {{android.R.attr.state_pressed}, {android.R.attr.state_focused}, {}};
        StateListDrawable background = new StateListDrawable();
        background.addState(states[0], new ColorDrawable(Color.BLACK));
        background.addState(states[1], new ColorDrawable(Color.BLACK));
        background.addState(states[2], new ColorDrawable(Color.WHITE));
        button.setBackgroundTintList(null);
        button.setBackground(background);
        Drawable.ConstantState source = switchTask ? switchIcon : stopIcon;
        if (source != null) {
            StateListDrawable icon = new StateListDrawable();
            icon.addState(states[0], monochrome(source, 255));
            icon.addState(states[1], monochrome(source, 255));
            icon.addState(states[2], monochrome(source, 0));
            button.setImageDrawable(icon);
        } else {
            button.setImageResource(switchTask ? android.R.drawable.ic_menu_view
                    : android.R.drawable.ic_menu_close_clear_cancel);
            button.setImageTintList(new ColorStateList(states, new int[]{Color.WHITE, Color.WHITE, Color.BLACK}));
        }
        button.setOnClickListener(view -> action.run());
        int size = DialogUi.dp(row.getContext(), 48);
        int padding = DialogUi.dp(row.getContext(), 12);
        button.setPadding(padding, padding, padding, padding);
        row.addView(button, new LinearLayout.LayoutParams(size, size));
    }

    private Drawable.ConstantState stockIcon(String pkg, String name) {
        try {
            Resources resources = activity.getPackageManager().getResourcesForApplication(pkg);
            int id = resources.getIdentifier(name, "drawable", pkg);
            return id == 0 ? null : resources.getDrawable(id, null).getConstantState();
        } catch (PackageManager.NameNotFoundException | Resources.NotFoundException unavailable) {
            return null;
        }
    }

    private static Drawable monochrome(Drawable.ConstantState source, int ink) {
        Drawable icon = source.newDrawable().mutate();
        // Drop the stock icons' opaque tiles while retaining the outlines.
        icon.setColorFilter(new ColorMatrixColorFilter(new float[]{
                0, 0, 0, 0, ink,
                0, 0, 0, 0, ink,
                0, 0, 0, 0, ink,
                -255f / 196f, 0, 0, 1, 0
        }));
        return icon;
    }

    private void runAction(Task selected, boolean stop, LinearLayout rows) {
        try {
            for (Task current : ownTasks()) {
                if (current.id != selected.id || !current.component.equals(selected.component)) {
                    continue;
                }
                if (stop) {
                    MainActivity.activityManagerApi().getMethod("forceStopPackage", String.class, int.class)
                            .invoke(MainActivity.activityManager(), current.component.getPackageName(), MainActivity.currentUser());
                    if (!renderRows(rows)) {
                        activity.finish();
                    }
                } else {
                    manager.moveTaskToFront(current.id, 0);
                    activity.finish();
                }
                return;
            }
            Toast.makeText(activity, "此任务已关闭或无法操作。", Toast.LENGTH_SHORT).show();
        } catch (ReflectiveOperationException | RuntimeException error) {
            Toast.makeText(activity, "无法操作此任务。", Toast.LENGTH_SHORT).show();
        }
    }

    private static final class Task {
        final int id;
        final ComponentName component;
        final CharSequence name;

        Task(int id, ComponentName component, CharSequence name) {
            this.id = id;
            this.component = component;
            this.name = name;
        }
    }
}
