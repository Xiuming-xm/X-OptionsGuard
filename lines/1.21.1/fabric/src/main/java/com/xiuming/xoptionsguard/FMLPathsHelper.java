package com.xiuming.xoptionsguard;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

final class FMLPathsHelper {

    private FMLPathsHelper() {}

    static Path gameDir() {
        return FabricLoader.getInstance().getGameDir();
    }
}
