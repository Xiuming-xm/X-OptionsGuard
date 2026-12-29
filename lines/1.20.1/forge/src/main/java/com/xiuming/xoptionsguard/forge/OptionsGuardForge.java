package com.xiuming.xoptionsguard.forge;

import com.xiuming.xoptionsguard.Guard;
import com.xiuming.xoptionsguard.OgClient;
import com.xiuming.xcore.forge.XCoreConfigScreen;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod("xoptionsguard")
public final class OptionsGuardForge {

    public OptionsGuardForge() {
        if (!isClient()) return;
        try {
            OgClient.installScreenFactory((store, parent) -> new XCoreConfigScreen(store, parent, OgClient.TITLE_KEY));
            OgClient.init(FMLPaths.GAMEDIR.get(), "forge");
            ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> OgClient.configScreen(parent)));
        } catch (Throwable t) {
            Guard.LOG.error("[XOptionsGuard] forge startup failed", t);
        }
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) OgClient.onClientTick(Minecraft.getInstance());
        });
    }

    private static boolean isClient() {
        try {
            return "CLIENT".equals(String.valueOf(FMLEnvironment.class.getField("dist").get(null)));
        } catch (ReflectiveOperationException absent) {
            return false;
        }
    }
}
