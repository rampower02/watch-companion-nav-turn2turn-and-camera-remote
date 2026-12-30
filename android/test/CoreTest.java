// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import org.json.JSONObject;

/** Tests for the logic that needs no phone. Also writes the sample icon for the watch test. */
public class CoreTest {
    static int checks;

    static void eq(Object got, Object want) {
        checks++;
        if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError("expected <" + want + "> got <" + got + ">");
    }

    static void nav(String t, String x, String s, String dist, String instr, String eta) {
        NavText n = NavText.parse(t, x, s);
        eq(n.distance, dist);
        eq(n.instruction, instr);
        eq(n.eta, eta);
    }

    static java.util.Set<String> set(String... s) {
        return new java.util.HashSet<String>(java.util.Arrays.asList(s));
    }

    static void label(int what, String id, String text, String desc, boolean want) {
        eq(CameraLabels.matches(what, id, text, desc), want);
    }

    static int area(String hex) {
        int a = 0;
        for (int i = 0; i < hex.length(); i += 8)
            a += Integer.parseInt(hex.substring(i + 4, i + 6), 16) * Integer.parseInt(hex.substring(i + 6, i + 8), 16);
        return a;
    }

    static int code(String path, boolean key) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:29899" + path).openConnection();
        if (key) c.setRequestProperty("X-Watch-Key", "bip6");
        return c.getResponseCode();
    }

    public static void main(String[] args) throws Exception {
        nav("200 m", "Svolta a destra in Via Roma", "12 min · 3,4 km · 10:30", "200 m", "Svolta a destra in Via Roma", "12 min · 3,4 km · 10:30");
        nav("200\u00a0m - Svolta a destra", "Arrivo 10:30", null, "200 m", "Svolta a destra", "Arrivo 10:30");
        nav("1,2 km · Via Milano", null, "8 min", "1,2 km", "Via Milano", "8 min");
        nav("500 ft", "Main St", "x", "500 ft", "Main St", "x");
        nav("Ricalcolo in corso...", null, null, "", "Ricalcolo in corso...", "");
        nav("Via 20 Settembre", "50 m", "e", "50 m", "Via 20 Settembre", "e");
        nav("3 min - Svolta", null, "e", "", "3 min - Svolta", "e");
        nav(null, null, null, "", "", "");

        int n = ArrowIcon.SIZE;
        int[] arrow = new int[n * n], disc = new int[n * n], two = new int[n * n];
        int expected = 0;
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            boolean head = y >= 5 && y < 30 && Math.abs(x - 38) <= (y - 5) * 0.7;
            boolean stem = (y >= 30 && y < 40 && x >= 15 && x < 43) || (y >= 30 && y < 56 && x >= 15 && x < 25);
            boolean on = head || stem;
            if (on) expected++;
            arrow[y * n + x] = on ? 0xFFFFFFFF : 0;
            disc[y * n + x] = on ? 0xFFFFFFFF : 0xFF1A73E8;
            two[y * n + x] = on ? 0xFFFFFFFF : (x >= 17 && x < 23 && y >= 6 && y < 30 ? 0xFF606060 : 0);
        }
        eq(area(ArrowIcon.from(arrow).bright), expected);
        eq(ArrowIcon.from(disc).bright, ArrowIcon.from(arrow).bright);
        ArrowIcon t = ArrowIcon.from(two);
        eq(t.bright, ArrowIcon.from(arrow).bright);
        eq(t.dim.length() > 0, true);
        eq(ArrowIcon.from(new int[n * n]).id, "");
        for (int i = 0; i < n * n; i++) if (arrow[i] != 0) arrow[i] = 0xFF202124; // light theme: dark arrow
        eq(area(ArrowIcon.from(arrow).bright), expected);

        NavState s = new NavState();
        NavText a = NavText.parse("200 m", "Via Roma", "10:30");
        s.update(a, t);
        JSONObject o = s.toJson("0", "", "on", "on", 0, true, false);
        eq(o.getBoolean("active"), true);
        eq(o.getString("icon"), t.bright);
        String v = String.valueOf(o.getLong("v"));
        eq(s.toJson(v, t.id, "on", "on", 0, true, false).has("same"), true);
        s.update(NavText.parse("150 m", "Via Roma", "10:30"), t);
        o = s.toJson(v, t.id, "on", "on", 0, true, false);
        eq(o.getString("dist"), "150 m");
        eq(o.has("icon"), false);
        eq(o.getInt("limit"), 0);
        eq(s.toJson(String.valueOf(o.getLong("v")), t.id, "on", "on", 50, true, false).getInt("limit"), 50);
        s.clear();
        eq(s.toJson(v, t.id, "on", "on", 0, true, false).getBoolean("active"), false);
        eq(s.toJson("0", "", "off", "on", 0, true, false).getString("access"), "off");
        s.unreadable();
        eq(s.toJson("0", "", "on", "on", 0, true, false).getBoolean("unread"), true);
        s.update(a, t);
        eq(s.toJson("0", "", "on", "on", 0, true, false).has("unread"), false);

        eq(CameraLabels.recording("Stop recording"), true);
        eq(CameraLabels.recording("Avvia registrazione"), false);
        eq(CameraLabels.recording("Shutter"), null);

        // Mode memory: unlabelled controls, some of them changing on their own.
        ModeMemory m = new ModeMemory(null, null);
        eq(m.detect(set("a", "p1", "x")), null);
        m.learn("photo", set("a", "p1", "p2", "x"));
        eq(m.detect(set("a", "p1", "p2")), null);
        m.learn("video", set("a", "v1", "x"));
        eq(m.detect(set("a", "p1", "p2", "z")), "photo");
        eq(m.detect(set("a", "v1", "z")), "video");
        m.learn("photo", set("a", "p1", "p2", "y")); // "x" was not part of the mode
        eq(m.detect(set("a", "v1", "y")), "video");
        eq(m.detect(set("q")), null);
        m = new ModeMemory(set("a", "p"), set("a", "p")); // wrong lesson: recovers
        eq(m.detect(set("a", "p")), null);
        m.learn("video", set("a", "v"));
        m.learn("photo", set("a", "p"));
        eq(m.detect(set("a", "v")), "video");
        m = new ModeMemory(set("a", "p"), set("a")); // only one side has something special
        eq(m.detect(set("a", "p")), "photo");
        eq(m.detect(set("a")), "video");

        eq(SpeedLimit.parse("", "", "Speed limit 50 km/h"), 50);
        eq(SpeedLimit.parse("", "", "Velocità attuale 63, limite di velocità 50"), 50);
        eq(SpeedLimit.parse("", "", "Limite di velocità: 130 km/h"), 130);
        eq(SpeedLimit.parse("com.google.android.apps.maps:id/speed_limit_value", "70", ""), 70);
        eq(SpeedLimit.parse("", "", "Current speed 63 km/h"), 0);
        eq(SpeedLimit.parse("", "50", ""), 0);
        eq(VoiceButton.matches("", "", "Voice search"), true);
        eq(VoiceButton.matches("", "", "Ricerca vocale"), true);
        eq(VoiceButton.matches("com.google.android.apps.maps:id/search_omnibox_mic", "", ""), true);
        eq(VoiceButton.matches("", "", "Mute voice guidance"), false);
        eq(VoiceButton.matches("x:id/dynamic_icon", "", "Restaurants"), false);
        eq(MapsListener.isExit("Esci dalla navigazione"), true);
        eq(MapsListener.isExit("Exit navigation"), true);
        eq(MapsListener.isExit("Mute"), false);

        eq(CameraLabels.isCamera("com.oplus.camera"), true);
        eq(CameraLabels.isCamera("com.whatsapp"), false);
        label(CameraLabels.SHUTTER, "com.oplus.camera:id/shutter_button", "", "", true);
        label(CameraLabels.SHUTTER, "x:id/shutter_speed", "", "", false);
        label(CameraLabels.SHUTTER, "", "", "Otturatore", true);
        label(CameraLabels.SHUTTER, "", "", "Stop recording", true);
        label(CameraLabels.SHUTTER, "", "", "Galleria", false);
        label(CameraLabels.FLIP, "x:id/switch_camera_button", "", "", true);
        label(CameraLabels.FLIP, "", "", "Passa alla fotocamera anteriore", true);
        label(CameraLabels.FLIP, "", "", "Shutter", false);
        label(CameraLabels.VIDEO, "", "VIDEO", "", true);
        label(CameraLabels.VIDEO, "", "Slow-motion video", "", false);
        label(CameraLabels.PHOTO, "", "Foto", "", true);
        label(CameraLabels.PHOTO, "", "", "Take photo", false);

        LocalServer server = new LocalServer(29899, new LocalServer.Handler() {
            @Override
            public LocalServer.Response handle(String p, Map<String, String> q, boolean auth) {
                if (p.equals("/boom")) throw new IllegalStateException();
                return new LocalServer.Response(auth && "a b".equals(q.get("k")) ? 200 : 403, "text/plain", new byte[0]);
            }
        });
        server.start();
        for (int i = 0; i < 50 && !server.listening; i++) Thread.sleep(20);
        eq(code("/x?k=a%20b", true), 200);
        eq(code("/x?k=a%20b", false), 403);
        eq(code("/boom", true), 500);

        System.out.println("OK " + checks + " checks");
        if (args.length > 0) java.nio.file.Files.write(java.nio.file.Paths.get(args[0]),
                new JSONObject().put("icon", t.bright).put("dim", t.dim).put("iconId", t.id).toString().getBytes("UTF-8"));
        System.exit(0); // the server threads stay alive
    }
}
