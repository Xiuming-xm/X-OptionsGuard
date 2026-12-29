package com.xiuming.xoptionsguard.fabric;

import com.xiuming.xoptionsguard.OgClient;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.minecraft.client.gui.screens.Screen;

public final class OptionsGuardModMenu implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return (Screen parent) -> OgClient.configScreen(parent);
    }
}
