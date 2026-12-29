package com.xiuming.xoptionsguard;

import com.xiuming.xcore.client.ConfigScreenBase;
import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.ConfigStore;
import com.xiuming.xcore.config.JsonConfigStore;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionValue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class OgSelfTest {

    private static final boolean ENABLED = Boolean.getBoolean("xoptionsguard.selftest");
    private static int ticks;
    private static boolean ran;
    private static boolean notifiedWait;
    private static int ok;
    private static int fail;

    private OgSelfTest() {}

    static void onInit(String loader) {
        if (ENABLED) System.out.println("[OG-SELFTEST] armed (loader=" + loader + ")");
    }

    static void onTick(Minecraft mc) {
        if (!ENABLED || ran || mc == null) return;
        ticks++;
        if (ticks == 5 || ticks == 60 || ticks == 200) {
            System.out.println("[OG-SELFTEST] tick=" + ticks + " screen="
                    + (mc.screen == null ? "null" : mc.screen.getClass().getName())
                    + " overlay=" + mc.getOverlay()
                    + " player=" + (mc.player != null));
        }
        if (ticks == 60 && mc.screen != null) {
            dumpScreen(mc.screen);
        }
        if (ticks < 40 || mc.getOverlay() != null || mc.screen == null) {
            if (ticks > 6000 && !notifiedWait) {
                notifiedWait = true;
                check("60s 内到达标题画面", false, "screen=" + (mc.screen == null ? "null" : mc.screen.getClass().getName())
                        + " overlay=" + mc.getOverlay());
                ran = true;
                System.out.println("[OG-SELFTEST] DONE ok=" + ok + " fail=" + fail);
            }
            return;
        }
        if (!(mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen) && mc.player == null) return;
        ran = true;
        try {
            runAll(mc);
        } catch (Throwable t) {
            check("selftest 整体不抛异常", false, t.toString());
        }
        System.out.println("[OG-SELFTEST] DONE ok=" + ok + " fail=" + fail);
    }

    private static void dumpScreen(Screen s) {
        try {
            for (java.lang.reflect.Field f : s.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(s);
                    System.out.println("[OG-SELFTEST] screen field " + f.getName() + " = " + v);
                    if (v instanceof Throwable) {
                        Throwable t = (Throwable) v;
                        System.out.println("[OG-SELFTEST]   throwable: " + t);
                        java.lang.StackTraceElement[] st = t.getStackTrace();
                        for (int i = 0; i < Math.min(8, st.length); i++) {
                            System.out.println("[OG-SELFTEST]   at " + st[i]);
                        }
                    }
                    if (v instanceof java.util.List) {
                        for (Object o : (java.util.List<?>) v) {
                            System.out.println("[OG-SELFTEST]   item: " + o);
                            try {
                                java.lang.reflect.Method m = o.getClass().getMethod("formatToString");
                                System.out.println("[OG-SELFTEST]   itemText: " + m.invoke(o));
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void runAll(Minecraft mc) {
        check("Guard.gameDir 已初始化", Guard.gameDir() != null, String.valueOf(Guard.gameDir()));

        ConfigStore store = GuardConfig.store();
        GuardConfig cfg = Guard.config();
        check("X-Core 配置 store 可用", GuardConfig.available() && store != null, String.valueOf(store));
        check("schema ownerId=xoptionsguard", store != null && "xoptionsguard".equals(store.schema().ownerId()),
                store != null ? store.schema().ownerId() : "no store");
        check("schema 选项数 >= 14", store != null && store.schema().options().size() >= 14,
                store != null ? String.valueOf(store.schema().options().size()) : "no store");
        check("默认 lock_resource_packs=true", cfg.lockResourcePacks, String.valueOf(cfg.lockResourcePacks));
        check("默认 gamma=0.5", Math.abs(cfg.gamma - 0.5D) < 1e-9D, String.valueOf(cfg.gamma));
        check("默认 observe_only=false", !cfg.observeOnly, String.valueOf(cfg.observeOnly));
        check("默认 open_config.keybind=X+G",
                store != null && OgSchema.OPEN_KEYBIND_DEFAULT.equals(store.get(OgClient.OPEN_KEYBIND).asString()),
                store != null ? store.get(OgClient.OPEN_KEYBIND).asString() : "no store");

        if (store != null) {
            store.set("gamma", OptionValue.ofNumber(OptionKind.DOUBLE, 0.42D));
            check("store 改动投射到 GuardConfig.gamma", Math.abs(Guard.config().gamma - 0.42D) < 1e-9D,
                    String.valueOf(Guard.config().gamma));
            store.set("lock_gamma", OptionValue.ofBoolean(false));
            check("store 改动投射到 lock_gamma", !Guard.config().lockGamma, String.valueOf(Guard.config().lockGamma));
            store.set("lock_gamma", OptionValue.ofBoolean(true));
            store.set("gamma", OptionValue.ofNumber(OptionKind.DOUBLE, 5.0D));
            check("gamma 越界被夹取到 1.0", Math.abs(Guard.config().gamma - 1.0D) < 1e-9D,
                    String.valueOf(Guard.config().gamma));
            store.set("gamma", OptionValue.ofNumber(OptionKind.DOUBLE, 0.5D));
            store.flush();
        }

        try {
            Path tmp = Files.createTempDirectory("og-selftest");
            ConfigSchema schema = OgSchema.create();
            JsonConfigStore tmpStore = new JsonConfigStore(schema, tmp.resolve("xoptionsguard.json"));
            tmpStore.load();
            boolean migrated = GuardConfig.applyLegacy(
                    "{\"lockResourcePacks\":false,\"gamma\":0.3,\"forceResourcePacks\":[\"file/a.zip\",\"fabric\"],\"observeOnly\":true}",
                    tmpStore);
            check("旧配置迁移被识别", migrated, String.valueOf(migrated));
            check("迁移 lock_resource_packs=false", !tmpStore.get("lock_resource_packs").asBoolean(), "");
            check("迁移 gamma=0.3", Math.abs(tmpStore.get("gamma").asDouble() - 0.3D) < 1e-9D,
                    String.valueOf(tmpStore.get("gamma").asDouble()));
            check("迁移 force_resource_packs", tmpStore.get("force_resource_packs").asList().equals(List.of("file/a.zip", "fabric")),
                    tmpStore.get("force_resource_packs").asList().toString());
            check("迁移 observe_only=true", tmpStore.get("observe_only").asBoolean(), "");
            deleteTree(tmp);
        } catch (Throwable t) {
            check("旧配置迁移", false, t.toString());
        }

        check("Guard.clamp(NaN)=0.5", Guard.clamp(Double.NaN) == 0.5D, String.valueOf(Guard.clamp(Double.NaN)));
        check("Guard.clamp(-1)=0/clamp(2)=1", Guard.clamp(-1D) == 0D && Guard.clamp(2D) == 1D, "");
        check("OptionsFile.sanitizePackId 保留 file/", "file/x.zip".equals(OptionsFile.sanitizePackId("file/x.zip")), "");
        check("OptionsFile.parseStringList", OptionsFile.parseStringList("resourcePacks:[\"a\",\"b\"]").equals(List.of("a", "b")),
                String.valueOf(OptionsFile.parseStringList("resourcePacks:[\"a\",\"b\"]")));

        int callsBefore = ClientGuard.beforeSaveCalls();
        try {
            mc.options.save();
            check("Options#save 钩子被调用（mixin 生效）", ClientGuard.beforeSaveCalls() > callsBefore,
                    "before=" + callsBefore + " after=" + ClientGuard.beforeSaveCalls());
            Path opt = Guard.optionsPath();
            check("options.txt 存在", opt != null && Files.exists(opt), String.valueOf(opt));
            List<String> lines = opt != null && Files.exists(opt) ? OptionsFile.readLines(opt) : List.of();
            check("options.txt 结构有效", OptionsFile.looksValid(lines), "lines=" + lines.size());
            check("options.txt 含 resourcePacks", OptionsFile.indexOfKey(lines, OptionsFile.PACKS_KEY) >= 0, "");
            check("options.txt 含 gamma 且合法", gammaInRange(lines), "");
            check("基线文件已生成", Guard.baselinePath() != null && Files.exists(Guard.baselinePath()),
                    String.valueOf(Guard.baselinePath()));
        } catch (Throwable t) {
            check("Options#save 路径", false, t.toString());
        }

        try {
            Path opt = Guard.optionsPath();
            if (opt != null && Files.exists(opt)) {
                List<String> lines = OptionsFile.readLines(opt);
                int idx = OptionsFile.indexOfKey(lines, OptionsFile.GAMMA_KEY);
                if (idx >= 0) {
                    lines.set(idx, OptionsFile.GAMMA_KEY + "2.5");
                    OptionsFile.writeAtomic(opt, lines);
                    int fixed = Guard.repair(ClientGuard.liveKeyNames());
                    check("gamma 越界被修复", fixed > 0 && gammaInRange(OptionsFile.readLines(opt)), "fixed=" + fixed);
                } else {
                    check("gamma 越界被修复", false, "no gamma line");
                }
            } else {
                check("gamma 越界被修复", false, "no options.txt");
            }
        } catch (Throwable t) {
            check("gamma 越界被修复", false, t.toString());
        }

        try {
            Screen back = mc.screen;
            Screen screen = OgClient.configScreen(back);
            check("配置界面可创建（ConfigScreenBase）", screen instanceof ConfigScreenBase, String.valueOf(screen));
            check("配置界面不是 parent（真的创建了）", screen != back, String.valueOf(screen));
            if (screen != null && screen != back) {
                mc.setScreen(screen);
                check("配置界面可打开", mc.screen == screen, String.valueOf(mc.screen));
                screen.onClose();
                check("配置界面关闭回到原界面", mc.screen == back, String.valueOf(mc.screen));
            }
        } catch (Throwable t) {
            check("配置界面", false, t.toString());
        }

        check("按键名集合非空", !ClientGuard.liveKeyNames().isEmpty(), "keys=" + ClientGuard.liveKeyNames().size());
        check("打开配置快捷键已注册", OgClient.hasKeyBinds(), "");
        check("配置界面工厂已安装", OgClient.hasConfigScreen(), "");
    }

    private static boolean gammaInRange(List<String> lines) {
        int idx = OptionsFile.indexOfKey(lines, OptionsFile.GAMMA_KEY);
        if (idx < 0) return false;
        try {
            double v = Double.parseDouble(lines.get(idx).substring(OptionsFile.GAMMA_KEY.length()).trim());
            return v >= 0.0D && v <= 1.0D;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void check(String name, boolean pass, String detail) {
        if (pass) {
            ok++;
            System.out.println("[OG-SELFTEST] OK " + name);
        } else {
            fail++;
            System.out.println("[OG-SELFTEST] FAIL " + name + " :: " + detail);
        }
    }

    private static void deleteTree(Path root) {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (IOException ignored) { }
            });
        } catch (Throwable ignored) {
        }
    }
}
