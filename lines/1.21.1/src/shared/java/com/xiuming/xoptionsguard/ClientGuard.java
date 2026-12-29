package com.xiuming.xoptionsguard;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.packs.repository.PackRepository;

public final class ClientGuard {

    private static int ticks;
    private static int beforeSaveCalls;
    private static boolean startupDone;
    private static boolean recaptureDone;
    private static Options lastOptions;
    private static Set<String> liveKeyNames = new LinkedHashSet<>();

    private ClientGuard() {}

    public static Set<String> liveKeyNames() { return liveKeyNames; }

    public static int beforeSaveCalls() { return beforeSaveCalls; }

    public static void onClientTick() {
        Minecraft mc;
        try {
            mc = Minecraft.getInstance();
        } catch (Throwable t) {
            return;
        }
        if (mc == null || mc.options == null) return;
        ticks++;
        if (mc.options != lastOptions) {
            lastOptions = mc.options;
            liveKeyNames = collectKeyNames(mc.options.keyMappings);
        }
        if (!startupDone) {
            startupDone = true;
            startupRestore(mc);
        } else if (!recaptureDone && ticks > 60 && mc.screen instanceof TitleScreen) {
            recaptureDone = true;
            recapture(mc);
        }

        if (ticks % 200 == 0) {
            try {
                int fixed = Guard.verifyIfChanged(liveKeyNames);
                if (fixed > 0) {
                    Guard.LOG.info("[XOptionsGuard] periodic check repaired {} change(s) in options.txt", fixed);
                    ensurePacksInMemory(mc.options, mc.getResourcePackRepository());
                }
            } catch (Throwable t) {
                Guard.LOG.debug("[XOptionsGuard] periodic check failed: {}", t.toString());
            }
        }
    }

    private static Set<String> collectKeyNames(KeyMapping[] mappings) {
        Set<String> names = new LinkedHashSet<>();
        for (KeyMapping mapping : mappings) if (mapping != null) names.add(mapping.getName());
        return names;
    }

    private static void startupRestore(Minecraft mc) {
        try {
            liveKeyNames = collectKeyNames(mc.options.keyMappings);
            boolean packs = ensurePacksInMemory(mc.options, mc.getResourcePackRepository());
            int keys = applyKeyBaseline(mc.options.keyMappings);
            int lines = Guard.repair(liveKeyNames);
            if (packs || keys > 0 || lines > 0) {
                mc.options.save();
                Guard.LOG.info("[XOptionsGuard] startup restore: {} key bind(s) re-applied, packs changed = {}, {} file line(s) repaired", keys, packs, lines);
            } else {
                Guard.LOG.info("[XOptionsGuard] startup restore: nothing to repair ({} key binds in this session)", liveKeyNames.size());
            }
            if (packs) reloadPacks(mc);
        } catch (Throwable t) {
            Guard.LOG.error("[XOptionsGuard] startup restore failed", t);
        }
    }

    public static void beforeSave(Options options) {
        beforeSaveCalls++;
        GuardConfig config = Guard.config();
        if (config.observeOnly || !config.lockResourcePacks) return;
        try {
            Minecraft mc = null;
            try {
                mc = Minecraft.getInstance();
            } catch (Throwable ignored) {

            }
            PackRepository repo = mc != null ? mc.getResourcePackRepository() : null;
            boolean changed = ensurePacksInMemory(options, repo);
            if (changed) Guard.LOG.info("[XOptionsGuard] locked resource packs restored right before saving options.txt");
        } catch (Throwable t) {
            Guard.LOG.debug("[XOptionsGuard] beforeSave failed: {}", t.toString());
        }
    }

    public static void onUserPackSelection(Options options) {
        GuardConfig config = Guard.config();
        if (config.observeOnly || !config.lockResourcePacks) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            PackRepository repo = mc != null ? mc.getResourcePackRepository() : null;
            List<String> locked = new ArrayList<>();
            for (String id : options.resourcePacks) {
                String clean = OptionsFile.sanitizePackId(id);
                if (repo != null && !repo.isAvailable(clean) && options.incompatibleResourcePacks.contains(clean)) continue;
                locked.add(clean);
            }
            if (locked.equals(config.forceResourcePacks)) {
                Guard.rebaseline(locked, options.gamma().get());
                return;
            }
            config.forceResourcePacks = locked;
            config.save(Guard.gameDir());
            Guard.LOG.info("[XOptionsGuard] locked resource pack list updated from the pack screen: {}", locked);
            Guard.rebaseline(locked, options.gamma().get());
        } catch (Throwable t) {
            Guard.LOG.debug("[XOptionsGuard] onUserPackSelection failed: {}", t.toString());
        }
    }

    private static boolean ensurePacksInMemory(Options options, PackRepository repo) {
        List<String> locked = Guard.lockedPackIds(availableIds(repo));
        List<String> normalized = new ArrayList<>();
        List<String> added = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (String id : options.resourcePacks) current.add(OptionsFile.sanitizePackId(id));
        for (String id : locked) {
            if (!current.contains(id)) { added.add(id); continue; }
            normalized.add(id);
        }
        List<String> extras = new ArrayList<>();
        for (String id : current) {
            if (locked.contains(id) || normalized.contains(id) || extras.contains(id)) continue;
            extras.add(id);
        }
        normalized.addAll(0, extras);

        boolean reordered = !normalized.equals(current);
        if (added.isEmpty() && !reordered) return false;
        options.resourcePacks.clear();
        options.resourcePacks.addAll(normalized);
        options.incompatibleResourcePacks.removeAll(added);
        Guard.LOG.info("[XOptionsGuard] locked resource packs enforced in memory (added {}, order fixed = {})", added, reordered);
        return true;
    }

    private static Set<String> availableIds(PackRepository repo) {
        if (repo == null) return null;
        try {
            return new LinkedHashSet<>(repo.getAvailableIds());
        } catch (Throwable t) {
            return null;
        }
    }

    private static void reloadPacks(Minecraft mc) {
        try {
            PackRepository repo = mc.getResourcePackRepository();
            if (repo == null) return;
            mc.options.loadSelectedResourcePacks(repo);
            mc.reloadResourcePacks();
            Guard.LOG.info("[XOptionsGuard] resource manager reloaded to apply the locked packs");
        } catch (Throwable t) {
            Guard.LOG.warn("[XOptionsGuard] could not reload the resource packs: {}", t.toString());
        }
    }

    private static int applyKeyBaseline(KeyMapping[] mappings) {
        GuardConfig config = Guard.config();
        if (!config.restoreKeybindsOnStart) return 0;
        Map<String, String> remembered = OptionsFile.keyLines(Guard.baselineLines());
        if (remembered.isEmpty()) return 0;
        int restored = 0;
        for (KeyMapping mapping : mappings) {
            if (mapping == null) continue;
            String wanted = remembered.get("key_" + mapping.getName());
            if (wanted == null) continue;
            try {
                if (wanted.equals(mapping.saveString())) continue;
                if (!mapping.isDefault()) continue;
                mapping.setKey(Guard.parseKey(wanted));
                restored++;
                Guard.LOG.info("[XOptionsGuard] key bind restored: {} = {}", mapping.getName(), wanted);
            } catch (Throwable t) {
                Guard.LOG.debug("[XOptionsGuard] key {} cannot be restored: {}", mapping.getName(), t.toString());
            }
        }
        return restored;
    }

    private static void recapture(Minecraft mc) {
        try {
            GuardConfig config = Guard.config();
            if (config.observeOnly) return;
            liveKeyNames = collectKeyNames(mc.options.keyMappings);
            int baselineCount = Math.max(OptionsFile.keyLines(Guard.baselineLines()).size(), 1);
            boolean healthy = liveKeyNames.size() >= baselineCount * 0.9D;
            if (!healthy) {
                Guard.LOG.warn("[XOptionsGuard] this session only registered {} of {} known key binds, the locked settings were kept unchanged", liveKeyNames.size(), baselineCount);
                return;
            }
            List<String> locked = new ArrayList<>();
            List<String> livePacks = new ArrayList<>();
            PackRepository repo = mc.getResourcePackRepository();
            for (String id : mc.options.resourcePacks) {
                String clean = OptionsFile.sanitizePackId(id);
                if (!clean.isEmpty() && (repo == null || repo.isAvailable(clean))) livePacks.add(clean);
                if (!clean.startsWith("file/")) continue;
                if (repo != null && !repo.isAvailable(clean)) continue;
                locked.add(clean);
            }
            if (!locked.equals(config.forceResourcePacks)) {
                config.forceResourcePacks = locked;
                config.save(Guard.gameDir());
                Guard.LOG.info("[XOptionsGuard] locked resource pack list refreshed: {}", locked);
            }
            Guard.rebaseline(livePacks, mc.options.gamma().get());
        } catch (Throwable t) {
            Guard.LOG.warn("[XOptionsGuard] recapture failed: {}", t.toString());
        }
    }
}
