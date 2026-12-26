package it.bip6.companion;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.RemoteViews;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

/** Reads only the Google Maps navigation notification; ignores all others. */
public class MapsListener extends NotificationListenerService {
    private static final String MAPS = "com.google.android.apps.maps";

    static volatile boolean connected;
    /** Last notification read, to find out what is wrong if Google changes the format. */
    static volatile String diagnostics = "No navigation notification received yet.";

    private String navKey;

    /** "off", "wait" or "on". If Android has not started the service, asks it to. */
    static String access(Context c) {
        if (connected) return "on";
        String enabled = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        if (enabled == null || !enabled.contains(c.getPackageName() + "/")) return "off";
        requestRebind(new ComponentName(c, MapsListener.class));
        return "wait";
    }

    @Override
    public void onListenerConnected() {
        connected = true;
        StatusBarNotification[] all = getActiveNotifications();
        if (all != null) for (StatusBarNotification s : all) onNotificationPosted(s);
    }

    @Override
    public void onListenerDisconnected() {
        connected = false;
        navKey = null;
        NavState.INSTANCE.clear();
    }

    @Override
    public void onDestroy() {
        connected = false;
        super.onDestroy();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn != null && sbn.getKey().equals(navKey)) {
            navKey = null;
            NavState.INSTANCE.clear();
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !MAPS.equals(sbn.getPackageName()) || !sbn.isOngoing()) return;
        Notification n = sbn.getNotification();
        Bundle e = n.extras;
        CharSequence title = e.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = e.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence sub = e.getCharSequence(Notification.EXTRA_SUB_TEXT);
        Drawable arrow = null;
        Icon large = n.getLargeIcon();
        if (large != null) arrow = large.loadDrawable(this);

        // Maps versions with a custom notification: the data is only in the layout.
        Map<String, CharSequence> views = new HashMap<String, CharSequence>();
        if ((title == null && text == null) || arrow == null) {
            Drawable found = readCustomLayout(n, views);
            if (arrow == null) arrow = found;
            if (title == null && text == null) {
                title = first(views, "nav_title", "title", "lockscreen_directions");
                text = first(views, "nav_description", "text", "lockscreen_eta");
                sub = first(views, "nav_time", "header_text");
            }
        }

        NavText nav = NavText.parse(title, text, sub);
        boolean isNav = Notification.CATEGORY_NAVIGATION.equals(n.category)
                || !nav.distance.isEmpty() || sbn.getKey().equals(navKey);
        diagnostics = "category=" + n.category + "\nchannel=" + n.getChannelId() + "\ntitle=" + title + "\ntext=" + text
                + "\nsubtitle=" + sub + "\nicon=" + (arrow != null) + "\nlayout=" + views.keySet()
                + "\nextras=" + e.keySet() + "\n=> distance=[" + nav.distance + "] instruction=[" + nav.instruction
                + "] arrival=[" + nav.eta + "] navigation=" + isNav;
        if (!isNav) return;
        navKey = sbn.getKey();
        if (nav.isEmpty()) {
            NavState.INSTANCE.unreadable();
            return;
        }
        NavState.INSTANCE.update(nav, arrow == null ? ArrowIcon.EMPTY : rasterize(arrow));
    }

    private static CharSequence first(Map<String, CharSequence> views, String... names) {
        for (String name : names) if (views.containsKey(name)) return views.get(name);
        return null;
    }

    private Drawable readCustomLayout(Notification n, Map<String, CharSequence> out) {
        RemoteViews rv = n.bigContentView != null ? n.bigContentView : n.contentView;
        if (rv == null) return null;
        try {
            Context maps = createPackageContext(MAPS, Context.CONTEXT_RESTRICTED);
            Drawable[] arrow = new Drawable[1];
            collect(maps, rv.apply(maps, null), out, arrow);
            return arrow[0];
        } catch (Exception ex) {
            return null; // Unreadable layout: the standard fields remain.
        }
    }

    private static void collect(Context maps, View v, Map<String, CharSequence> out, Drawable[] arrow) {
        String name = "";
        try {
            if (v.getId() > 0) name = maps.getResources().getResourceEntryName(v.getId());
        } catch (RuntimeException ignored) {
            // Id without a name.
        }
        if (v instanceof TextView && ((TextView) v).getText().length() > 0) out.put(name, ((TextView) v).getText());
        if (v instanceof ImageView && (name.equals("nav_notification_icon") || name.equals("right_icon")
                || name.equals("lockscreen_notification_icon"))) {
            Drawable d = ((ImageView) v).getDrawable();
            if (d != null) arrow[0] = d;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(maps, g.getChildAt(i), out, arrow);
        }
    }

    private static ArrowIcon rasterize(Drawable d) {
        int size = ArrowIcon.SIZE;
        int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
        float scale = Math.min(size / (float) w, size / (float) h);
        int dw = Math.round(w * scale), dh = Math.round(h * scale);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        d.setBounds((size - dw) / 2, (size - dh) / 2, (size + dw) / 2, (size + dh) / 2);
        d.draw(new Canvas(b));
        int[] px = new int[size * size];
        b.getPixels(px, 0, size, 0, 0, size, size);
        b.recycle();
        return ArrowIcon.from(px);
    }
}
