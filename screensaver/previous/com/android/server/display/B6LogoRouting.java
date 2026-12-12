package com.android.server.display;

import android.app.ActivityManager;
import android.content.ContentResolver;
import android.net.Uri;
import android.os.Bundle;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class B6LogoRouting {
    private static final Map<Object, Integer> SHOWN_USERS = Collections.synchronizedMap(new WeakHashMap<>());

    public static Bundle call(ContentResolver resolver, Uri uri, String method,
            String argument, Bundle extras, Object controller) {
        Integer shownUser = SHOWN_USERS.get(controller);
        if ("show_logo".equals(method)) {
            int user = currentUser();
            if (shownUser != null && shownUser != user) {
                resolver.call(forUser(uri, shownUser), "hide_logo", argument, extras);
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
