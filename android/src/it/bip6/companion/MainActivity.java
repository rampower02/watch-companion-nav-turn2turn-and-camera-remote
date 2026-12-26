package it.bip6.companion;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private TextView status;
    private TextView diagnostics;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            LocalServer s = CompanionApp.server;
            status.setText(mark(s.listening) + " Link with Zepp" + (s.error == null ? "" : " (" + s.error + ")")
                    + "\n" + mark(MapsListener.connected) + " Notification access (navigation)"
                    + "\n" + mark(ShutterService.isConnected()) + " Accessibility (camera)");
            diagnostics.setText(report());
            handler.postDelayed(this, 1000);
        }
    };

    private static String report() {
        return "NAVIGATION\n" + MapsListener.diagnostics + "\n\nCAMERA\n" + ShutterService.diagnostics;
    }

    private static String mark(boolean ok) {
        return ok ? "✅" : "❌";
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int pad = dp(20);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(pad, pad, pad, pad * 2);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        setContentView(scroll);

        heading("Status");
        status = body("");

        heading("1. Permissions");
        body("If a permission is blocked: App info, ⋮ menu at the top, \"Allow restricted settings\".");
        link("App info", new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
        link("Notification access", new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        link("Accessibility", new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));

        heading("2. Install on the watch");
        body("If these buttons do not open Zepp, scan the two QR codes from Zepp's developer mode. "
                + "Keep this app open while installing.");
        link("Install Bip Nav", install("nav"));
        link("Install Bip Shutter", install("camera"));

        heading("3. Button positions");
        body("Used only when a camera button is not recognised automatically. Percent of the screen.");
        slider("Shutter, left to right", "x", ShutterService.DEFAULT_X);
        slider("Shutter, top to bottom", "y", ShutterService.DEFAULT_Y);
        slider("Flip, left to right", "flipX", ShutterService.DEFAULT_FLIP_X);
        slider("Flip, top to bottom", "flipY", ShutterService.DEFAULT_FLIP_Y);

        heading("Diagnostics");
        diagnostics = body("");
        diagnostics.setTextIsSelectable(true);
        button("Copy diagnostics", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                        .setPrimaryClip(ClipData.newPlainText("Bip 6", report()));
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh.run();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private static Intent install(String app) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("zpkd1://127.0.0.1:" + LocalServer.PORT + "/" + app + ".zip"));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void heading(String s) {
        TextView t = body(s);
        t.setTextSize(20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(20), 0, dp(4));
    }

    private TextView body(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setPadding(0, dp(4), 0, dp(4));
        list.addView(t);
        return t;
    }

    private void button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        list.addView(b);
    }

    private void link(String label, final Intent intent) {
        button(label, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(intent);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, "No app can open this: use the QR code", Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void slider(final String label, final String key, int def) {
        final SharedPreferences prefs = getSharedPreferences(ShutterService.PREFS, MODE_PRIVATE);
        final TextView t = body("");
        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                t.setText(label + ": " + value + "%");
                if (fromUser) prefs.edit().putInt(key, value).apply();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {}

            @Override
            public void onStopTrackingTouch(SeekBar s) {}
        });
        bar.setProgress(prefs.getInt(key, def));
        t.setText(label + ": " + bar.getProgress() + "%");
        list.addView(bar);
    }
}
