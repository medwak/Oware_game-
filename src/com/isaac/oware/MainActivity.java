package com.isaac.oware;

import android.app.Activity;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

public class MainActivity extends Activity implements GameView.Host {
    private GameView view;
    private SoundPool sounds;
    private int clickId, captureId;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sounds = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        clickId = sounds.load(this, R.raw.click, 1);
        captureId = sounds.load(this, R.raw.capture, 1);
        view = new GameView(this, this);
        setContentView(view);
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    public void onBackPressed() {
        if (!view.back()) super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        view.stop();
        sounds.release();
        super.onDestroy();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("oware", MODE_PRIVATE);
    }

    @Override
    public void sound(boolean capture) {
        sounds.play(capture ? captureId : clickId, 1f, 1f, 1, 0, 1f);
    }

    @Override
    public String read(String key) {
        return prefs().getString(key, null);
    }

    @Override
    public void write(String key, String value) {
        prefs().edit().putString(key, value).apply();
    }
}
