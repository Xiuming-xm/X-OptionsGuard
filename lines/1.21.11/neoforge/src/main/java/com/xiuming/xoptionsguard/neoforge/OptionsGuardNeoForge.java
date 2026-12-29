package com.xiuming.xoptionsguard.neoforge;

import com.xiuming.xoptionsguard.Guard;
import com.xiuming.xoptionsguard.OgClient;
import com.xiuming.xcore.neoforge.XCoreConfigScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod("xoptionsguard")
public final class OptionsGuardNeoForge {

    public OptionsGuardNeoForge(IEventBus modBus, ModContainer modContainer) {
        if (!isClient()) return;
        try {
            OgClient.installScreenFactory((store, parent) -> new XCoreConfigScreen(store, parent, OgClient.TITLE_KEY));
            OgClient.init(FMLPaths.GAMEDIR.get(), "neoforge");

            modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                    (container, parent) -> OgClient.configScreen(parent));
        } catch (Throwable t) {
            Guard.LOG.error("[XOptionsGuard] neoforge startup failed", t);
        }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> OgClient.onClientTick(Minecraft.getInstance()));
    }

    private static boolean isClient() {
        try {

            Class<?> env = Class.forName("net.neoforged.fml.loading.FMLEnvironment");
            try {
                return "CLIENT".equals(String.valueOf(env.getMethod("getDist").invoke(null)));
            } catch (NoSuchMethodException older) {
                return "CLIENT".equals(String.valueOf(env.getField("dist").get(null)));
            }
        } catch (ReflectiveOperationException absent) {
            return false;
        }
    }
}
