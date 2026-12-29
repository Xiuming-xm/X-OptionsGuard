package com.xiuming.xoptionsguard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class OptionsFile {

    public static final String PACKS_KEY = "resourcePacks:";
    public static final String INCOMPATIBLE_KEY = "incompatibleResourcePacks:";
    public static final String GAMMA_KEY = "gamma:";

    private OptionsFile() {}

    public static List<String> readLines(Path file) throws IOException {
        return new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
    }

    public static void writeAtomic(Path file, List<String> lines) throws IOException {
        StringBuilder sb = new StringBuilder(lines.size() * 24);
        for (String line : lines) sb.append(line).append('\n');
        Path parent = file.getParent();
        if (parent != null) Files.createDirectories(parent);
        String name = file.getFileName().toString();
        Path tmp = parent == null ? Path.of(name + ".ogtmp") : parent.resolve(name + ".ogtmp");
        Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicUnsupported) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static List<String> parseStringList(String line) {
        List<String> out = new ArrayList<>();
        if (line == null) return out;
        int start = line.indexOf('[');
        int end = line.lastIndexOf(']');
        if (start < 0 || end <= start) return out;
        StringBuilder current = new StringBuilder();
        boolean inString = false;
        boolean escaped = false;
        for (int i = start + 1; i < end; i++) {
            char c = line.charAt(i);
            if (escaped) { current.append(c); escaped = false; continue; }
            if (c == '\\') { current.append(c); escaped = true; continue; }
            if (c == '"') { inString = !inString; current.append(c); continue; }
            if (c == ',' && !inString) {
                String v = stripQuotes(current.toString().trim());
                if (!v.isEmpty()) out.add(v);
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        String v = stripQuotes(current.toString().trim());
        if (!v.isEmpty()) out.add(v);
        return out;
    }

    public static String formatStringList(List<String> values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(values.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return sb.append(']').toString();
    }

    private static String stripQuotes(String s) {
        if (s.length() >= 2 && s.charAt(0) == '"' && s.charAt(s.length() - 1) == '"') return s.substring(1, s.length() - 1);
        return s;
    }

    public static int indexOfKey(List<String> lines, String key) {
        for (int i = 0; i < lines.size(); i++) if (lines.get(i).startsWith(key)) return i;
        return -1;
    }

    public static List<String> getPacks(List<String> lines, String key) {
        int i = indexOfKey(lines, key);
        return i < 0 ? new ArrayList<>() : parseStringList(lines.get(i));
    }

    public static Map<String, String> keyLines(List<String> lines) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String line : lines) {
            if (!line.startsWith("key_")) continue;
            int idx = line.lastIndexOf(':');
            if (idx <= 3) continue;
            map.putIfAbsent(line.substring(0, idx), line.substring(idx + 1));
        }
        return map;
    }

    public static boolean looksValid(List<String> lines) {
        if (lines.isEmpty() || lines.size() < 40) return false;
        return indexOfKey(lines, "version:") >= 0
                && indexOfKey(lines, PACKS_KEY) >= 0
                && indexOfKey(lines, GAMMA_KEY) >= 0;
    }

    public static String sanitizePackId(String id) {
        return id == null ? "" : id.trim().replace('\\', '/');
    }
}
