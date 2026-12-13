package dev.local.b6userswitch;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.TaskInfo;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.Button;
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
                result.add(new Task(info.taskId, info.baseActivity, visible.applicationInfo));
            } catch (PackageManager.NameNotFoundException unavailable) {
                continue;
            }
        }
        return result;
    }

    private void showList() throws IllegalAccessException {
        LinearLayout rows = DialogUi.list(activity);
        ScrollView scroll = new ScrollView(activity);
        scroll.setOverScrollMode(ScrollView.OVER_SCROLL_NEVER);
        scroll.addView(rows);
        renderRows(rows);
        DialogUi.show(activity, "本账号的最近任务", scroll, true);
    }

    private boolean renderRows(LinearLayout rows) throws IllegalAccessException {
        List<Task> tasks = ownTasks();
        rows.removeAllViews();
        if (tasks.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText("没有可管理的任务。");
            empty.setTextSize(16);
            empty.setTextColor(Color.BLACK);
            int padding = DialogUi.dp(activity, DialogUi.ROW_INSET);
            empty.setPadding(padding, padding, padding, padding);
            DialogUi.addRow(rows, empty);
            return false;
        }
        PackageManager packages = activity.getPackageManager();
        for (Task task : tasks) {
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            CharSequence name = task.app.loadLabel(packages);
            Button open = DialogUi.action(activity, name);
            open.setContentDescription("切换到 " + name);
            open.setMaxLines(2);
            open.setEllipsize(TextUtils.TruncateAt.END);
            Drawable appIcon = task.app.loadIcon(packages);
            Drawable switchAction = actionIcon(switchIcon, android.R.drawable.ic_menu_view);
            int iconSize = DialogUi.dp(activity, 22);
            appIcon.setBounds(0, 0, iconSize, iconSize);
            switchAction.setBounds(0, 0, iconSize, iconSize);
            open.setCompoundDrawablesRelative(appIcon, null, switchAction, null);
            open.setCompoundDrawablePadding(DialogUi.dp(activity, 10));
            open.setOnClickListener(view -> runAction(task, false, rows));
            row.addView(open, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            ImageButton stop = new ImageButton(activity);
            String stopLabel = "停止 " + name;
            stop.setContentDescription(stopLabel);
            stop.setTooltipText(stopLabel);
            stop.setStateListAnimator(null);
            stop.setBackgroundTintList(null);
            stop.setBackground(DialogUi.rowBackground());
            stop.setImageDrawable(actionIcon(stopIcon, android.R.drawable.ic_menu_close_clear_cancel));
            stop.setOnClickListener(view -> runAction(task, true, rows));
            int size = DialogUi.dp(activity, DialogUi.ROW_HEIGHT);
            int padding = DialogUi.dp(activity, DialogUi.ROW_INSET);
            stop.setPadding(padding, padding, padding, padding);
            row.addView(stop, new LinearLayout.LayoutParams(size, size));
            DialogUi.addRow(rows, row);
        }
        return true;
    }

    private Drawable actionIcon(Drawable.ConstantState source, int fallback) {
        if (source != null) {
            return monochrome(source);
        }
        Drawable icon = activity.getDrawable(fallback).mutate();
        icon.setTint(Color.BLACK);
        return icon;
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

    private static Drawable monochrome(Drawable.ConstantState source) {
        Drawable icon = source.newDrawable().mutate();
        // Drop the stock icons' opaque tiles while retaining the outlines.
        icon.setColorFilter(new ColorMatrixColorFilter(new float[]{
                0, 0, 0, 0, 0,
                0, 0, 0, 0, 0,
                0, 0, 0, 0, 0,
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
        final ApplicationInfo app;

        Task(int id, ComponentName component, ApplicationInfo app) {
            this.id = id;
            this.component = component;
            this.app = app;
        }
    }
}
