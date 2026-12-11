package dev.local.b6userswitch;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Process;
import android.view.Gravity;
import android.widget.TextView;
import java.lang.reflect.Method;

public final class MainActivity extends Activity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView message = new TextView(this);
        message.setTextSize(24);
        message.setGravity(Gravity.CENTER);
        setContentView(message);

        int targetUser = SwitchRoute.target(
                Process.myUid() / 100000, getIntent().getComponent().getClassName());
        if (targetUser < 0) {
            message.setText("此入口不适用于当前账号。");
            return;
        }
        if (checkSelfPermission("android.permission.MANAGE_USERS")
                != PackageManager.PERMISSION_GRANTED) {
            message.setText("缺少切换用户权限，请由成人检查 Magisk 模块。");
            return;
        }

        message.setText(targetUser == 0 ? "正在切换到家长账号…" : "正在切换到儿童账号…");
        try {
            // The system image grants this app hidden-API access, not root.
            Method getService = ActivityManager.class.getDeclaredMethod("getService");
            Object manager = getService.invoke(null);
            Method switchUser = Class.forName("android.app.IActivityManager")
                    .getMethod("switchUser", int.class);
            if (Boolean.TRUE.equals(switchUser.invoke(manager, targetUser))) {
                finish();
            } else {
                message.setText("系统未能切换用户，请由成人检查。");
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            message.setText("切换失败：" + error.getClass().getSimpleName());
        }
    }
}

final class SwitchRoute {
    static int target(int currentUser, String component) {
        if (currentUser == 10 && "dev.local.b6userswitch.ToOwner".equals(component)) {
            return 0;
        }
        if (currentUser == 0 && "dev.local.b6userswitch.ToChild".equals(component)) {
            return 10;
        }
        return -1;
    }
}
