package com.echova.trim;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

public class SplashActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_splash);
        View logo = findViewById(R.id.splash_logo), text = findViewById(R.id.splash_text);
        logo.setScaleX(0.4f); logo.setScaleY(0.4f); logo.setAlpha(0f);
        text.setAlpha(0f); text.setTranslationY(40f);
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(650).start();
        text.animate().alpha(1f).translationY(0f).setStartDelay(300).setDuration(600).start();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }, 1500);
    }
}
