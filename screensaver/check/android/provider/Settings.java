package android.provider;

import android.content.ContentResolver;

public final class Settings {
    public static final class System {
        public static int value = 1;
        public static int reads;
        public static int writes;
        public static boolean broken;

        public static int getIntForUser(ContentResolver resolver, String key, int fallback, int user) {
            verify(key, user);
            reads++;
            if (broken) throw new IllegalStateException("test failure");
            return value;
        }

        public static boolean putIntForUser(ContentResolver resolver, String key, int newValue, int user) {
            verify(key, user);
            if (newValue != 0) throw new AssertionError(newValue);
            value = newValue;
            writes++;
            return true;
        }

        private static void verify(String key, int user) {
            if (user != 10 || !key.equals("deepsleep_open_airplane")) throw new AssertionError(user + ":" + key);
        }
    }
}
