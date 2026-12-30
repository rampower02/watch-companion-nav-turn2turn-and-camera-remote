// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Map;
import org.json.JSONObject;

class Api implements LocalServer.Handler {
    private final Context context;

    Api(Context context) {
        this.context = context;
    }

    @Override
    public LocalServer.Response handle(String path, Map<String, String> query, boolean authorized) throws Exception {
        // Watch packages, downloaded by Zepp without special headers.
        if (path.equals("/nav.zip") || path.equals("/camera.zip")) {
            return new LocalServer.Response(200, "application/zip", asset(path.substring(1)));
        }
        if (!authorized) return new LocalServer.Response(403, "text/plain", new byte[0]);
        if (path.equals("/nav")) {
            int limit = MapsListener.canStop() ? ShutterService.speedLimit() : 0;
            return json(NavState.INSTANCE.toJson(query.get("v"), query.get("icon"), MapsListener.access(context),
                    MapsListener.mapsAllowed(context), limit, MapsListener.canStop(), ShutterService.mapsOnScreen()));
        }
        if (path.equals("/stop")) return reply(new ShutterService.Reply(MapsListener.stop(context), null, null));
        if (path.equals("/maps")) {
            return reply(new ShutterService.Reply(ShutterService.openMaps("1".equals(query.get("voice"))), null, null));
        }
        if (path.equals("/state")) return reply(ShutterService.state());
        if (path.equals("/shoot")) return reply(ShutterService.shoot());
        if (path.equals("/open")) return reply(ShutterService.openCamera());
        if (path.equals("/flip")) return reply(ShutterService.flip());
        if (path.equals("/mode")) return reply(ShutterService.mode("video".equals(query.get("to"))));
        return new LocalServer.Response(404, "text/plain", new byte[0]);
    }

    private static LocalServer.Response reply(ShutterService.Reply r) throws Exception {
        JSONObject o = new JSONObject();
        if (r.error == null) o.put("ok", true);
        else o.put("err", r.error);
        if (r.mode != null) o.put("mode", r.mode);
        if (r.recording != null) o.put("recording", r.recording.booleanValue());
        return json(o);
    }

    private static LocalServer.Response json(JSONObject o) throws Exception {
        return new LocalServer.Response(200, "application/json", o.toString().getBytes("UTF-8"));
    }

    private byte[] asset(String name) throws Exception {
        try (InputStream in = context.getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }
}
