package io.github.profetgit.harvestsweep.client;

import io.github.profetgit.harvestsweep.net.ConfigPayload;

/** The server's config as this client last received it; null on a server without the mod or before the join packet. */
public final class Synced {
    private static volatile ConfigPayload config;

    private Synced() {
    }

    public static ConfigPayload get() {
        return config;
    }

    static void set(ConfigPayload c) {
        config = c;
    }

    static void clear() {
        config = null;
    }
}
