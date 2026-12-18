package dev.local.b6userswitch;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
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
        DialogUi.prepare(this);
        showMenu();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        finish();
    }

    @Override
    public void onBackPressed() {
        finish();
    }

    private void showMenu() {
        LinearLayout menu = DialogUi.list(this);
        WifiManager wifi = getSystemService(WifiManager.class);
        Switch network = new Switch(menu.getContext());
        network.setText("Wi-Fi");
        network.setTextSize(17);
        network.setTextColor(Color.BLACK);
        network.setMinHeight(dp(DialogUi.ROW_HEIGHT));
        network.setPaddingRelative(dp(DialogUi.ROW_INSET), 0, dp(DialogUi.ROW_INSET), 0);
        network.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        network.setBackground(DialogUi.rowBackground());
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
            network.jumpDrawablesToCurrentState();
            try {
                if (wifi.setWifiEnabled(requested)) {
                    return;
                }
            } catch (SecurityException error) {
                // Some firmware restricts Wi-Fi changes even for system apps.
            }
            network.setChecked(wifi.isWifiEnabled());
            network.jumpDrawablesToCurrentState();
            if (Settings.Global.getInt(getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0) {
                notice("飞行模式下，请使用系统的 Wi-Fi 开关。");
                if (openSystemWifi()) {
                    finish();
                }
            } else {
                notice(requested ? "无法打开 Wi-Fi。" : "无法关闭 Wi-Fi。");
            }
        });
        DialogUi.addRow(menu, network);

        addButton(menu, "Wi-Fi 传书", android.R.drawable.ic_menu_upload)
                .setOnClickListener(view -> openWifiImport());
        Button light = addButton(menu, "亮度调节", android.R.drawable.ic_menu_day);
        Button recent = addButton(menu, "最近任务", android.R.drawable.ic_menu_recent_history);
        Button home = addButton(menu, "回到桌面", android.R.drawable.ic_menu_view);
        home.setOnClickListener(view -> {
            startActivity(new Intent(this, KeyHomeActivity.class));
            finish();
        });
        Button switchAccount = addButton(menu, currentUser() == 0 ? "切换到儿童" : "切换到家长",
                android.R.drawable.ic_menu_myplaces);
        switchAccount.setOnClickListener(view -> switchUser());

        light.setOnClickListener(view -> FrontlightDialog.show(this));
        recent.setOnClickListener(view -> RecentTasksDialog.show(this));
        DialogUi.show(this, getApplicationInfo().loadLabel(getPackageManager()), menu, false);
    }

    private Button addButton(LinearLayout menu, String text, int iconId) {
        Button button = DialogUi.action(this, text);
        Drawable icon = getDrawable(iconId).mutate();
        icon.setTint(Color.BLACK);
        icon.setBounds(0, 0, dp(22), dp(22));
        button.setCompoundDrawablesRelative(icon, null, null, null);
        button.setCompoundDrawablePadding(dp(12));
        DialogUi.addRow(menu, button);
        return button;
    }

    private boolean openSystemWifi() {
        if (currentUser() != 0) {
            return false;
        }
        try {
            // Keep Settings out of the assistant task so its shortcut always reopens the menu.
            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)
                    .setPackage("com.android.settings")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    private void openWifiImport() {
        Intent launch = getPackageManager().getLaunchIntentForPackage("com.ebook.wifitransferbook");
        if (launch != null) {
            try {
                startActivity(launch);
                finish();
                return;
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                // The app can be unavailable for this user even when it is on the device.
            }
        }
        notice("本账号无法打开 Wi-Fi 传书。");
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
