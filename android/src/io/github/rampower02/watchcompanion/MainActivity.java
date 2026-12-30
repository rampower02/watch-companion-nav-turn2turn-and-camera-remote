// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final String SOURCE = "https://github.com/rampower02/watch-companion-nav-turn2turn-and-camera-remote";
    private static final String NOTICE = "This is the phone app that Turn2Turn Nav and Camera Control need. They run on "
            + "your watch and cannot read directions or press camera buttons by themselves, so this app does it for them. "
            + "Keep it installed.\n\n"
            + "It uses two sensitive permissions, which you turn on yourself:\n\n"
            + "• Notification access: reads the Maps navigation notification. Other notifications are ignored.\n\n"
            + "• Accessibility: when you ask from the watch, presses buttons in the camera app and opens Maps or its "
            + "voice search. While you navigate, it reads the speed limit from the Maps screen. While Camera Control is "
            + "open, it reads the camera's buttons to know the current mode.\n\n"
            + "Nothing is sent over the internet, sold or shared. Data goes only to your watch, through the Zepp app. "
            + "The last texts read stay in memory for Copy diagnostics, until you copy them.\n\n"
            + "Speed limits and directions can be wrong: always follow the road signs.\n\n"
            + "Compatible with Google Maps. Not affiliated with Google, Amazfit or Zepp Health.\n\n"
            + "Written by Claude, Anthropic's AI, for rampower02. Free software under the GNU GPL v3 or later, "
            + "without any warranty.";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private TextView status;
    private TextView diagnostics;
    private Button cameraButton;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            LocalServer s = CompanionApp.server;
            boolean ready = s.listening && MapsListener.connected
                    && "on".equals(MapsListener.mapsAllowed(MainActivity.this)) && ShutterService.isConnected();
            status.setText(mark(s.listening) + " Link with Zepp" + (s.error == null ? "" : " (" + s.error + ")")
                    + "\n" + mark("on".equals(MapsListener.access(MainActivity.this))) + " Notification access (navigation)"
                    + "\n" + mark("on".equals(MapsListener.mapsAllowed(MainActivity.this))) + " Maps notifications"
                    + "\n" + mark(ShutterService.isConnected()) + " Accessibility (camera, speed limit, opening Maps)"
                    + (ready ? "\n\nEverything is ready." : "\n\nSetup needed: turn on the items marked ❌ in section 1."));
            diagnostics.setText(report());
            handler.postDelayed(this, 1000);
        }
    };

    private static String report() {
        return "NAVIGATION\n" + MapsListener.diagnostics + "\n\nSPEED LIMIT\n" + ShutterService.speedDiagnostics
                + "\n\nMAPS VOICE INPUT\n" + ShutterService.voiceDiagnostics
                + "\n\nCAMERA, LAST COMMAND\n" + ShutterService.commandDiagnostics
                + "\n\nCAMERA NOW\n" + ShutterService.diagnostics;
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
        body("Turn on Watch Companion in both lists:");
        link("Notification access", new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        link("Accessibility", new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        body("If Android says \"Restricted setting\" or the switch does not work, that is normal for apps installed "
                + "from a file. After trying once, tap App info, then ⋮ at the top right, then \"Allow restricted "
                + "settings\". Then turn on both again.");
        link("App info", new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));

        body("Maps must be allowed to show notifications: Turn2Turn Nav reads the directions from there.");
        link("Maps notifications", new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, "com.google.android.apps.maps"));

        heading("2. Install on the watch");
        body("Installed them from the Zepp store? Skip this section.\n\n"
                + "Otherwise use the QR codes. This needs Zepp's developer mode, once:\n\n"
                + "1. Tap \"Get the QR codes\" and save both QR pictures to this phone.\n"
                + "2. In Zepp, open Profile > Settings > About and tap the Zepp icon 7 times. This turns on developer mode.\n"
                + "3. Go back to Settings and open Developer mode.\n"
                + "4. Tap + at the top right, then Scan, and choose the Turn2Turn Nav picture from the gallery.\n"
                + "5. Do the same with the Camera Control picture.\n\n"
                + "Keep Watch Companion open while installing: it provides the files.");
        link("Get the QR codes", new Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE + "/releases/latest")));
        body("On some phones these buttons do the same without the QR codes. Developer mode must be on.");
        link("Install Turn2Turn Nav", install("nav"));
        link("Install Camera Control", install("camera"));

        heading("3. Camera app");
        body("The camera that \"Open\" starts from the watch.");
        cameraButton = button(cameraLabel(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseCamera();
            }
        });

        heading("4. Button positions");
        body("Used only when a camera button is not recognised automatically. Percent of the screen.");
        slider("Shutter, left to right", "x", ShutterService.DEFAULT_X);
        slider("Shutter, top to bottom", "y", ShutterService.DEFAULT_Y);
        slider("Flip, left to right", "flipX", ShutterService.DEFAULT_FLIP_X);
        slider("Flip, top to bottom", "flipY", ShutterService.DEFAULT_FLIP_Y);
        slider("Photo / Video bar, top to bottom", "modeY", ShutterService.DEFAULT_MODE_Y);

        heading("About");
        button("About, privacy and license", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                notice(false);
            }
        });
        link("Source code", new Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE)));

        heading("Diagnostics");
        diagnostics = body("");
        diagnostics.setTextIsSelectable(true);
        button("Copy diagnostics", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                        .setPrimaryClip(ClipData.newPlainText("Watch Companion", report()));
            }
        });
        if (!getSharedPreferences("app", MODE_PRIVATE).getBoolean("agreed", false)) notice(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        cameraButton.setText(cameraLabel()); // the chosen app may have been uninstalled meanwhile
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

    /** firstTime: must be accepted before the app, and its permission buttons, can be used. */
    private void notice(boolean firstTime) {
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Before you start").setMessage(NOTICE)
                .setCancelable(!firstTime);
        if (firstTime) {
            b.setPositiveButton("I agree", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    getSharedPreferences("app", MODE_PRIVATE).edit().putBoolean("agreed", true).apply();
                }
            }).setNegativeButton("Exit", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    finish();
                }
            });
        } else {
            b.setTitle("About, privacy and license").setPositiveButton("Close", null);
        }
        b.show();
    }

    private String cameraLabel() {
        String pkg = ShutterService.chosenCamera(this);
        if (pkg == null) return "Phone's default camera";
        try {
            return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg + " (not installed)";
        }
    }

    private void chooseCamera() {
        PackageManager pm = getPackageManager();
        final List<String> packages = new ArrayList<String>();
        List<CharSequence> names = new ArrayList<CharSequence>();
        packages.add(null);
        names.add("Phone's default camera");
        for (ResolveInfo i : pm.queryIntentActivities(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), PackageManager.MATCH_ALL)) {
            if (packages.contains(i.activityInfo.packageName)) continue;
            packages.add(i.activityInfo.packageName);
            names.add(i.activityInfo.applicationInfo.loadLabel(pm));
        }
        new AlertDialog.Builder(this).setTitle("Camera app")
                .setSingleChoiceItems(names.toArray(new CharSequence[0]), packages.indexOf(ShutterService.chosenCamera(this)),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                getSharedPreferences(ShutterService.PREFS, MODE_PRIVATE).edit()
                                        .putString("camera", packages.get(which)).apply();
                                cameraButton.setText(cameraLabel());
                                dialog.dismiss();
                            }
                        }).show();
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

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        list.addView(b);
        return b;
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
