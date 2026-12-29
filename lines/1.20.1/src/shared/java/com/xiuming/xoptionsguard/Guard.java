package com.xiuming.xoptionsguard;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Guard {

    public static final Logger LOG = LoggerFactory.getLogger("XOptionsGuard");
    public static final String BASELINE_SUFFIX = ".oguard";

    private static Path gameDir;
    private static Path optionsPath;
    private static Path baselinePath;
    private static GuardConfig config;
    private static boolean ready;
    private static int saveCount;

    private Guard() {}

    public static synchronized void init(Path dir) {
        if (ready) return;
        try {
            gameDir = dir;
            optionsPath = dir.resolve("options.txt");
            baselinePath = dir.resolve("options.txt" + BASELINE_SUFFIX);
            config = GuardConfig.load(dir);
            ready = true;
            LOG.info("[XOptionsGuard] game dir = {}, baseline = {}", dir, baselinePath);
            bootstrap();
        } catch (Throwable t) {
            LOG.error("[XOptionsGuard] init failed", t);
        }
    }

    public static synchronized void initFromOptionsFile(Path file) {
        if (ready || file == null) return;
        try {
            Path dir = file.toAbsolutePath().getParent();
            init(dir);
        } catch (Throwable t) {
            LOG.debug("[XOptionsGuard] init from options file failed: {}", t.toString());
        }
    }

    public static void ensureInitialized() {
        if (ready) return;
        try {
            Path dir = FMLPathsHelper.gameDir();
            if (dir != null) init(dir);
        } catch (Throwable t) {
            LOG.debug("[XOptionsGuard] lazy init not possible yet: {}", t.toString());
        }
    }

    public static synchronized GuardConfig config() {
        if (config == null) config = GuardConfig.defaults();
        return config;
    }

    public static synchronized Path gameDir() { return gameDir; }

    public static Path optionsPath() { return optionsPath; }

    public static Path baselinePath() { return baselinePath; }

    public static synchronized List<String> baselineLines() {
        try {
            return baselinePath != null && Files.exists(baselinePath) ? OptionsFile.readLines(baselinePath) : List.of();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static void bootstrap() {
        try {
            List<String> current = Files.exists(optionsPath) ? OptionsFile.readLines(optionsPath) : List.of();
            if (!Files.exists(baselinePath)) {
                if (current.isEmpty()) {
                    LOG.warn("[XOptionsGuard] options.txt does not exist yet, nothing captured");
                    return;
                }
                capturePacks(current);
                if (OptionsFile.looksValid(current) || OptionsFile.indexOfKey(current, OptionsFile.PACKS_KEY) >= 0) {
                    OptionsFile.writeAtomic(baselinePath, current);
                    LOG.info("[XOptionsGuard] baseline created from the current options.txt ({} lines)", current.size());
                } else {
                    LOG.warn("[XOptionsGuard] current options.txt looks damaged, baseline not created");
                }
            }
            repair(null);
        } catch (Throwable t) {
            LOG.warn("[XOptionsGuard] bootstrap failed: {}", t.toString());
        }
    }

    private static void capturePacks(List<String> current) {
        GuardConfig c = config();
        if (!c.autoCapturePacks || !c.forceResourcePacks.isEmpty()) return;
        List<String> captured = new ArrayList<>();
        for (String id : OptionsFile.getPacks(current, OptionsFile.PACKS_KEY)) {
            id = OptionsFile.sanitizePackId(id);
            if (id.startsWith("file/")) captured.add(id);
        }
        if (captured.isEmpty()) return;
        c.forceResourcePacks = captured;
        c.save(gameDir);
        LOG.info("[XOptionsGuard] captured {} forced resource pack(s): {}", captured.size(), captured);
    }

    public static synchronized int recapturePacks() {
        try {
            if (optionsPath == null || !Files.exists(optionsPath)) return 0;
            List<String> captured = new ArrayList<>();
            for (String id : OptionsFile.getPacks(OptionsFile.readLines(optionsPath), OptionsFile.PACKS_KEY)) {
                id = OptionsFile.sanitizePackId(id);
                if (id.startsWith("file/") && !captured.contains(id)) captured.add(id);
            }
            if (captured.isEmpty()) {
                LOG.info("[XOptionsGuard] recapture: options.txt lists no file/ resource packs");
                return 0;
            }
            GuardConfig c = config();
            c.forceResourcePacks = captured;
            c.save(gameDir);
            LOG.info("[XOptionsGuard] recaptured {} forced resource pack(s): {}", captured.size(), captured);
            return captured.size();
        } catch (Throwable t) {
            LOG.warn("[XOptionsGuard] recapture failed: {}", t.toString());
            return 0;
        }
    }

    public static synchronized int repair(Set<String> liveKeyNames) {
        if (!ready) return 0;
        GuardConfig c = config();
        if (c.observeOnly) return 0;
        try {
            List<String> current;
            if (Files.exists(optionsPath)) {
                current = OptionsFile.readLines(optionsPath);
            } else {
                List<String> baseline = baselineLines();
                if (baseline.isEmpty()) return 0;
                OptionsFile.writeAtomic(optionsPath, baseline);
                LOG.warn("[XOptionsGuard] options.txt was missing, restored {} lines from the baseline", baseline.size());
                return baseline.size();
            }
            if (current.isEmpty()) {
                List<String> baseline = baselineLines();
                if (baseline.isEmpty()) return 0;
                OptionsFile.writeAtomic(optionsPath, baseline);
                LOG.warn("[XOptionsGuard] options.txt was empty, restored from the baseline");
                return baseline.size();
            }
            List<String> work = new ArrayList<>(current);
            int fixed = 0;
            if (c.lockResourcePacks) fixed += ensurePacks(work);
            if (c.lockGamma) fixed += ensureGamma(work);
            if (c.keepMissingKeybindLines) fixed += restoreKeyLines(work, baselineLines(), liveKeyNames);
            if (c.restoreMissingLines) fixed += restoreMissingLines(work, baselineLines());
            if (fixed > 0) {
                OptionsFile.writeAtomic(optionsPath, work);
                LOG.info("[XOptionsGuard] repaired options.txt ({} change(s))", fixed);
            }
            if (OptionsFile.looksValid(work)) writeBaselineIfChanged(work);
            return fixed;
        } catch (Throwable t) {
            LOG.warn("[XOptionsGuard] repair failed: {}", t.toString());
            return 0;
        }
    }

    public static synchronized void afterSave() {
        saveCount++;
        try {
            Set<String> live = ClientGuard.liveKeyNames();
            int fixed = repairWithLiveSet(live);
            if (fixed > 0) LOG.debug("[XOptionsGuard] save #{} repaired {} change(s)", saveCount, fixed);
        } catch (Throwable t) {
            LOG.debug("[XOptionsGuard] afterSave failed: {}", t.toString());
        }
    }

    private static int repairWithLiveSet(Set<String> live) {
        return live == null ? repair(null) : repair(live);
    }

    private static int ensurePacks(List<String> work) {
        return ensurePacks(work, null);
    }

    private static int ensurePacks(List<String> work, java.util.function.Predicate<String> available) {
        GuardConfig c = config();
        int fixed = 0;
        List<String> wanted = lockedPackIds(available);
        int idx = OptionsFile.indexOfKey(work, OptionsFile.PACKS_KEY);
        List<String> packs = idx < 0 ? new ArrayList<>() : OptionsFile.parseStringList(work.get(idx));
        List<String> normalized = new ArrayList<>();
        for (String p : packs) normalized.add(OptionsFile.sanitizePackId(p));
        if (c.moveIncompatibleToPacks) {
            int bad = OptionsFile.indexOfKey(work, OptionsFile.INCOMPATIBLE_KEY);
            if (bad >= 0) {
                List<String> incompatible = OptionsFile.parseStringList(work.get(bad));
                List<String> kept = new ArrayList<>();
                for (String p : incompatible) {
                    if (wanted.contains(OptionsFile.sanitizePackId(p))) { fixed++; continue; }
                    kept.add(p);
                }
                if (kept.size() != incompatible.size()) work.set(bad, OptionsFile.INCOMPATIBLE_KEY + OptionsFile.formatStringList(kept));
            }
        }
        boolean changed = false;
        for (String id : wanted) {
            if (!normalized.contains(id)) { normalized.add(id); changed = true; fixed++; }
        }

        List<String> ordered = new ArrayList<>();
        for (String id : wanted) if (normalized.contains(id)) ordered.add(id);
        for (String id : normalized) if (!ordered.contains(id)) ordered.add(id);
        if (!ordered.equals(normalized)) { changed = true; fixed++; }
        if (changed) {
            String line = OptionsFile.PACKS_KEY + OptionsFile.formatStringList(ordered);
            if (idx >= 0) work.set(idx, line); else work.add(line);
            LOG.info("[XOptionsGuard] locked resource packs written back: {}", ordered);
        }
        return fixed;
    }

    public static List<String> lockedPackIds(Set<String> available) {
        GuardConfig c = config();
        List<String> wanted = new ArrayList<>();
        if (c.lockWholePackList) {
            for (String id : OptionsFile.getPacks(baselineLines(), OptionsFile.PACKS_KEY)) {
                id = OptionsFile.sanitizePackId(id);
                if (id.isEmpty() || wanted.contains(id)) continue;
                if (available != null && !available.contains(id)) continue;
                wanted.add(id);
            }
        }
        for (String id : c.forceResourcePacks) {
            String clean = OptionsFile.sanitizePackId(id);
            if (clean.isEmpty() || wanted.contains(clean)) continue;
            if (available != null && !available.contains(clean)) continue;
            wanted.add(clean);
        }
        return wanted;
    }

    private static List<String> lockedPackIds(java.util.function.Predicate<String> available) {
        List<String> wanted = new ArrayList<>();
        if (available == null) return lockedPackIds((Set<String>) null);
        for (String id : lockedPackIds((Set<String>) null)) if (available.test(id)) wanted.add(id);
        return wanted;
    }

    private static void writeBaselineIfChanged(List<String> work) {
        try {
            if (Files.exists(baselinePath) && OptionsFile.readLines(baselinePath).equals(work)) return;
            OptionsFile.writeAtomic(baselinePath, work);
            LOG.debug("[XOptionsGuard] baseline synchronised ({} lines)", work.size());
        } catch (Throwable t) {
            LOG.debug("[XOptionsGuard] could not update the baseline: {}", t.toString());
        }
    }

    private static int ensureGamma(List<String> work) {
        GuardConfig c = config();
        int idx = OptionsFile.indexOfKey(work, OptionsFile.GAMMA_KEY);
        String wanted = Double.toString(clamp(c.gamma));
        if (idx < 0) {
            work.add(OptionsFile.GAMMA_KEY + wanted);
            LOG.info("[XOptionsGuard] missing gamma line restored ({})", wanted);
            return 1;
        }
        String raw = work.get(idx).substring(OptionsFile.GAMMA_KEY.length()).trim();
        try {
            double value = Double.parseDouble(raw);
            if (value < 0.0D || value > 1.0D) {
                work.set(idx, OptionsFile.GAMMA_KEY + wanted);
                LOG.info("[XOptionsGuard] gamma {} was out of range and has been rewritten as {}", raw, wanted);
                return 1;
            }
        } catch (NumberFormatException e) {
            work.set(idx, OptionsFile.GAMMA_KEY + wanted);
            LOG.info("[XOptionsGuard] gamma line '{}' was unreadable and has been rewritten as {}", raw, wanted);
            return 1;
        }
        return 0;
    }

    private static int restoreKeyLines(List<String> work, List<String> baseline, Set<String> liveKeyNames) {
        if (baseline.isEmpty()) return 0;
        Map<String, String> present = OptionsFile.keyLines(work);
        Map<String, String> remembered = OptionsFile.keyLines(baseline);
        int fixed = 0;
        for (Map.Entry<String, String> entry : remembered.entrySet()) {
            String name = entry.getKey();
            if (present.containsKey(name)) continue;
            if (liveKeyNames != null && liveKeyNames.contains(name.substring(4))) continue;
            work.add(name + ":" + entry.getValue());
            fixed++;
        }
        if (fixed > 0) LOG.info("[XOptionsGuard] restored {} key bind line(s) that the game had dropped", fixed);
        return fixed;
    }

    private static int restoreMissingLines(List<String> work, List<String> baseline) {
        if (baseline.isEmpty()) return 0;
        java.util.Set<String> presentKeys = new java.util.LinkedHashSet<>();
        for (String line : work) {
            int idx = line.indexOf(':');
            if (idx > 0) presentKeys.add(line.substring(0, idx));
        }
        int fixed = 0;
        for (String line : baseline) {
            int idx = line.indexOf(':');
            if (idx <= 0) continue;
            String key = line.substring(0, idx);
            if (presentKeys.contains(key)) continue;
            if (key.startsWith("key_") || key.equals("resourcePacks") || key.equals("incompatibleResourcePacks") || key.equals("gamma")) continue;
            work.add(line);
            presentKeys.add(key);
            fixed++;
        }
        if (fixed > 0) LOG.info("[XOptionsGuard] restored {} settings line(s) lost by a truncated options.txt", fixed);
        return fixed;
    }

    public static Set<String> missingKeyNames(Set<String> liveKeyNames) {
        Set<String> out = new LinkedHashSet<>();
        for (String name : OptionsFile.keyLines(baselineLines()).keySet()) {
            if (liveKeyNames == null || !liveKeyNames.contains(name.substring(4))) out.add(name.substring(4));
        }
        return out;
    }

    private static long lastSignature = Long.MIN_VALUE;

    public static synchronized int verifyIfChanged(Set<String> liveKeyNames) {
        if (!ready) return 0;
        try {
            if (!Files.exists(optionsPath)) {
                int n = repair(liveKeyNames);
                if (n > 0) LOG.warn("[XOptionsGuard] options.txt was missing and has been recreated");
                return n;
            }
            long signature = Files.size(optionsPath) * 31L + Files.getLastModifiedTime(optionsPath).toMillis();
            if (signature == lastSignature) return 0;
            lastSignature = signature;
            return repair(liveKeyNames);
        } catch (Throwable t) {
            LOG.debug("[XOptionsGuard] periodic check failed: {}", t.toString());
            return 0;
        }
    }

    public static double clamp(double gamma) {
        if (Double.isNaN(gamma)) return 0.5D;
        return Math.max(0.0D, Math.min(1.0D, gamma));
    }

    public static InputConstants.Key parseKey(String name) {
        try {
            return InputConstants.getKey(name);
        } catch (Throwable t) {
            LOG.warn("[XOptionsGuard] unknown key name '{}', keeping the current bind", name);
            return InputConstants.UNKNOWN;
        }
    }

    public static synchronized void rebaseline(List<String> livePacks, Double liveGamma) {
        try {
            if (optionsPath == null || !Files.exists(optionsPath)) return;
            List<String> lines = OptionsFile.readLines(optionsPath);
            if (livePacks != null && !livePacks.isEmpty()) {
                int idx = OptionsFile.indexOfKey(lines, OptionsFile.PACKS_KEY);
                String line = OptionsFile.PACKS_KEY + OptionsFile.formatStringList(livePacks);
                if (idx >= 0) lines.set(idx, line); else lines.add(line);
            }
            if (liveGamma != null) {
                int idx = OptionsFile.indexOfKey(lines, OptionsFile.GAMMA_KEY);
                String line = OptionsFile.GAMMA_KEY + clamp(liveGamma);
                if (idx >= 0) lines.set(idx, line); else lines.add(line);
            } else {
                ensureGamma(lines);
            }
            OptionsFile.writeAtomic(baselinePath, lines);
            LOG.info("[XOptionsGuard] baseline refreshed from the live state ({} lines, {} packs)", lines.size(), livePacks == null ? -1 : livePacks.size());
        } catch (Throwable t) {
            LOG.warn("[XOptionsGuard] rebaseline failed: {}", t.toString());
        }
    }
}
