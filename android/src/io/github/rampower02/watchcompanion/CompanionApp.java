// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
package io.github.rampower02.watchcompanion;

import android.app.Application;

/** The server starts with the process, which Android keeps alive while the two services are on. */
public class CompanionApp extends Application {
    static LocalServer server;

    @Override
    public void onCreate() {
        super.onCreate();
        server = new LocalServer(LocalServer.PORT, new Api(this));
        server.start();
    }
}
