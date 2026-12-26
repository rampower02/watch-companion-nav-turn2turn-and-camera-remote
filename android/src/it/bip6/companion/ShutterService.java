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

    /** Each command returns null on success, otherwise the error code shown by the watch. */
    static String openCamera() {
        ShutterService s = instance;
        if (s == null) return "no_service";
        if (!s.screenOn()) return "screen_off";
        return s.launch(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
    }

    static String shoot() throws InterruptedException {
        return tapButton(CameraLabels.SHUTTER, "x", DEFAULT_X, "y", DEFAULT_Y);
    }

    static String flip() throws InterruptedException {
        return tapButton(CameraLabels.FLIP, "flipX", DEFAULT_FLIP_X, "flipY", DEFAULT_FLIP_Y);
    }

    /** Taps the mode name if it is on screen, otherwise asks Android for the camera in that mode. */
    static String mode(boolean video) throws InterruptedException {
        ShutterService s = instance;
        String error = check(s);
        if (error != null) return error;
        Rect r = s.find(video ? CameraLabels.VIDEO : CameraLabels.PHOTO);
        if (r != null) return s.tap(r.exactCenterX(), r.exactCenterY());
        return s.launch(video ? MediaStore.INTENT_ACTION_VIDEO_CAMERA : MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
    }

    private static String check(ShutterService s) {
        if (s == null) return "no_service";
        if (!s.screenOn()) return "screen_off";
        AccessibilityNodeInfo root = s.getRootInActiveWindow();
        return root == null || !CameraLabels.isCamera(String.valueOf(root.getPackageName())) ? "not_camera" : null;
    }

    private static String tapButton(int what, String keyX, int defX, String keyY, int defY) throws InterruptedException {
        ShutterService s = instance;
        String error = check(s);
        if (error != null) return error;
        Rect r = s.find(what);
        if (r != null) return s.tap(r.exactCenterX(), r.exactCenterY());
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) s.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);
        SharedPreferences p = s.getSharedPreferences(PREFS, MODE_PRIVATE);
        return s.tap(m.widthPixels * p.getInt(keyX, defX) / 100f, m.heightPixels * p.getInt(keyY, defY) / 100f);
    }

    private String launch(String action) {
        try {
            startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return null;
        } catch (RuntimeException e) {
            return "failed";
        }
    }

    private boolean screenOn() {
        return ((PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
    }

    /** Finds a button in the open camera app and records what was on screen, for the diagnostics. */
    private Rect find(int what) {
        StringBuilder seenLabels = new StringBuilder();
        Rect match = null;
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<AccessibilityNodeInfo>();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !CameraLabels.isCamera(String.valueOf(root.getPackageName()))) return null;
        queue.add(root);
        for (int seen = 0; !queue.isEmpty() && seen < 2000; seen++) {
            AccessibilityNodeInfo node = queue.poll();
            if (node.isVisibleToUser()) {
                String id = string(node.getViewIdResourceName());
                String text = string(node.getText()), desc = string(node.getContentDescription());
                Rect r = new Rect();
                node.getBoundsInScreen(r);
                if (match == null && !r.isEmpty() && CameraLabels.matches(what, id, text, desc)) match = r;
                if (!(id + text + desc).isEmpty() && seenLabels.length() < 6000) {
                    seenLabels.append('\n').append(id.substring(id.lastIndexOf('/') + 1)).append(" | ").append(text)
                            .append(" | ").append(desc).append(" | ").append(r.toShortString());
                }
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        diagnostics = root.getPackageName() + "\nwanted=" + new String[] {"shutter", "flip", "photo", "video"}[what]
                + " found=" + (match == null ? "no" : match.toShortString()) + "\nid | text | label | position" + seenLabels;
        return match;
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
