package com.xiuming.xoptionsguard.fabric;

import com.xiuming.xoptionsguard.Guard;
import com.xiuming.xoptionsguard.OgClient;
import com.xiuming.xcore.fabric.XCoreConfigScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class OptionsGuardFabric implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        try {
            OgClient.installScreenFactory((store, parent) -> new XCoreConfigScreen(store, parent, OgClient.TITLE_KEY));
            OgClient.init(FabricLoader.getInstance().getGameDir(), "fabric");
        } catch (Throwable t) {
            Guard.LOG.error("[XOptionsGuard] fabric startup failed", t);
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> OgClient.onClientTick(client));
    }
}
