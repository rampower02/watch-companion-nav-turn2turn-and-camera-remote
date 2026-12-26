package it.bip6.companion;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Presses camera buttons, only when the watch asks and only inside a camera app. */
public class ShutterService extends AccessibilityService {
    static final String PREFS = "shutter";
    static final int DEFAULT_X = 50, DEFAULT_Y = 82; // percent of the screen
    static final int DEFAULT_FLIP_X = 83, DEFAULT_FLIP_Y = 82;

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
        final boolean[] selected = new boolean[4];
        String shutter;
        int width;

        private float offset(int what) {
            return !centredModes || buttons[what] == null ? 1 : Math.abs(buttons[what].exactCenterX() / width - 0.5f);
        }

        String mode() {
            return CameraLabels.currentMode(selected[CameraLabels.PHOTO], selected[CameraLabels.VIDEO], shutter,
                    offset(CameraLabels.PHOTO), offset(CameraLabels.VIDEO));
        }

        Reply reply(String error) {
            return new Reply(error, mode(), shutter == null ? null : Boolean.valueOf(shutter.equals("recording")));
        }
    }

    /** False once this camera app is seen to keep its mode names in fixed places. */
    private static volatile boolean centredModes = true;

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
        Rect photo = screen.buttons[CameraLabels.PHOTO];
        // The camera may come back in its last mode. If that cannot be read, go to a known one.
        if (screen.mode() == null && photo != null && s.tap(photo.exactCenterX(), photo.exactCenterY()) == null) {
            return new Reply(null, "photo", false);
        }
        return screen.reply(null);
    }

    static Reply shoot() throws InterruptedException {
        return tapButton("shutter", CameraLabels.SHUTTER, "x", DEFAULT_X, "y", DEFAULT_Y);
    }

    static Reply flip() throws InterruptedException {
        return tapButton("flip", CameraLabels.FLIP, "flipX", DEFAULT_FLIP_X, "flipY", DEFAULT_FLIP_Y);
    }

    /** Taps the mode name if it is on screen, otherwise asks Android for the camera in that mode. */
    static Reply mode(boolean video) throws InterruptedException {
        ShutterService s = instance;
        String error = check(s);
        if (error != null) return error(error);
        String wanted = video ? "video" : "photo";
        Screen screen = s.read(wanted);
        if (screen == null) return error("not_camera");
        Rect r = screen.buttons[video ? CameraLabels.VIDEO : CameraLabels.PHOTO];
        if (r == null) {
            boolean ok = s.launch(video ? MediaStore.INTENT_ACTION_VIDEO_CAMERA : MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
            return ok ? new Reply(null, wanted, null) : error("failed");
        }
        error = s.tap(r.exactCenterX(), r.exactCenterY());
        if (error != null) return screen.reply(error);
        Thread.sleep(800);
        Screen after = s.read(wanted);
        // The tap worked but the names did not move: their position says nothing in this app.
        if (after != null && after.mode() != null && !after.mode().equals(wanted)) centredModes = false;
        return new Reply(null, wanted, null);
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

    /** Package picked in the companion app, or null for the phone's default camera. */
    static String chosenCamera(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getString("camera", null);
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
        screen.width = display().widthPixels;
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
                    screen.selected[what] = on;
                    if (what == CameraLabels.SHUTTER) screen.shutter = CameraLabels.shutterMeaning(desc);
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
        diagnostics = root.getPackageName() + "\ncommand=" + command + " mode=" + screen.mode() + " shutter=" + screen.shutter
                + " centred=" + centredModes + "\nshutter, flip, photo, video=" + Arrays.toString(screen.buttons)
                + "\nid | text | label | position" + labels;
        return screen;
    }

    private static String string(CharSequence s) {
        return s == null ? "" : s.toString();
    }

    private String tap(float x, float y) throws InterruptedException {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 60)).build();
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
