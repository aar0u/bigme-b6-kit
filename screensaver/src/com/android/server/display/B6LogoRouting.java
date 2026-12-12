package com.android.server.display;

import android.app.ActivityManager;
import android.content.ContentResolver;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class B6LogoRouting {
    private static final String TAG = "B6LogoRouting";
    private static final int CHILD_USER = 10;
    private static final String DEEP_SLEEP_AIRPLANE = "deepsleep_open_airplane";
    private static final Map<Object, Integer> SHOWN_USERS = Collections.synchronizedMap(new WeakHashMap<>());

    public static Bundle call(ContentResolver resolver, Uri uri, String method,
            String argument, Bundle extras, Object controller) {
        Integer shownUser = SHOWN_USERS.get(controller);
        if ("show_logo".equals(method)) {
            int user = currentUser();
            if (shownUser != null && shownUser != user) {
                resolver.call(forUser(uri, shownUser), "hide_logo", argument, extras);
            }
            if (user == CHILD_USER) {
                keepChildAirplaneOff(resolver);
            }
            SHOWN_USERS.put(controller, user);
            return resolver.call(forUser(uri, user), method, argument, extras);
        }
        if ("hide_logo".equals(method) && shownUser != null) {
            Bundle result = resolver.call(forUser(uri, shownUser), method, argument, extras);
            SHOWN_USERS.remove(controller);
            return result;
        }
        return null;
    }

    private static void keepChildAirplaneOff(ContentResolver resolver) {
        try {
            Class<?> settings = Settings.System.class;
            Object value = settings.getMethod("getIntForUser", ContentResolver.class,
                    String.class, int.class, int.class)
                    .invoke(null, resolver, DEEP_SLEEP_AIRPLANE, 0, CHILD_USER);
            if (!Integer.valueOf(1).equals(value)) {
                return;
            }
            Object updated = settings.getMethod("putIntForUser", ContentResolver.class,
                    String.class, int.class, int.class)
                    .invoke(null, resolver, DEEP_SLEEP_AIRPLANE, 0, CHILD_USER);
            if (Boolean.TRUE.equals(updated)) {
                Log.i(TAG, "Corrected child deep-sleep airplane setting before screensaver");
            } else {
                Log.w(TAG, "Settings provider rejected child deep-sleep airplane correction");
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            // Display routing must still work if a firmware update changes the settings API.
            Log.w(TAG, "Could not correct child deep-sleep airplane setting", error);
        }
    }

    private static Uri forUser(Uri uri, int user) {
        return uri.buildUpon().encodedAuthority(user + "@" + uri.getEncodedAuthority()).build();
    }

    private static int currentUser() {
        try {
            int user = (Integer) ActivityManager.class.getMethod("getCurrentUser").invoke(null);
            if (user >= 0) {
                return user;
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot resolve screensaver user", failure);
        }
        throw new IllegalStateException("Invalid screensaver user");
    }
}
