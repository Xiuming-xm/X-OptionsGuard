package com.xiuming.xoptionsguard;

import com.xiuming.xcore.client.ConfigScreenBase;
import com.xiuming.xcore.client.KeyBinds;
import com.xiuming.xcore.config.ConfigStore;
import com.xiuming.xcore.config.KeybindSettings;
import com.xiuming.xcore.keybind.KeyBindSpec;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

public final class OgClient {

    public static final String TITLE_KEY = "xoptionsguard.config.title";
    public static final String OPEN_KEYBIND = OgSchema.OPEN_KEYBIND_ID;

    public interface ScreenFactory {
        Screen create(ConfigStore store, Screen parent);
    }

    private static ScreenFactory screenFactory;
    private static KeyBinds keyBinds;
    private static boolean ready;

    private OgClient() {}

    public static synchronized void init(Path gameDir, String loader) {
        if (ready) return;
        try {
            Guard.init(gameDir);
            ConfigStore store = GuardConfig.store();
            if (store != null) buildKeyBinds(store);
            ready = true;
            Guard.LOG.info("[XOptionsGuard] client ready (loader={}, config={}, keys={})",
                    loader, store != null ? GuardConfig.storeFile(gameDir) : "defaults", keyBinds != null);
            OgSelfTest.onInit(loader);
        } catch (Throwable t) {
            Guard.LOG.error("[XOptionsGuard] client init failed", t);
        }
    }

    public static void installScreenFactory(ScreenFactory factory) {
        screenFactory = factory;
    }

    public static Screen configScreen(Screen parent) {
        ConfigStore store = GuardConfig.store();
        if (store == null || screenFactory == null) return parent;
        try {
            Screen screen = screenFactory.create(store, parent);
            return screen != null ? screen : parent;
        } catch (Throwable t) {
            Guard.LOG.warn("[XOptionsGuard] could not create the config screen: {}", t.toString());
            return parent;
        }
    }

    public static boolean hasConfigScreen() {
        return screenFactory != null && GuardConfig.available();
    }

    public static boolean hasKeyBinds() {
        return keyBinds != null;
    }

    public static void openConfigScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !hasConfigScreen()) return;
        Screen current = mc.screen;
        if (current instanceof ConfigScreenBase) return;
        if (mc.player == null && !(current instanceof TitleScreen)) return;
        if (current != null && current.getFocused() instanceof EditBox) return;
        mc.setScreen(configScreen(current));
    }

    private static void buildKeyBinds(ConfigStore store) {
        KeyBinds binds = new KeyBinds();
        binds.setChordProvider(id -> store.get(id).asString());
        binds.setSettingsProvider(id -> KeybindSettings.defaults()
                .withContext(KeybindSettings.Context.ANY)
                .withAllowExtraKeys(true)
                .withOrderSensitive(false));
        binds.register(KeyBindSpec.of(OPEN_KEYBIND, "xoptionsguard.config.key.category",
                "xoptionsguard.config.open.keybind.label", OgSchema.OPEN_KEYBIND_DEFAULT), OgClient::openConfigScreen);
        keyBinds = binds;
    }

    public static void onClientTick(Minecraft mc) {
        if (mc == null) return;
        try {
            ClientGuard.onClientTick();
        } catch (Throwable t) {
            Guard.LOG.debug("[XOptionsGuard] client tick failed: {}", t.toString());
        }
        try {
            if (keyBinds != null) keyBinds.tick(mc);
        } catch (Throwable t) {
            Guard.LOG.debug("[XOptionsGuard] key tick failed: {}", t.toString());
        }
        OgSelfTest.onTick(mc);
    }
}
