// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Maps notification texts, whose format changes between versions:
 * "200 m - Turn right" in one field, or distance in the title and instruction in the text.
 */
final class NavText {
    private static final String DIST = "\\d+(?:[.,]\\d+)?[\\s\\u00a0\\u202f]*(?:km|m|mi|ft|yd|piedi|miglia|iarde)\\b\\.?";
    private static final Pattern ONLY_DIST = Pattern.compile("^\\s*(" + DIST + ")\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIST_THEN_TEXT =
            Pattern.compile("^\\s*(" + DIST + ")\\s*[-\\u2013\\u2014\\u00b7\\u2022:]\\s*(.+)$",
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern CLOCK = Pattern.compile("\\b\\d{1,2}[:.]\\d{2}\\b");

    final String distance;
    final String instruction;
    final String eta;

    NavText(String distance, String instruction, String eta) {
        this.distance = distance;
        this.instruction = instruction;
        this.eta = eta;
    }

    static NavText parse(CharSequence title, CharSequence text, CharSequence subText) {
        String t = clean(title), x = clean(text), eta = clean(subText);
        // Without a subtitle, the arrival time can be in the text ("Arrive 10:30").
        if (eta.isEmpty() && CLOCK.matcher(x).find()) {
            eta = x;
            x = "";
        }
        Matcher m = ONLY_DIST.matcher(t);
        if (m.matches()) return new NavText(m.group(1), x, eta);
        m = DIST_THEN_TEXT.matcher(t);
        if (m.matches()) return new NavText(m.group(1), join(m.group(2), x), eta);
        m = DIST_THEN_TEXT.matcher(x);
        if (m.matches()) return new NavText(m.group(1), join(t, m.group(2)), eta);
        m = ONLY_DIST.matcher(x);
        if (m.matches()) return new NavText(m.group(1), t, eta);
        return new NavText("", join(t, x), eta);
    }

    boolean isEmpty() {
        return distance.isEmpty() && instruction.isEmpty();
    }

    private static String join(String a, String b) {
        if (a.isEmpty()) return b;
        return b.isEmpty() || a.equals(b) ? a : a + "\n" + b;
    }

    private static String clean(CharSequence s) {
        return s == null ? "" : s.toString().replaceAll("[\\u200e\\u200f\\u202a-\\u202e]", "")
                .replaceAll("[ \\u00a0\\u202f]+", " ").trim();
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof NavText)) return false;
        NavText n = (NavText) o;
        return distance.equals(n.distance) && instruction.equals(n.instruction) && eta.equals(n.eta);
    }

    @Override
    public int hashCode() {
        return (distance + "|" + instruction + "|" + eta).hashCode();
    }
}
