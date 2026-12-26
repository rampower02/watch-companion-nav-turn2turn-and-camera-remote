package it.bip6.companion;

import org.json.JSONException;
import org.json.JSONObject;

/** Latest direction received. The version only changes when there is something new to show. */
class NavState {
    static final NavState INSTANCE = new NavState();

    // Starts from the clock, so after a restart the watch cannot mix up old and new versions.
    private long version = System.currentTimeMillis();
    private boolean active;
    private boolean access;
    private NavText nav = new NavText("", "", "");
    private ArrowIcon icon = ArrowIcon.EMPTY;

    synchronized void update(NavText newNav, ArrowIcon newIcon) {
        if (active && nav.equals(newNav) && icon.id.equals(newIcon.id)) return;
        active = true;
        nav = newNav;
        icon = newIcon;
        version++;
    }

    synchronized void clear() {
        if (!active) return;
        active = false;
        version++;
    }

    synchronized JSONObject toJson(String knownVersion, String knownIcon, boolean hasAccess) throws JSONException {
        if (access != hasAccess) {
            access = hasAccess;
            version++;
        }
        JSONObject o = new JSONObject();
        o.put("v", version);
        if (String.valueOf(version).equals(knownVersion)) return o.put("same", 1);
        o.put("access", access);
        o.put("active", active);
        if (!active) return o;
        o.put("dist", nav.distance).put("text", nav.instruction).put("eta", nav.eta).put("iconId", icon.id);
        if (!icon.id.equals(knownIcon)) o.put("icon", icon.bright).put("dim", icon.dim);
        return o;
    }
}
