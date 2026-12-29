package com.xiuming.xoptionsguard;

import com.xiuming.xcore.config.ConfigSchema;
import com.xiuming.xcore.config.ConfigStore;
import com.xiuming.xcore.config.Json;
import com.xiuming.xcore.config.JsonConfigStore;
import com.xiuming.xcore.config.OptionKind;
import com.xiuming.xcore.config.OptionValue;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class GuardConfig {

    public static final String FILE_NAME = "optionsguard.json";
    public static final String STORE_FILE = "xoptionsguard.json";

    public boolean lockResourcePacks = true;

    public List<String> forceResourcePacks = new ArrayList<>();

    public boolean autoCapturePacks = true;

    public boolean lockWholePackList = true;

    public boolean moveIncompatibleToPacks = true;

    public boolean lockGamma = true;

    public double gamma = 0.5;

    public boolean clampGammaOnSave = true;

    public boolean restoreKeybindsOnStart = true;

    public boolean restoreMissingLines = true;

    public boolean keepMissingKeybindLines = true;

    public boolean observeOnly = false;

    private static JsonConfigStore store;
    private static GuardConfig current;

    private GuardConfig() {}

    public static GuardConfig defaults() { return new GuardConfig(); }

    public static ConfigStore store() { return store; }

    public static boolean available() { return store != null; }

    public static Path storeFile(Path gameDir) {
        return gameDir.resolve("config").resolve("xcore").resolve(STORE_FILE);
    }

    public static synchronized GuardConfig load(Path gameDir) {
        GuardConfig c = new GuardConfig();
        try {
            ConfigSchema schema = OgSchema.create();
            Path file = storeFile(gameDir);
            Path legacy = gameDir.resolve("config").resolve(FILE_NAME);
            boolean existed = Files.isRegularFile(file);
            JsonConfigStore st = new JsonConfigStore(schema, file);
            st.load();
            if (!existed) {
                boolean migrated = Files.isRegularFile(legacy) && migrateLegacy(legacy, st);
                st.flush();
                if (migrated) {
                    Guard.LOG.info("[XOptionsGuard] migrated legacy config {} -> {}", legacy, file);
                } else {
                    Guard.LOG.info("[XOptionsGuard] created default config {}", file);
                }
            }
            store = st;
            current = c;
            apply(c, st);
            st.addListener((id, oldValue, newValue) -> apply(current != null ? current : c, st));
            return c;
        } catch (Throwable t) {
            Guard.LOG.error("[XOptionsGuard] X-Core config store unavailable, using defaults: {}", t.toString());
            store = null;
            current = c;
            return c;
        }
    }

    private static void apply(GuardConfig c, ConfigStore st) {
        c.lockResourcePacks = st.get("lock_resource_packs").asBoolean();
        c.lockWholePackList = st.get("lock_whole_pack_list").asBoolean();
        c.moveIncompatibleToPacks = st.get("move_incompatible_to_packs").asBoolean();
        c.autoCapturePacks = st.get("auto_capture_packs").asBoolean();
        c.forceResourcePacks = new ArrayList<>(st.get("force_resource_packs").asList());
        c.lockGamma = st.get("lock_gamma").asBoolean();
        c.gamma = st.get("gamma").asDouble();
        c.clampGammaOnSave = st.get("clamp_gamma_on_save").asBoolean();
        c.restoreKeybindsOnStart = st.get("restore_keybinds_on_start").asBoolean();
        c.restoreMissingLines = st.get("restore_missing_lines").asBoolean();
        c.keepMissingKeybindLines = st.get("keep_missing_keybind_lines").asBoolean();
        c.observeOnly = st.get("observe_only").asBoolean();
    }

    public void save(Path gameDir) {
        ConfigStore st = store;
        if (st == null) return;
        try {
            st.set("lock_resource_packs", OptionValue.ofBoolean(lockResourcePacks));
            st.set("lock_whole_pack_list", OptionValue.ofBoolean(lockWholePackList));
            st.set("move_incompatible_to_packs", OptionValue.ofBoolean(moveIncompatibleToPacks));
            st.set("auto_capture_packs", OptionValue.ofBoolean(autoCapturePacks));
            st.set("force_resource_packs", OptionValue.ofStringList(new ArrayList<>(forceResourcePacks)));
            st.set("lock_gamma", OptionValue.ofBoolean(lockGamma));
            st.set("gamma", OptionValue.ofNumber(OptionKind.DOUBLE, gamma));
            st.set("clamp_gamma_on_save", OptionValue.ofBoolean(clampGammaOnSave));
            st.set("restore_keybinds_on_start", OptionValue.ofBoolean(restoreKeybindsOnStart));
            st.set("restore_missing_lines", OptionValue.ofBoolean(restoreMissingLines));
            st.set("keep_missing_keybind_lines", OptionValue.ofBoolean(keepMissingKeybindLines));
            st.set("observe_only", OptionValue.ofBoolean(observeOnly));
            st.flush();
        } catch (Throwable t) {
            Guard.LOG.warn("[XOptionsGuard] could not write config: {}", t.toString());
        }
    }

    private static boolean migrateLegacy(Path legacy, ConfigStore st) {
        try {
            return applyLegacy(Files.readString(legacy, StandardCharsets.UTF_8), st);
        } catch (Throwable t) {
            Guard.LOG.warn("[XOptionsGuard] legacy config could not be migrated: {}", t.toString());
            return false;
        }
    }

    static boolean applyLegacy(String json, ConfigStore st) {
        Object parsed = Json.parse(json);
        if (!(parsed instanceof Map)) return false;
        Map<?, ?> o = (Map<?, ?>) parsed;
        boolean any = false;
        any |= legacyBool(o, st, "lockResourcePacks", "lock_resource_packs");
        any |= legacyBool(o, st, "lockWholePackList", "lock_whole_pack_list");
        any |= legacyBool(o, st, "moveIncompatibleToPacks", "move_incompatible_to_packs");
        any |= legacyBool(o, st, "autoCapturePacks", "auto_capture_packs");
        any |= legacyBool(o, st, "lockGamma", "lock_gamma");
        any |= legacyBool(o, st, "clampGammaOnSave", "clamp_gamma_on_save");
        any |= legacyBool(o, st, "restoreKeybindsOnStart", "restore_keybinds_on_start");
        any |= legacyBool(o, st, "restoreMissingLines", "restore_missing_lines");
        any |= legacyBool(o, st, "keepMissingKeybindLines", "keep_missing_keybind_lines");
        any |= legacyBool(o, st, "observeOnly", "observe_only");
        Object g = o.get("gamma");
        if (g instanceof Number) {
            st.set("gamma", OptionValue.ofNumber(OptionKind.DOUBLE, ((Number) g).doubleValue()));
            any = true;
        }
        Object packs = o.get("forceResourcePacks");
        if (packs instanceof List) {
            List<String> out = new ArrayList<>();
            for (Object e : (List<?>) packs) {
                if (e != null) out.add(String.valueOf(e));
            }
            st.set("force_resource_packs", OptionValue.ofStringList(out));
            any = true;
        }
        return any;
    }

    private static boolean legacyBool(Map<?, ?> o, ConfigStore st, String legacyKey, String id) {
        Object v = o.get(legacyKey);
        if (!(v instanceof Boolean)) return false;
        st.set(id, OptionValue.ofBoolean(((Boolean) v).booleanValue()));
        return true;
    }
}
