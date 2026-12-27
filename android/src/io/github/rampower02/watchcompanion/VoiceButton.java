// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import java.util.Locale;

/** Recognises the microphone of the Maps search bar, in English and Italian. */
final class VoiceButton {
    private VoiceButton() {}

    static boolean matches(String viewId, String text, String description) {
        String id = viewId.substring(viewId.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        String all = (text + "\n" + description).toLowerCase(Locale.ROOT);
        // Spoken directions on/off is a different button.
        if (id.contains("guidance") || id.contains("mute") || all.contains("guidance") || all.contains("indicazioni vocali")) {
            return false;
        }
        for (String label : new String[] {"voice search", "search by voice", "voice input", "ricerca vocale",
                "cerca con la voce", "input vocale", "microphone", "microfono"}) {
            if (all.contains(label)) return true;
        }
        return id.contains("voice_search") || id.contains("search_voice") || id.contains("omnibox_voice")
                || id.matches("(.*_)?mic(_.*)?");
    }
}
