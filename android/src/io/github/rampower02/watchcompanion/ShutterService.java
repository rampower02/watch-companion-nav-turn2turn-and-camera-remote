// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ApplicationInfo;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Presses camera buttons when the watch asks, only inside a camera app, opens Maps, and reads its speed limit. */
public class ShutterService extends AccessibilityService {
    static final String PREFS = "shutter";
    static final int DEFAULT_X = 50, DEFAULT_Y = 82; // percent of the screen
    static final int DEFAULT_FLIP_X = 83, DEFAULT_FLIP_Y = 82;

    static final int DEFAULT_MODE_Y = 73; // height of the Photo / Video bar

    static volatile String commandDiagnostics = "";
    static volatile String voiceDiagnostics = "Not used yet.";
    static volatile String speedDiagnostics = "Maps has not been on screen yet.";
    static volatile String diagnostics = "No camera command received yet.";

    private static volatile ShutterService instance;

    static boolean isConnected() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}

    /** Answer for the watch: an error code or null, plus the camera state when it can be read. */
    static class Reply {
        final String error;
        final String mode;
        final Boolean recording;

        Reply(String error, String mode, Boolean recording) {
            this.error = error;
            this.mode = mode;
            this.recording = recording;
        }
    }

    /** What is on the camera screen right now. */
    private static class Screen {
        final Rect[] buttons = new Rect[4];
        final Set<String> features = new HashSet<String>();
        String pkg;
        String mode;
        Boolean recording;

        Reply reply(String error) {
            return new Reply(error, mode, recording);
        }
    }

    private static Reply error(String code) {
        return new Reply(code, null, null);
    }

    static Reply state() {
        ShutterService s = instance;
        String error = check(s);
        if (error != null) return error(error);
        Screen screen = s.read("state");
        return screen == null ? error("not_camera") : screen.reply(null);
    }

    static Reply openCamera() throws InterruptedException {
        ShutterService s = instance;
        if (s == null) return error("no_service");
        if (!s.screenOn()) return error("screen_off");
        if (!s.launch(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) return error("failed");
        for (int i = 0; i < 14; i++) {
            Thread.sleep(250);
            if (check(s) == null) break;
        }
        if (check(s) != null) return error("check_phone"); // e.g. Android is asking which camera to use
        Thread.sleep(600); // let the camera draw its controls
        Screen screen = s.read("open");
        if (screen == null) return error("check_phone");
        // The camera comes back in its last mode. If it is not known yet, go to a known one.
        Rect photo = screen.buttons[CameraLabels.PHOTO];
        if (screen.mode == null && photo != null && s.tap(photo.exactCenterX(), photo.exactCenterY()) == null) {
            return s.learned("photo");
        }
        return screen.reply(null);
    }

    static Reply shoot() throws InterruptedException {
        return tapButton("shutter", CameraLabels.SHUTTER, "x", DEFAULT_X, "y", DEFAULT_Y);
    }

    static Reply flip() throws InterruptedException {
        return tapButton("flip", CameraLabels.FLIP, "flipX", DEFAULT_FLIP_X, "flipY", DEFAULT_FLIP_Y);
    }

    /**
     * Taps the mode name if it can be found. Otherwise video is opened by asking Android for it, and photo
     * by swiping one step along the mode bar from video (Android's photo request reopens the last mode).
     */
    static Reply mode(boolean video) throws InterruptedException {
        ShutterService s = instance;
        String error = check(s);
        if (error != null) return error(error);
        String wanted = video ? "video" : "photo";
        Screen screen = s.read(wanted);
        if (screen == null) return error("not_camera");
        if (wanted.equals(screen.mode)) return screen.reply(null);
        Rect r = screen.buttons[video ? CameraLabels.VIDEO : CameraLabels.PHOTO];
        if (r != null) {
            error = s.tap(r.exactCenterX(), r.exactCenterY());
        } else {
            if (video || !"video".equals(screen.mode)) {
                if (!s.launch(MediaStore.INTENT_ACTION_VIDEO_CAMERA)) return error("failed");
                Thread.sleep(1500);
                if (check(s) != null) return error("check_phone");
            }
            if (!video) {
                DisplayMetrics m = s.display();
                float y = m.heightPixels * s.getSharedPreferences(PREFS, MODE_PRIVATE).getInt("modeY", DEFAULT_MODE_Y) / 100f;
                error = s.gesture(m.widthPixels * 0.70f, y, m.widthPixels * 0.40f, y, 250);
            }
        }
        return error != null ? screen.reply(error) : s.learned(wanted);
    }

    /** After switching: remember how this mode looks. */
    private Reply learned(String mode) throws InterruptedException {
        Thread.sleep(900);
        Screen screen = read("after " + mode);
        if (screen != null && !Boolean.TRUE.equals(screen.recording)) {
            ModeMemory memory = memory(screen.pkg);
            memory.learn(mode, screen.features);
            getSharedPreferences("modes", MODE_PRIVATE).edit().putStringSet(screen.pkg + "/photo", memory.photo)
                    .putStringSet(screen.pkg + "/video", memory.video).apply();
        }
        return new Reply(null, mode, screen == null ? null : screen.recording);
    }

    private ModeMemory memory(String pkg) {
        SharedPreferences p = getSharedPreferences("modes", MODE_PRIVATE);
        return new ModeMemory(p.getStringSet(pkg + "/photo", null), p.getStringSet(pkg + "/video", null));
    }

    /** Speed limit shown by Maps, or 0. Only possible while Maps is on the phone's screen. */
    static int speedLimit() {
        ShutterService s = instance;
        if (s == null || !s.screenOn()) return 0;
        AccessibilityNodeInfo root = s.getRootInActiveWindow();
        if (root == null || !MapsListener.MAPS.contentEquals(string(root.getPackageName()))) return 0;
        int limit = 0;
        StringBuilder seenLabels = new StringBuilder();
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<AccessibilityNodeInfo>();
        queue.add(root);
        for (int seen = 0; !queue.isEmpty() && seen < 1500; seen++) {
            AccessibilityNodeInfo node = queue.poll();
            if (node.isVisibleToUser()) {
                String id = string(node.getViewIdResourceName());
                String text = string(node.getText()), desc = string(node.getContentDescription());
                if (limit == 0) limit = SpeedLimit.parse(id, text, desc);
                if (seenLabels.length() < 2000 && SpeedLimit.related(id, text, desc)) {
                    Rect r = new Rect();
                    node.getBoundsInScreen(r);
                    seenLabels.append('\n').append(id.substring(id.lastIndexOf('/') + 1)).append(" | ").append(text)
                            .append(" | ").append(desc).append(" | ").append(r.toShortString());
                }
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        speedDiagnostics = "limit=" + limit + seenLabels;
        return limit;
    }

    /** Whether Maps is what the phone is showing. */
    static boolean mapsOnScreen() {
        ShutterService s = instance;
        return s != null && s.screenOn() && s.mapsRoot() != null;
    }

    private AccessibilityNodeInfo mapsRoot() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        return root != null && MapsListener.MAPS.contentEquals(string(root.getPackageName())) ? root : null;
    }

    /** Opens Maps and, if asked, taps the microphone of its search bar. */
    static String openMaps(boolean voice) throws InterruptedException {
        ShutterService s = instance;
        if (s == null) return "no_service";
        if (!s.screenOn()) return "screen_off";
        Intent intent = s.getPackageManager().getLaunchIntentForPackage(MapsListener.MAPS);
        if (intent == null) return "no_maps";
        try {
            s.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            return "failed";
        }
        for (int i = 0; i < 16 && s.mapsRoot() == null; i++) Thread.sleep(250);
        if (s.mapsRoot() == null) return "check_phone"; // e.g. the phone is locked
        if (!voice) return null;
        for (int i = 0; i < 12; i++) { // Maps draws its search bar a moment later
            Thread.sleep(300);
            Rect mic = s.findMicrophone();
            if (mic != null) return s.tap(mic.exactCenterX(), mic.exactCenterY());
        }
        return "no_mic";
    }

    private Rect findMicrophone() {
        AccessibilityNodeInfo root = mapsRoot();
        if (root == null) return null;
        int width = display().widthPixels;
        Rect found = null;
        StringBuilder icons = new StringBuilder();
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<AccessibilityNodeInfo>();
        queue.add(root);
        for (int seen = 0; !queue.isEmpty() && seen < 1500; seen++) {
            AccessibilityNodeInfo node = queue.poll();
            Rect r = new Rect();
            node.getBoundsInScreen(r);
            // Icons only: places and searches are wider, and never end up in the diagnostics.
            if (node.isVisibleToUser() && !r.isEmpty() && r.width() < width / 5) {
                String id = string(node.getViewIdResourceName());
                String text = string(node.getText()), desc = string(node.getContentDescription());
                if (found == null && VoiceButton.matches(id, text, desc)) found = r;
                if (node.isClickable() && icons.length() < 2000) {
                    icons.append('\n').append(id.substring(id.lastIndexOf('/') + 1)).append(" | ").append(desc)
                            .append(" | ").append(r.toShortString());
                }
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        voiceDiagnostics = "microphone=" + (found == null ? "not found" : found.toShortString()) + icons;
        return found;
    }

    private static String check(ShutterService s) {
        if (s == null) return "no_service";
        if (!s.screenOn()) return "screen_off";
        AccessibilityNodeInfo root = s.getRootInActiveWindow();
        return root == null || !s.isCamera(root) ? "not_camera" : null;
    }

    private boolean isCamera(AccessibilityNodeInfo root) {
        String pkg = String.valueOf(root.getPackageName());
        return CameraLabels.isCamera(pkg) || pkg.equals(chosenCamera(this));
    }

    private static Reply tapButton(String name, int what, String keyX, int defX, String keyY, int defY)
            throws InterruptedException {
        ShutterService s = instance;
        String error = check(s);
        if (error != null) return error(error);
        Screen screen = s.read(name);
        if (screen == null) return error("not_camera");
        Rect r = screen.buttons[what];
        if (r != null) return screen.reply(s.tap(r.exactCenterX(), r.exactCenterY()));
        DisplayMetrics m = s.display();
        SharedPreferences p = s.getSharedPreferences(PREFS, MODE_PRIVATE);
        return screen.reply(s.tap(m.widthPixels * p.getInt(keyX, defX) / 100f, m.heightPixels * p.getInt(keyY, defY) / 100f));
    }

    private DisplayMetrics display() {
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        return m;
    }

    /** Package picked in the companion app, or null for the phone's default camera (also if it was uninstalled). */
    static String chosenCamera(Context c) {
        String pkg = c.getSharedPreferences(PREFS, MODE_PRIVATE).getString("camera", null);
        return pkg != null && isInstalled(c, pkg) ? pkg : null;
    }

    private static boolean isInstalled(Context c, String pkg) {
        try {
            ApplicationInfo a = c.getPackageManager().getApplicationInfo(pkg, 0);
            return a.enabled && (a.flags & ApplicationInfo.FLAG_INSTALLED) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private boolean launch(String action) {
        Intent intent = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setPackage(chosenCamera(this));
        try {
            startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean screenOn() {
        return ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
    }

    /** Reads the open camera app and records what was on screen, for the diagnostics. */
    private Screen read(String command) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !isCamera(root)) return null;
        Screen screen = new Screen();
        screen.pkg = String.valueOf(root.getPackageName());
        int width = display().widthPixels;
        StringBuilder labels = new StringBuilder();
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<AccessibilityNodeInfo>();
        queue.add(root);
        for (int seen = 0; !queue.isEmpty() && seen < 2000; seen++) {
            AccessibilityNodeInfo node = queue.poll();
            if (node.isVisibleToUser()) {
                String id = string(node.getViewIdResourceName());
                String text = string(node.getText()), desc = string(node.getContentDescription());
                boolean on = node.isSelected() || node.isChecked();
                Rect r = new Rect();
                node.getBoundsInScreen(r);
                for (int what = 0; what < 4; what++) {
                    if (screen.buttons[what] != null || r.isEmpty() || !CameraLabels.matches(what, id, text, desc)) continue;
                    screen.buttons[what] = r;
                    if (what == CameraLabels.SHUTTER) screen.recording = CameraLabels.recording(desc);
                }
                // Digits change by themselves (timers, zoom); positions are rounded.
                if (screen.features.size() < 400) {
                    screen.features.add((id + "|" + string(node.getClassName()) + "|" + text + "|" + desc).replaceAll("\\d+", "#")
                            + "|" + on + "|" + r.centerX() * 25 / Math.max(1, width));
                }
                if (!(id + text + desc).isEmpty() && labels.length() < 6000) {
                    labels.append('\n').append(id.substring(id.lastIndexOf('/') + 1)).append(" | ").append(text)
                            .append(" | ").append(desc).append(" | ").append(r.toShortString()).append(on ? " | selected" : "");
                }
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        ModeMemory memory = memory(screen.pkg);
        screen.mode = memory.detect(screen.features);
        diagnostics = screen.pkg + "\ncommand=" + command + " mode=" + screen.mode + " recording=" + screen.recording
                + " elements=" + screen.features.size() + " learned photo=" + (memory.photo == null ? 0 : memory.photo.size())
                + " video=" + (memory.video == null ? 0 : memory.video.size())
                + "\nshutter, flip, photo, video=" + Arrays.toString(screen.buttons) + "\nid | text | label | position" + labels;
        // Keep the last real command too: the watch asks for the state every few seconds.
        if (!command.equals("state")) commandDiagnostics = diagnostics;
        return screen;
    }

    private static String string(CharSequence s) {
        return s == null ? "" : s.toString();
    }

    private String tap(float x, float y) throws InterruptedException {
        return gesture(x, y, x, y, 60);
    }

    private String gesture(float x, float y, float toX, float toY, int ms) throws InterruptedException {
        Path path = new Path();
        path.moveTo(x, y);
        if (toX != x || toY != y) path.lineTo(toX, toY);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, ms)).build();
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] ok = new boolean[1];
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription g) {
                ok[0] = true;
                latch.countDown();
            }

            @Override
            public void onCancelled(GestureDescription g) {
                latch.countDown();
            }
        }, null);
        return accepted && latch.await(2, TimeUnit.SECONDS) && ok[0] ? null : "failed";
    }
}
