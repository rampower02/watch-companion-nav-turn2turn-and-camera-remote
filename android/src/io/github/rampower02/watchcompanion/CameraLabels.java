// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import java.util.Locale;

/** Recognises camera buttons from their view id or their label, in English and Italian. */
final class CameraLabels {
    static final int SHUTTER = 0, FLIP = 1, PHOTO = 2, VIDEO = 3;

    private CameraLabels() {}

    static boolean isCamera(String pkg) {
        String p = pkg.toLowerCase(Locale.ROOT);
        return p.contains("camera") || p.contains("gcam");
    }

    /** text: visible text, description: accessibility label. */
    static boolean matches(int what, String viewId, String text, String description) {
        String id = viewId.substring(viewId.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        String t = text.toLowerCase(Locale.ROOT).trim();
        String d = description.toLowerCase(Locale.ROOT).trim();
        switch (what) {
            case SHUTTER:
                if (id.contains("shutter")) return !hasAny(id, "speed", "sound", "container", "layout", "setting");
                return isAny(d, "shutter", "scatta", "otturatore", "record", "registra", "stop")
                        || startsWithAny(d, "shutter button", "take photo", "take picture", "take a photo", "scatta foto",
                        "scatta una foto", "pulsante di scatto", "pulsante otturatore", "start recording", "stop recording",
                        "start video", "stop video", "record video", "avvia registrazione", "interrompi registrazione",
                        "arresta registrazione", "termina registrazione", "registra video");
            case FLIP:
                if (hasAny(id, "switch_camera", "camera_switch", "switchcamera", "cameraswitch", "flip_camera", "camera_flip",
                        "switch_facing", "facing_switch")) return !hasAny(id, "container", "layout", "setting");
                return startsWithAny(d, "switch camera", "flip camera", "switch to front", "switch to rear", "switch to back",
                        "switch between front", "front camera", "rear camera", "cambia fotocamera", "cambia videocamera",
                        "passa alla fotocamera", "inverti fotocamera", "ruota fotocamera", "fotocamera anteriore",
                        "fotocamera posteriore", "attiva/disattiva fotocamera");
            case PHOTO:
                return isMode(t, "photo", "foto") || isMode(d, "photo", "foto");
            case VIDEO:
                return isMode(t, "video", "video") || isMode(d, "video", "video");
            default:
                return false;
        }
    }

    /** Whether the shutter label says a recording is running; null when it does not say. */
    static Boolean recording(String description) {
        String d = description.toLowerCase(Locale.ROOT).trim();
        if (startsWithAny(d, "stop", "interrompi", "arresta", "termina")) return true;
        if (hasAny(d, "record", "registra")) return false;
        return null;
    }

    private static boolean isMode(String s, String english, String italian) {
        for (String w : new String[] {english, italian}) {
            if (s.equals(w) || s.equals(w + " mode") || s.equals("modalità " + w)) return true;
        }
        return false;
    }

    private static boolean isAny(String s, String... options) {
        for (String o : options) if (s.equals(o)) return true;
        return false;
    }

    private static boolean startsWithAny(String s, String... options) {
        for (String o : options) if (s.startsWith(o)) return true;
        return false;
    }

    private static boolean hasAny(String s, String... options) {
        for (String o : options) if (s.contains(o)) return true;
        return false;
    }
}
