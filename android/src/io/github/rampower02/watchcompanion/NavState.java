// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import org.json.JSONException;
import org.json.JSONObject;

/** Latest direction received. The version only changes when there is something new to show. */
class NavState {
    static final NavState INSTANCE = new NavState();

    // Starts from the clock, so after a restart the watch cannot mix up old and new versions.
    private long version = System.currentTimeMillis();
    private boolean active;
    private boolean unread;
    private String access = "";
    private String maps = "";
    private int limit;
    private boolean canStop;
    private boolean mapsOnScreen;
    private NavText nav = new NavText("", "", "");
    private ArrowIcon icon = ArrowIcon.EMPTY;

    synchronized void update(NavText newNav, ArrowIcon newIcon) {
        if (active && !unread && nav.equals(newNav) && icon.id.equals(newIcon.id)) return;
        active = true;
        unread = false;
        nav = newNav;
        icon = newIcon;
        version++;
    }

    synchronized void clear() {
        if (!active && !unread) return;
        active = false;
        unread = false;
        version++;
    }

    /** Maps is navigating but its notification could not be understood. */
    synchronized void unreadable() {
        if (unread) return;
        active = false;
        unread = true;
        version++;
    }

    /** currentAccess: "off", "wait" (allowed but not started yet) or "on". */
    synchronized JSONObject toJson(String knownVersion, String knownIcon, String currentAccess,
            String mapsAllowed, int speedLimit, boolean stoppable, boolean onScreen) throws JSONException {
        if (!access.equals(currentAccess) || !maps.equals(mapsAllowed) || limit != speedLimit || canStop != stoppable
                || mapsOnScreen != onScreen) {
            access = currentAccess;
            maps = mapsAllowed;
            limit = speedLimit;
            canStop = stoppable;
            mapsOnScreen = onScreen;
            version++;
        }
        JSONObject o = new JSONObject();
        o.put("v", version);
        if (String.valueOf(version).equals(knownVersion)) return o.put("same", 1);
        o.put("access", access).put("maps", maps).put("front", mapsOnScreen);
        o.put("active", active);
        if (unread) o.put("unread", true);
        if (!active) return o;
        o.put("dist", nav.distance).put("text", nav.instruction).put("eta", nav.eta).put("iconId", icon.id);
        o.put("limit", limit).put("stop", canStop);
        if (!icon.id.equals(knownIcon)) o.put("icon", icon.bright).put("dim", icon.dim);
        return o;
    }
}
