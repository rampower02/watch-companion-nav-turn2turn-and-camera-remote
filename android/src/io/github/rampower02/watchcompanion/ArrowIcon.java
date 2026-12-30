// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

/**
 * Reduces the Maps arrow to two levels (bright and dim) and encodes it as
 * hex "xxyywwhh" rectangles: light to send and simple to draw on the watch.
 */
final class ArrowIcon {
    static final int SIZE = 60;
    static final ArrowIcon EMPTY = new ArrowIcon("", "");

    final String bright;
    final String dim;
    final String id;

    private ArrowIcon(String bright, String dim) {
        this.bright = bright;
        this.dim = dim;
        this.id = bright.isEmpty() && dim.isEmpty()
                ? "" : Integer.toHexString((bright + "/" + dim).hashCode());
    }

    /** argb: SIZE*SIZE pixels. */
    static ArrowIcon from(int[] argb) {
        int n = SIZE * SIZE, opaque = 0, min = 255, max = 0;
        int[] lum = new int[n];
        for (int i = 0; i < n; i++) {
            int p = argb[i];
            if ((p >>> 24) < 128) {
                lum[i] = -1;
                continue;
            }
            lum[i] = (((p >> 16) & 255) * 299 + ((p >> 8) & 255) * 587 + (p & 255) * 114) / 1000;
            opaque++;
            min = Math.min(min, lum[i]);
            max = Math.max(max, lum[i]);
        }
        if (opaque == 0) return EMPTY;

        boolean contrast = max - min > 60;
        int mid = (min + max) / 2;
        int[] level = new int[n];
        if (contrast && opaque > n * 6 / 10) {
            // Arrow on a solid background: the background is the most common colour.
            int light = 0;
            for (int l : lum) if (l > mid) light++;
            boolean arrowIsLight = light * 2 < opaque;
            for (int i = 0; i < n; i++) level[i] = lum[i] >= 0 && (lum[i] > mid) == arrowIsLight ? 2 : 0;
        } else {
            // Arrow on transparent: side roads are darker.
            for (int i = 0; i < n; i++) level[i] = lum[i] < 0 ? 0 : (!contrast || lum[i] > mid ? 2 : 1);
        }
        return new ArrowIcon(encode(level, 2), encode(level, 1));
    }

    private static String encode(int[] level, int wanted) {
        StringBuilder out = new StringBuilder();
        boolean[] done = new boolean[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (!free(level, done, x, y, wanted)) continue;
                int w = 1;
                while (x + w < SIZE && free(level, done, x + w, y, wanted)) w++;
                int h = 1;
                while (y + h < SIZE && sameRun(level, done, x, y + h, w, wanted)) h++;
                for (int dy = 0; dy < h; dy++)
                    for (int dx = 0; dx < w; dx++) done[(y + dy) * SIZE + x + dx] = true;
                out.append(hex(x)).append(hex(y)).append(hex(w)).append(hex(h));
            }
        }
        return out.toString();
    }

    private static boolean free(int[] level, boolean[] done, int x, int y, int wanted) {
        int i = y * SIZE + x;
        return level[i] == wanted && !done[i];
    }

    private static boolean sameRun(int[] level, boolean[] done, int x, int y, int w, int wanted) {
        for (int i = 0; i < w; i++) if (!free(level, done, x + i, y, wanted)) return false;
        return true;
    }

    private static String hex(int v) {
        String s = Integer.toHexString(v);
        return s.length() < 2 ? "0" + s : s;
    }
}
