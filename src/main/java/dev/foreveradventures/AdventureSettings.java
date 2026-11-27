package dev.foreveradventures;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;

record AdventureSettings(int sessionLimit, Budget generation, Budget cleanup, int prefetch,
                         Map<String, String> passiveMods, Set<ResourceLocation> passiveAttachments) {
    record Budget(int writes, int millis) {
        long nanos() { return millis * 1_000_000L; }
    }

    static AdventureSettings load(Path path) throws IOException {
        var values = new Properties();
        if (Files.exists(path)) {
            try (var input = Files.newInputStream(path)) {
                values.load(input);
            }
        }
        var passive = new LinkedHashMap<String, String>();
        for (String key : values.stringPropertyNames()) {
            if (!key.startsWith("passive-mod.")) continue;
            String mod = key.substring("passive-mod.".length());
            String version = values.getProperty(key).strip();
            if (!mod.matches("[a-z][a-z0-9_]{1,63}") || version.isBlank() || version.contains("*")) {
                throw new IOException("Invalid passive-mod entry " + key + ". Supply an exact installed version.");
            }
            passive.put(mod, version);
        }
        Set<ResourceLocation> attachments;
        try {
            attachments = java.util.Arrays.stream(values.getProperty("passive-attachments", "").split(","))
                .map(String::strip).filter(value -> !value.isEmpty()).map(value -> {
                    if (!value.contains(":")) throw new IllegalArgumentException(value);
                    var id = ResourceLocation.parse(value);
                    if (!passive.containsKey(id.getNamespace())) throw new IllegalArgumentException(value);
                    return id;
                }).collect(Collectors.toUnmodifiableSet());
        } catch (RuntimeException exception) {
            throw new IOException("Invalid passive-attachments. Each ID must belong to a reviewed passive mod.", exception);
        }
        return new AdventureSettings(number(values, "session-limit", 2, 1, 32),
            new Budget(number(values, "generation-writes-per-tick", 1600, 1, 8192),
                number(values, "generation-millis-per-tick", 4, 1, 25)),
            new Budget(number(values, "cleanup-writes-per-tick", 1600, 1, 8192),
                number(values, "cleanup-millis-per-tick", 4, 1, 25)),
            number(values, "layout-prefetch-chunks", 4, 1, 16), Map.copyOf(passive), attachments);
    }

    private static int number(Properties values, String key, int fallback, int min, int max) throws IOException {
        try {
            int value = Integer.parseInt(values.getProperty(key, Integer.toString(fallback)).strip());
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {}
        throw new IOException(key + " must be an integer between " + min + " and " + max);
    }
}
