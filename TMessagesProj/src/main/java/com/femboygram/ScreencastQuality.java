package com.femboygram;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.view.Display;
import android.view.WindowManager;

import org.telegram.messenger.ApplicationLoader;

/** Capture size and frame rate of a shared screen. */
public class ScreencastQuality {

    public static final String[] TITLES = {"Обычно", "720p 60", "1080p 60"};

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("femboygram", Context.MODE_PRIVATE);
    }

    public static int get() {
        int value = prefs().getInt("screencast", 0);
        return value < 0 || value >= TITLES.length ? 0 : value;
    }

    public static void set(int value) {
        prefs().edit().putInt("screencast", value).apply();
    }

    public static int fps(int defaultFps) {
        return get() == 0 ? defaultFps : 60;
    }

    /** Returns null when the stock size must be used. */
    public static Point size(int roundBy) {
        int quality = get();
        if (quality == 0) {
            return null;
        }
        WindowManager wm = (WindowManager) ApplicationLoader.applicationContext.getSystemService(Context.WINDOW_SERVICE);
        Display display = wm.getDefaultDisplay();
        Point size = new Point();
        display.getRealSize(size);
        float target = quality == 1 ? 720f : 1080f;
        float scale = Math.min(1f, target / Math.min(size.x, size.y));
        size.x = Math.max(roundBy, Math.round(size.x * scale / roundBy) * roundBy);
        size.y = Math.max(roundBy, Math.round(size.y * scale / roundBy) * roundBy);
        return size;
    }
}
