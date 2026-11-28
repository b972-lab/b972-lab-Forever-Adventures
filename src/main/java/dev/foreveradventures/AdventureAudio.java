package dev.foreveradventures;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

final class AdventureAudio {
    private static final int QUEUE_LIMIT = 8;
    private final Map<UUID, Playback> players = new HashMap<>();
    private final MinecraftServer server;

    private record Clip(String chapter, Scenario.Line line, boolean story, Consumer<ServerPlayer> onStart) {}
    private static final class Playback {
        final ArrayDeque<Clip> dialogue = new ArrayDeque<>();
        int until;
        int scoreUntil;
        ResourceLocation score;
        ResourceLocation voice;
    }

    AdventureAudio(MinecraftServer server) { this.server = server; }

    void line(ServerPlayer player, String chapter, Scenario.Line line) {
        queue(player, chapter, line, false, null);
    }

    void story(ServerPlayer player, String chapter, Scenario.Line line, Consumer<ServerPlayer> onStart) {
        queue(player, chapter, line, true, onStart);
    }

    void timed(ServerPlayer player, String chapter, Scenario.Line line) {
        if (line == null) return;
        var playback = players.computeIfAbsent(player.getUUID(), ignored -> new Playback());
        playback.dialogue.clear();
        if (playback.voice != null) stop(player, playback.voice, SoundSource.VOICE);
        playback.until = server.getTickCount();
        queue(player, chapter, line, true, null);
    }

    private void queue(ServerPlayer player, String chapter, Scenario.Line line, boolean story, Consumer<ServerPlayer> onStart) {
        if (line == null) {
            if (onStart != null) onStart.accept(player);
            return;
        }
        Playback playback = players.computeIfAbsent(player.getUUID(), ignored -> new Playback());
        if (story) playback.dialogue.removeIf(clip -> !clip.story);
        var clip = new Clip(chapter, line, story, onStart);
        if (playback.dialogue.size() < (story ? QUEUE_LIMIT * 4 : QUEUE_LIMIT)) {
            if (!clip.equals(playback.dialogue.peekLast())) playback.dialogue.add(clip);
        } else if (story) {
            if (onStart != null) onStart.accept(player);
        }
    }

    void score(ServerPlayer player, AdventureCatalog.Chapter chapter, String objective) {
        var scene = chapter.scenario();
        var music = scene.music();
        String name = scene.score();
        if (music != null) {
            if ("combat".equals(objective) && music.combat() != null) name = music.combat();
            else if ("boss".equals(objective) && music.boss() != null) name = music.boss();
        }
        if (name == null) return;
        Playback playback = players.computeIfAbsent(player.getUUID(), ignored -> new Playback());
        ResourceLocation id = ForeverAdventures.id(chapter.manifest().id() + "." + name);
        int tick = server.getTickCount();
        if (id.equals(playback.score) && tick - playback.scoreUntil < 0) return;
        boolean enhanced = player.connection.hasChannel(BookNetwork.ScoreCue.TYPE);
        if (!enhanced && playback.score != null && !playback.score.equals(id)) stop(player, playback.score, SoundSource.MUSIC);
        playback.score = id;
        playback.scoreUntil = tick + chapter.scenario().scoreTicks();
        if (enhanced) PacketDistributor.sendToPlayer(player, new BookNetwork.ScoreCue(id, false));
        else player.playNotifySound(SoundEvent.createVariableRangeEvent(id), SoundSource.MUSIC, .45f, 1);
    }

    void tick(int now) {
        players.entrySet().removeIf(entry -> {
            var player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) return true;
            var playback = entry.getValue();
            if (playback.dialogue.isEmpty()) return playback.score == null && now - playback.until > 0;
            if (now - playback.until < 0) return false;
            var clip = playback.dialogue.remove();
            var line = clip.line();
            playback.until = now + line.ticks() + 4;
            playback.voice = ForeverAdventures.id(clip.chapter() + "." + line.voice());
            if (clip.onStart != null) clip.onStart.accept(player);
            var caption = new BookNetwork.Caption(line.speaker(), line.text(), line.ticks());
            if (player.connection.hasChannel(BookNetwork.VoiceCue.TYPE)) {
                PacketDistributor.sendToPlayer(player, new BookNetwork.VoiceCue(playback.voice, caption));
                return false;
            }
            player.playNotifySound(SoundEvent.createVariableRangeEvent(playback.voice), SoundSource.VOICE, .9f, 1);
            if (player.connection.hasChannel(BookNetwork.Caption.TYPE)) PacketDistributor.sendToPlayer(player, caption);
            else {
                player.connection.send(new ClientboundSetTitlesAnimationPacket(0, line.ticks(), 4));
                player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(line.text())));
                player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(line.speaker())));
            }
            return false;
        });
    }

    boolean hasDialogue(ServerPlayer player, int now) {
        var playback = players.get(player.getUUID());
        return playback != null && (!playback.dialogue.isEmpty() || now - playback.until < 0);
    }

    void clear(ServerPlayer player) {
        var playback = players.remove(player.getUUID());
        if (playback == null) return;
        if (playback.score != null) {
            if (player.connection.hasChannel(BookNetwork.ScoreCue.TYPE)) {
                PacketDistributor.sendToPlayer(player, new BookNetwork.ScoreCue(playback.score, true));
            } else stop(player, playback.score, SoundSource.MUSIC);
        }
        if (playback.voice != null) stop(player, playback.voice, SoundSource.VOICE);
        var clear = new BookNetwork.Caption("", "", 0);
        if (player.connection.hasChannel(BookNetwork.VoiceCue.TYPE)) {
            PacketDistributor.sendToPlayer(player, new BookNetwork.VoiceCue(ForeverAdventures.id("silence"), clear));
        } else if (player.connection.hasChannel(BookNetwork.Caption.TYPE)) PacketDistributor.sendToPlayer(player, clear);
    }

    private static void stop(ServerPlayer player, ResourceLocation sound, SoundSource source) {
        player.connection.send(new ClientboundStopSoundPacket(sound, source));
    }
}
