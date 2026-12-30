// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recognises the speed limit sign on the Maps screen, never the current speed. */
final class SpeedLimit {
    private static final String NAME = "(?:speed limit|limite di velocit[àa]|limite)";
    private static final Pattern AFTER = Pattern.compile(NAME + "\\D{0,20}(\\d{1,3})\\b");
    private static final Pattern BEFORE = Pattern.compile("\\b(\\d{1,3})\\D{0,12}speed limit");
    private static final Pattern NUMBER = Pattern.compile("^\\D{0,3}(\\d{1,3})\\D{0,6}$");

    private SpeedLimit() {}

    /** Returns 0 when this element is not a speed limit. */
    static int parse(String viewId, String text, String description) {
        for (String s : new String[] {description, text}) {
            String l = s.toLowerCase(Locale.ROOT);
            Matcher m = AFTER.matcher(l);
            if (m.find()) return valid(m.group(1));
            m = BEFORE.matcher(l);
            if (m.find()) return valid(m.group(1));
        }
        String id = viewId.substring(viewId.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        if (id.contains("speed_limit") || id.contains("speedlimit")) {
            Matcher m = NUMBER.matcher(text.trim());
            if (m.find()) return valid(m.group(1));
        }
        return 0;
    }

    private static int valid(String number) {
        int n = Integer.parseInt(number);
        return n >= 5 && n <= 150 && n % 5 == 0 ? n : 0;
    }

    /** Whether an element is worth listing in the diagnostics (nothing else from Maps is recorded). */
    static boolean related(String viewId, String text, String description) {
        String all = (viewId.substring(viewId.lastIndexOf('/') + 1) + " " + text + " " + description).toLowerCase(Locale.ROOT);
        return all.contains("speed") || all.contains("veloc") || all.contains("limit") || all.contains("km/h")
                || text.trim().matches("\\d{1,3}") || description.trim().matches("\\d{1,3}");
    }
}
