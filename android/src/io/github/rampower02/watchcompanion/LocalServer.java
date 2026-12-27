// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Tiny HTTP server reachable only from the phone itself (127.0.0.1). */
class LocalServer extends Thread {
    static final int PORT = 29871;

    static class Response {
        final int status;
        final String type;
        final byte[] body;

        Response(int status, String type, byte[] body) {
            this.status = status;
            this.type = type;
            this.body = body;
        }
    }

    interface Handler {
        /** authorized: the request has the header that a web page cannot send. */
        Response handle(String path, Map<String, String> query, boolean authorized) throws Exception;
    }

    private final int port;
    private final Handler handler;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    volatile String error;
    volatile boolean listening;

    LocalServer(int port, Handler handler) {
        super("bip6-http");
        setDaemon(true);
        this.port = port;
        this.handler = handler;
    }

    @Override
    public void run() {
        while (true) {
            try (ServerSocket socket = new ServerSocket()) {
                socket.setReuseAddress(true);
                socket.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), port));
                listening = true;
                error = null;
                while (true) {
                    final Socket client = socket.accept();
                    pool.execute(new Runnable() {
                        @Override
                        public void run() {
                            serve(client);
                        }
                    });
                }
            } catch (IOException e) {
                listening = false;
                error = e.getMessage();
            }
            try {
                Thread.sleep(2000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void serve(Socket client) {
        try (Socket c = client) {
            c.setSoTimeout(5000);
            BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), "ISO-8859-1"));
            String request = in.readLine();
            if (request == null) return;
            boolean authorized = false;
            String line;
            while ((line = in.readLine()) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase("X-Watch-Key")
                        && line.substring(colon + 1).trim().equals("bip6")) {
                    authorized = true;
                }
            }
            String[] parts = request.split(" ");
            Response r;
            if (parts.length < 2 || !parts[0].equals("GET")) {
                r = new Response(405, "text/plain", new byte[0]);
            } else {
                String[] target = parts[1].split("\\?", 2);
                try {
                    r = handler.handle(target[0], parseQuery(target.length > 1 ? target[1] : ""), authorized);
                } catch (Exception e) {
                    r = new Response(500, "text/plain", String.valueOf(e).getBytes("UTF-8"));
                }
            }
            OutputStream out = c.getOutputStream();
            out.write(("HTTP/1.1 " + r.status + " " + (r.status == 200 ? "OK" : "Error") + "\r\nContent-Type: " + r.type
                    + "\r\nContent-Length: " + r.body.length + "\r\nConnection: close\r\n\r\n").getBytes("ISO-8859-1"));
            out.write(r.body);
            out.flush();
        } catch (IOException ignored) {
            // The client is gone: nobody to answer.
        }
    }

    static Map<String, String> parseQuery(String query) throws IOException {
        Map<String, String> map = new HashMap<String, String>();
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) map.put(pair.substring(0, eq), URLDecoder.decode(pair.substring(eq + 1), "UTF-8"));
        }
        return map;
    }
}
