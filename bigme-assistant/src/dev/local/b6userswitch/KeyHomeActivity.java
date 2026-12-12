package dev.local.b6userswitch;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Process;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;

public final class KeyHomeActivity extends Activity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        int user = Process.myUid() / 100000;
        boolean fromAssistant = "dev.local.b6userswitch".equals(getPackageName());
        if (user != 10 && !(user == 0 && fromAssistant)) {
            finish();
            return;
        }
        if (!fromAssistant) {
            FrameLayout frame = new FrameLayout(this);
            frame.setBackgroundColor(Color.WHITE);
            ImageView art = new ImageView(this);
            art.setContentDescription("正在回到桌面");
            art.setScaleType(ImageView.ScaleType.FIT_CENTER);
            art.setImageResource(getResources().getIdentifier("home_fox", "drawable", getPackageName()));
            int size = Math.round(getResources().getDisplayMetrics().widthPixels * .52f);
            frame.addView(art, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            setContentView(frame);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused || isFinishing()) {
            return;
        }
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(home);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this, "无法回到桌面。", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
