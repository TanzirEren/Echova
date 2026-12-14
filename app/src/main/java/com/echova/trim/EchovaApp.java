package com.echova.trim;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

public class EchovaApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        applyTheme(new Prefs(this).theme());
    }

    /** 0 = follow system, 1 = light, 2 = dark */
    public static void applyTheme(int mode) {
        int m = mode == 1 ? AppCompatDelegate.MODE_NIGHT_NO
                : mode == 2 ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        AppCompatDelegate.setDefaultNightMode(m);
    }
}
