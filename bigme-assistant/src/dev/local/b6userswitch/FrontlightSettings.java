package dev.local.b6userswitch;

import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.provider.Settings;

public final class FrontlightSettings extends ContentProvider {
    private static final Uri URI = Uri.parse("content://dev.local.b6userswitch.frontlight");
    private static final String[] LIGHT_MODES = {"LightOff", "LightDay", "LightNight", "LightBed", "LightUser"};
    static final int[] LEVELS = {
        0, 2, 20, 30, 40, 50, 60, 70, 80, 90, 102, 108, 114, 120, 126, 132,
        138, 144, 150, 156, 162, 168, 174, 180, 188, 192, 198, 204, 206, 208,
        210, 212, 214, 216, 218, 220, 222
    };

    enum Channel {
        COLD("冷光", "screen_brightness_cold", "ColdValue", "LastColdLight", "_Brightness", 210),
        WARM("暖光", "screen_brightness_warm", "WarmValue", "LastWarmLight", "_ColorTemp", 0);

        final String label;
        final String valueKey;
        final String indexKey;
        final String lastKey;
        final String modeSuffix;
        final int fallback;

        Channel(String label, String valueKey, String indexKey, String lastKey, String modeSuffix, int fallback) {
            this.label = label;
            this.valueKey = valueKey;
            this.indexKey = indexKey;
            this.lastKey = lastKey;
            this.modeSuffix = modeSuffix;
            this.fallback = fallback;
        }
    }

    static Bundle read(ContentResolver resolver) {
        return resolver.call(URI, "read", null, null);
    }

    static boolean save(ContentResolver resolver, Channel channel, int index) {
        Bundle args = new Bundle();
        args.putInt("index", index);
        Bundle result = resolver.call(URI, "save", channel.name(), args);
        return result != null && result.getBoolean("saved");
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!getContext().getPackageName().equals(getCallingPackage())
                || !Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0))) {
            throw new SecurityException("Frontlight is available only through the owner assistant");
        }
        if (!"read".equals(method) && !"save".equals(method)) {
            throw new IllegalArgumentException("Unknown frontlight operation");
        }
        ContentResolver resolver = getContext().getContentResolver();
        Bundle result = new Bundle();
        long identity = Binder.clearCallingIdentity();
        try {
            if ("read".equals(method)) {
                for (Channel channel : Channel.values()) {
                    result.putInt(channel.name(), Settings.System.getInt(resolver, channel.valueKey, channel.fallback));
                }
            } else {
                Channel channel = Channel.valueOf(arg);
                int index = extras == null ? -1 : extras.getInt("index", -1);
                if (index < 0 || index >= LEVELS.length) {
                    throw new IllegalArgumentException("Invalid frontlight index");
                }
                result.putBoolean("saved", saveLevel(resolver, channel, index));
            }
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
        return result;
    }

    private static boolean saveLevel(ContentResolver resolver, Channel channel, int index) {
        // The native control center reloads the active preset rather than the raw brightness.
        int mode = Settings.System.getInt(resolver, "LightMode", 1);
        String presetKey = mode >= 0 && mode < LIGHT_MODES.length ? LIGHT_MODES[mode] + channel.modeSuffix : null;
        return Settings.System.putInt(resolver, channel.indexKey, index)
                && Settings.System.putInt(resolver, channel.valueKey, LEVELS[index])
                && (presetKey == null || Settings.System.putInt(resolver, presetKey, index))
                && Settings.System.putInt(resolver, channel.lastKey, index);
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        throw new UnsupportedOperationException();
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
