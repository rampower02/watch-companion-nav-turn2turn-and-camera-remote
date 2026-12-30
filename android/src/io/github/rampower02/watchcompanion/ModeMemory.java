// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import java.util.HashSet;
import java.util.Set;

/**
 * Learns to tell photo from video in any camera app. Each time a mode is chosen from the watch it keeps
 * what is always on screen in that mode; the differences between the two are what identifies them later.
 */
final class ModeMemory {
    Set<String> photo;
    Set<String> video;

    ModeMemory(Set<String> photo, Set<String> video) {
        this.photo = photo;
        this.video = video;
    }

    void learn(String mode, Set<String> screen) {
        boolean isPhoto = mode.equals("photo");
        Set<String> known = isPhoto ? photo : video;
        Set<String> merged = new HashSet<String>(screen);
        if (known != null && !known.isEmpty()) merged.retainAll(known);
        Set<String> other = isPhoto ? video : photo;
        // Nothing left to tell them apart: an earlier lesson was wrong, start again from this one.
        if (other != null && minus(merged, other).isEmpty() && minus(other, merged).isEmpty()) {
            merged = new HashSet<String>(screen);
            other = null;
        }
        photo = isPhoto ? merged : other;
        video = isPhoto ? other : merged;
    }

    /** "photo", "video", or null when it does not know. */
    String detect(Set<String> screen) {
        if (photo == null || video == null) return null;
        Set<String> onlyPhoto = minus(photo, video), onlyVideo = minus(video, photo);
        if (onlyPhoto.isEmpty() && onlyVideo.isEmpty()) return null;
        float p = share(onlyPhoto, screen), v = share(onlyVideo, screen);
        if (onlyPhoto.isEmpty()) p = 1 - v;
        if (onlyVideo.isEmpty()) v = 1 - p;
        return p - v >= 0.5f ? "photo" : v - p >= 0.5f ? "video" : null;
    }

    private static float share(Set<String> wanted, Set<String> screen) {
        if (wanted.isEmpty()) return 0;
        int hits = 0;
        for (String s : wanted) if (screen.contains(s)) hits++;
        return hits / (float) wanted.size();
    }

    private static Set<String> minus(Set<String> a, Set<String> b) {
        Set<String> r = new HashSet<String>(a);
        r.removeAll(b);
        return r;
    }
}
