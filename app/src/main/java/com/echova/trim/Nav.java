package com.echova.trim;

import android.app.Activity;
import android.content.Intent;
import android.view.View;

/** Bottom navigation helper. selected: 0 = Home, 1 = Library, 2 = Settings */
public final class Nav {
    private Nav() {}

    public static void setup(final Activity a, final int selected) {
        View[] v = { a.findViewById(R.id.nav_home), a.findViewById(R.id.nav_library), a.findViewById(R.id.nav_settings) };
        for (int i = 0; i < v.length; i++) {
            final int target = i;
            v[i].setSelected(i == selected);
            v[i].setOnClickListener(x -> {
                Utils.tick(a, x);
                go(a, selected, target);
            });
        }
    }

    private static void go(Activity a, int cur, int target) {
        if (cur == target) return;
        if (target == 0) {
            Intent i = new Intent(a, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            a.startActivity(i);
            a.finish();
        } else {
            a.startActivity(new Intent(a, target == 1 ? LibraryActivity.class : SettingsActivity.class));
            if (cur != 0) a.finish();
        }
        a.overridePendingTransition(0, 0);
    }
}
