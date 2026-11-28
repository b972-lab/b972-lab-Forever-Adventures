package dev.foreveradventures;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class AdventureJournal {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    enum Stage { BUILDING, READY, CLEANING }

    static final class Session {
        int slot;
        String chapter;
        String revision;
        UUID owner;
        BookNetwork.Difficulty difficulty;
        Stage stage = Stage.BUILDING;
        Set<UUID> members = new LinkedHashSet<>();
        int objective;
        int progress;
        Set<String> flags = new LinkedHashSet<>();
        Set<String> residentVisits = new LinkedHashSet<>();
        Map<String, AdventureResidents.Snapshot> residents = new LinkedHashMap<>();
    }

    record Anchor(String dimension, double x, double y, double z, float yaw, float pitch) {}
    record Visit(int slot, Anchor anchor, boolean returning) {}

    static final class Profile {
        Set<String> trophies = new LinkedHashSet<>();
        Set<String> secrets = new LinkedHashSet<>();
        boolean markers = true;
        boolean cinematics = true;
        Set<String> completed = new LinkedHashSet<>();
        Map<String, Boolean> access = new LinkedHashMap<>();
    }

    static final class State {
        int version = 1;
        int nextSlot = 1;
        Map<Integer, Session> sessions = new LinkedHashMap<>();
        Map<UUID, Visit> visits = new LinkedHashMap<>();
        Map<UUID, Profile> profiles = new LinkedHashMap<>();
    }

    final State state;
    private final Path path;

    AdventureJournal(Path folder) throws IOException {
        Files.createDirectories(folder);
        path = folder.resolve("adventures.json");
        if (Files.notExists(path)) {
            state = new State();
            save();
            return;
        }
        try {
            state = JSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), State.class);
            validate();
        } catch (RuntimeException exception) {
            throw new IOException("Could not read adventure journal " + path, exception);
        }
    }

    private void validate() throws IOException {
        if (state == null || state.version != 1 || state.nextSlot < 1 || state.nextSlot > AdventureSessions.LAST_SLOT + 1
            || state.sessions == null || state.visits == null || state.profiles == null) {
            throw new IOException("Unsupported or damaged adventure journal " + path);
        }
        for (var entry : state.sessions.entrySet()) {
            Session session = entry.getValue();
            if (session == null || session.slot != entry.getKey() || session.slot < 1 || session.slot >= state.nextSlot
                || session.chapter == null || session.revision == null || session.members == null || session.owner == null
                || session.stage == null || session.difficulty == null || session.flags == null || session.objective < 0 || session.progress < 0) {
                throw new IOException("Damaged session entry in " + path);
            }
            if (session.residentVisits == null || session.residentVisits.size() > 16
                || session.residentVisits.stream().anyMatch(id -> !Scenario.key(id))
                || session.residents == null || session.residents.size() > 16 || session.residents.entrySet().stream()
                .anyMatch(item -> !Scenario.key(item.getKey()) || item.getValue() == null || !item.getValue().valid())) {
                throw new IOException("Damaged resident record in " + path);
            }
        }
        for (Visit visit : state.visits.values()) {
            if (visit == null || visit.slot < 1 || visit.slot >= state.nextSlot || visit.anchor == null
                || visit.anchor.dimension == null || !Double.isFinite(visit.anchor.x) || !Double.isFinite(visit.anchor.y)
                || !Double.isFinite(visit.anchor.z) || !Float.isFinite(visit.anchor.yaw) || !Float.isFinite(visit.anchor.pitch)) {
                throw new IOException("Damaged visit entry in " + path);
            }
        }
        for (Profile profile : state.profiles.values()) {
            if (profile == null || profile.access == null || profile.completed == null || profile.trophies == null || profile.secrets == null) throw new IOException("Damaged profile in " + path);
        }
    }

    void save() throws IOException {
        byte[] bytes = JSON.toJson(state).getBytes(StandardCharsets.UTF_8);
        Path temp = path.resolveSibling("adventures.json.new");
        try (FileChannel file = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) file.write(buffer);
            file.force(true);
        }
        Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        // Durably commit the rename on file systems that permit opening a directory.
        if (!System.getProperty("os.name").startsWith("Windows")) {
            try (FileChannel directory = FileChannel.open(path.getParent(), StandardOpenOption.READ)) {
                directory.force(true);
            }
        }
    }
}
