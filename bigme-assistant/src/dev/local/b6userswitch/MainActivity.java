package dev.local.b6userswitch;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Process;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.Toast;
import java.lang.reflect.Method;

public final class MainActivity extends Activity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (SwitchRoute.target(currentUser()) < 0) {
            finish();
            return;
        }
        showMenu();
    }

    @Override
    public void onBackPressed() {
        finish();
    }

    private void showMenu() {
        LinearLayout menu = DialogUi.panel(this);
        WifiManager wifi = getSystemService(WifiManager.class);
        Switch network = new Switch(menu.getContext());
        network.setText("Wi-Fi");
        network.setTextSize(18);
        network.setTextColor(Color.BLACK);
        network.setMinHeight(dp(56));
        network.setPadding(dp(12), 0, dp(12), 0);
        network.setBackground(shape(Color.WHITE, 4));
        network.setThumbTintList(null);
        network.setTrackTintList(null);
        GradientDrawable thumb = shape(Color.WHITE, 12);
        thumb.setSize(dp(24), dp(24));
        network.setThumbDrawable(thumb);
        StateListDrawable track = new StateListDrawable();
        GradientDrawable on = shape(Color.BLACK, 12);
        GradientDrawable off = shape(Color.WHITE, 12);
        on.setSize(dp(52), dp(24));
        off.setSize(dp(52), dp(24));
        track.addState(new int[]{android.R.attr.state_checked}, on);
        track.addState(new int[0], off);
        network.setTrackDrawable(track);
        network.setSwitchMinWidth(dp(52));
        network.setEnabled(wifi != null);
        network.setChecked(wifi != null && (wifi.isWifiEnabled()
                || wifi.getWifiState() == WifiManager.WIFI_STATE_ENABLING));
        network.setOnClickListener(view -> {
            boolean requested = network.isChecked();
            try {
                if (wifi.setWifiEnabled(requested)) {
                    return;
                }
            } catch (SecurityException error) {
                // Some firmware restricts Wi-Fi changes even for system apps.
            }
            network.setChecked(wifi.isWifiEnabled());
            notice(requested ? "无法打开 Wi-Fi。" : "无法关闭 Wi-Fi。");
        });
        menu.addView(network);

        Button light = addButton(menu, "亮度调节");
        Button recent = addButton(menu, "最近任务");
        Button home = addButton(menu, "回到桌面");
        home.setOnClickListener(view -> {
            startActivity(new Intent(this, KeyHomeActivity.class));
            finish();
        });
        Button switchAccount = addButton(menu, currentUser() == 0 ? "切换到儿童" : "切换到家长");
        switchAccount.setOnClickListener(view -> switchUser());

        light.setOnClickListener(view -> FrontlightDialog.show(this));
        recent.setOnClickListener(view -> RecentTasksDialog.show(this));
        DialogUi.show(this, getApplicationInfo().loadLabel(getPackageManager()), menu, false);
    }

    private Button addButton(LinearLayout menu, String text) {
        Button button = new Button(menu.getContext());
        button.setText(text);
        button.setTextSize(18);
        button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setMinHeight(dp(52));
        button.setPadding(dp(12), 0, dp(12), 0);
        int[][] states = {{android.R.attr.state_pressed}, {android.R.attr.state_focused}, {}};
        StateListDrawable background = new StateListDrawable();
        background.addState(states[0], shape(Color.BLACK, 4));
        background.addState(states[1], shape(Color.BLACK, 4));
        background.addState(states[2], shape(Color.WHITE, 4));
        button.setBackgroundTintList(null);
        button.setBackground(background);
        button.setTextColor(new ColorStateList(states, new int[]{Color.WHITE, Color.WHITE, Color.BLACK}));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        menu.addView(button, params);
        return button;
    }

    private GradientDrawable shape(int fill, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), Color.BLACK);
        return shape;
    }

    private int dp(int size) {
        return DialogUi.dp(this, size);
    }

    private void switchUser() {
        int target = SwitchRoute.target(currentUser());
        if (target < 0 || checkSelfPermission("android.permission.MANAGE_USERS")
                != PackageManager.PERMISSION_GRANTED) {
            notice("缺少切换账号权限，请家长检查模块。");
            return;
        }
        try {
            Method method = activityManagerApi().getMethod("switchUser", int.class);
            if (Boolean.TRUE.equals(method.invoke(activityManager(), target))) {
                finish();
                return;
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            notice("切换账号失败。");
            return;
        }
        notice("系统未能切换账号。");
    }

    static int currentUser() {
        return Process.myUid() / 100000;
    }

    static Class<?> activityManagerApi() throws ClassNotFoundException {
        return Class.forName("android.app.IActivityManager");
    }

    static Object activityManager() throws ReflectiveOperationException {
        return ActivityManager.class.getDeclaredMethod("getService").invoke(null);
    }

    private void notice(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}

final class SwitchRoute {
    static int target(int user) {
        if (user == 0) {
            return 10;
        }
        return user == 10 ? 0 : -1;
    }

    static boolean ownsTask(int user, int taskUser) {
        return target(user) >= 0 && user == taskUser;
    }
}
