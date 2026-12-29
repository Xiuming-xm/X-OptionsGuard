package com.xiuming.xoptionsguard;

import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;

final class FMLPathsHelper {

    private FMLPathsHelper() {}

    static Path gameDir() {
        return FMLPaths.GAMEDIR.get();
    }
}
