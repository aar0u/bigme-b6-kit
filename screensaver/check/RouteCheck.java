import android.app.ActivityManager;
import android.content.ContentResolver;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import com.android.server.display.B6LogoRouting;
import java.util.ArrayList;
import java.util.List;

public final class RouteCheck {
    public static void main(String[] args) {
        List<String> calls = new ArrayList<>();
        ContentResolver resolver = new ContentResolver() {
            @Override public Bundle call(Uri uri, String method, String arg, Bundle extras) {
                if (uri.getEncodedAuthority().startsWith("10@") && method.equals("show_logo")
                        && !Settings.System.broken && Settings.System.value != 0) {
                    throw new AssertionError("Child screen saver started before the setting was corrected");
                }
                calls.add(uri.getEncodedAuthority() + ":" + method);
                return new Bundle();
            }
        };
        Uri uri = new Uri("com.xrz.LogoProvider");
        Object first = new Object();
        Object second = new Object();
        ActivityManager.user = 0;
        B6LogoRouting.call(resolver, uri, "show_logo", "", new Bundle(), first);
        if (Settings.System.reads != 0 || Settings.System.writes != 0) throw new AssertionError("Owner settings touched");
        ActivityManager.user = 10;
        B6LogoRouting.call(resolver, uri, "show_logo", "", new Bundle(), second);
        B6LogoRouting.call(resolver, uri, "show_logo", "", new Bundle(), second);
        if (Settings.System.reads != 2 || Settings.System.writes != 1) throw new AssertionError("Unexpected child writes");
        Settings.System.broken = true;
        B6LogoRouting.call(resolver, uri, "show_logo", "", new Bundle(), second);
        if (Log.warnings != 1) throw new AssertionError("Settings failure not logged");
        ActivityManager.user = 0;
        B6LogoRouting.call(resolver, uri, "hide_logo", "", new Bundle(), second);
        ActivityManager.user = 10;
        B6LogoRouting.call(resolver, uri, "hide_logo", "", new Bundle(), first);
        B6LogoRouting.call(resolver, uri, "hide_logo", "", new Bundle(), first);
        if (!calls.equals(List.of("0@com.xrz.LogoProvider:show_logo", "10@com.xrz.LogoProvider:show_logo",
                "10@com.xrz.LogoProvider:show_logo", "10@com.xrz.LogoProvider:show_logo",
                "10@com.xrz.LogoProvider:hide_logo", "0@com.xrz.LogoProvider:hide_logo"))) {
            throw new AssertionError(calls);
        }
        System.out.println("PASS: writes only for the child, before show, only when needed; routes wake and handles settings failure");
    }
}
