package dev.foreveradventures;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class BookNetwork {
    static final int CHAPTER_LIMIT = 128;
    static Consumer<List<Entry>> showCatalog = entries -> {};
    static Consumer<Caption> showCaption = caption -> {};
    static Consumer<Cutscene> showCutscene = message -> {};
    static Consumer<Timeline> showTimeline = message -> {};
    static Consumer<Objective> showObjective = message -> {};
    static Consumer<Atmosphere> showAtmosphere = message -> {};
    static Consumer<ScoreCue> playScore = message -> {};
    static Consumer<VoiceCue> playVoice = message -> {};
    static Consumer<ShopView> showShop = view -> {};

    enum Status { AVAILABLE, LOCKED, ACTIVE, COMPLETED }

    record Entry(String id, String title, String summary, ResourceLocation artwork, Status status) {
        static Entry read(RegistryFriendlyByteBuf buf) {
            return new Entry(buf.readUtf(64), buf.readUtf(100), buf.readUtf(600), buf.readResourceLocation(), buf.readEnum(Status.class));
        }

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(id, 64);
            buf.writeUtf(title, 100);
            buf.writeUtf(summary, 600);
            buf.writeResourceLocation(artwork);
            buf.writeEnum(status);
        }
    }

    record Catalog(List<Entry> entries) implements CustomPacketPayload {
        static final Type<Catalog> TYPE = new Type<>(ForeverAdventures.id("catalog"));
        static final StreamCodec<RegistryFriendlyByteBuf, Catalog> CODEC = StreamCodec.of(
            (buf, message) -> {
                buf.writeVarInt(message.entries.size());
                message.entries.forEach(entry -> entry.write(buf));
            },
            buf -> {
                int count = buf.readVarInt();
                if (count < 0 || count > CHAPTER_LIMIT) throw new IllegalArgumentException("Invalid chapter count");
                List<Entry> entries = new ArrayList<>(count);
                for (int i = 0; i < count; i++) entries.add(Entry.read(buf));
                return new Catalog(List.copyOf(entries));
            }
        );

        @Override public Type<Catalog> type() { return TYPE; }
    }

    record Select(String chapter, Difficulty difficulty) implements CustomPacketPayload {
        static final Type<Select> TYPE = new Type<>(ForeverAdventures.id("select"));
        static final StreamCodec<RegistryFriendlyByteBuf, Select> CODEC = StreamCodec.of(
            (buf, message) -> {
                buf.writeUtf(message.chapter, 64);
                buf.writeEnum(message.difficulty);
            },
            buf -> new Select(buf.readUtf(64), buf.readEnum(Difficulty.class))
        );

        @Override public Type<Select> type() { return TYPE; }
    }

    record Caption(String speaker, String line, int ticks) implements CustomPacketPayload {
        static final Type<Caption> TYPE = new Type<>(ForeverAdventures.id("caption"));
        static final StreamCodec<RegistryFriendlyByteBuf, Caption> CODEC = StreamCodec.of(
            (buf, message) -> {
                buf.writeUtf(message.speaker, 60);
                buf.writeUtf(message.line, 300);
                buf.writeVarInt(message.ticks);
            },
            buf -> new Caption(buf.readUtf(60), buf.readUtf(300), buf.readVarInt())
        );

        @Override public Type<Caption> type() { return TYPE; }
    }

    record Cutscene(List<AdventureCinematics.Frame> frames) implements CustomPacketPayload {
        static final Type<Cutscene> TYPE = new Type<>(ForeverAdventures.id("cutscene"));
        static final StreamCodec<RegistryFriendlyByteBuf, Cutscene> CODEC = StreamCodec.of(
            (buf, message) -> {
                buf.writeVarInt(message.frames.size());
                for (var frame : message.frames) {
                    buf.writeVarInt(frame.tick());
                    buf.writeDouble(frame.x());
                    buf.writeDouble(frame.y());
                    buf.writeDouble(frame.z());
                    buf.writeFloat(frame.yaw());
                    buf.writeFloat(frame.pitch());
                }
            },
            buf -> {
                int size = buf.readVarInt();
                if (size < 0 || size == 1 || size > AdventureCinematics.MAX_FRAMES) throw new IllegalArgumentException("Invalid cinematic");
                List<AdventureCinematics.Frame> frames = new ArrayList<>(size);
                int previous = -1;
                for (int i = 0; i < size; i++) {
                    var frame = new AdventureCinematics.Frame(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readFloat(), buf.readFloat());
                    if (!frame.valid() || frame.tick() <= previous) throw new IllegalArgumentException("Invalid frame");
                    frames.add(frame);
                    previous = frame.tick();
                }
                return new Cutscene(List.copyOf(frames));
            }
        );
        @Override public Type<Cutscene> type() { return TYPE; }
    }

    record Timeline(List<AdventureCinematics.Frame> frames, int bars, int fade,
                    java.util.Map<String,Integer> actors) implements CustomPacketPayload {
        static final Type<Timeline> TYPE = new Type<>(ForeverAdventures.id("timeline"));
        static final StreamCodec<RegistryFriendlyByteBuf, Timeline> CODEC = StreamCodec.of(
            (buf, packet) -> {
                Cutscene.CODEC.encode(buf, new Cutscene(packet.frames));
                buf.writeByte(packet.bars);
                buf.writeByte(packet.fade);
                for (var frame : packet.frames) {
                    buf.writeFloat(frame.fov() == null ? 0 : frame.fov());
                    buf.writeUtf(frame.easing() == null ? "" : frame.easing(), 12);
                    buf.writeUtf(frame.track() == null ? "" : frame.track(), 64);
                }
                buf.writeByte(packet.actors.size());
                packet.actors.forEach((key, id) -> {
                    buf.writeUtf(key, 64);
                    buf.writeVarInt(id);
                });
            },
            buf -> {
                var base = Cutscene.CODEC.decode(buf);
                int bars = buf.readUnsignedByte(), fade = buf.readUnsignedByte();
                if (bars > 22 || fade > 24) throw new IllegalArgumentException("Invalid timeline presentation");
                List<AdventureCinematics.Frame> frames = new ArrayList<>();
                for (var point : base.frames) {
                    float fov = buf.readFloat();
                    String easing = buf.readUtf(12), track = buf.readUtf(64);
                    var frame = new AdventureCinematics.Frame(point.tick(), point.x(), point.y(), point.z(), point.yaw(),
                        point.pitch(), fov == 0 ? null : fov, easing.isEmpty() ? null : easing, track.isEmpty() ? null : track);
                    if (!frame.valid()) throw new IllegalArgumentException("Invalid enhanced camera frame");
                    frames.add(frame);
                }
                var actors = new java.util.HashMap<String,Integer>();
                int count = buf.readUnsignedByte();
                if (count > AdventureCinematics.MAX_FRAMES) throw new IllegalArgumentException("Too many camera targets");
                for (int i = 0; i < count; i++) actors.put(buf.readUtf(64), buf.readVarInt());
                return new Timeline(List.copyOf(frames), bars, fade, java.util.Map.copyOf(actors));
            }
        );
        @Override public Type<Timeline> type() { return TYPE; }
    }

    record SkipScene() implements CustomPacketPayload {
        static final Type<SkipScene> TYPE = new Type<>(ForeverAdventures.id("skip_scene"));
        static final StreamCodec<RegistryFriendlyByteBuf, SkipScene> CODEC = StreamCodec.unit(new SkipScene());
        @Override public Type<SkipScene> type() { return TYPE; }
    }

    record Objective(String title, String hint) implements CustomPacketPayload {
        static final Type<Objective> TYPE = new Type<>(ForeverAdventures.id("objective"));
        static final StreamCodec<RegistryFriendlyByteBuf, Objective> CODEC = StreamCodec.of(
            (buf, message) -> { buf.writeUtf(message.title, 180); buf.writeUtf(message.hint, 260); },
            buf -> new Objective(buf.readUtf(180), buf.readUtf(260))
        );
        @Override public Type<Objective> type() { return TYPE; }
    }

    record Atmosphere(int color, float near, float far) implements CustomPacketPayload {
        static final Type<Atmosphere> TYPE = new Type<>(ForeverAdventures.id("atmosphere"));
        static final StreamCodec<RegistryFriendlyByteBuf, Atmosphere> CODEC = StreamCodec.of(
            (buf, value) -> { buf.writeInt(value.color); buf.writeFloat(value.near); buf.writeFloat(value.far); },
            buf -> new Atmosphere(buf.readInt(), buf.readFloat(), buf.readFloat())
        );
        @Override public Type<Atmosphere> type() { return TYPE; }
    }

    record ScoreCue(ResourceLocation track, boolean ending) implements CustomPacketPayload {
        static final Type<ScoreCue> TYPE = new Type<>(ForeverAdventures.id("score_cue"));
        static final StreamCodec<RegistryFriendlyByteBuf, ScoreCue> CODEC = StreamCodec.of(
            (buf, value) -> { buf.writeResourceLocation(value.track); buf.writeBoolean(value.ending); },
            buf -> new ScoreCue(buf.readResourceLocation(), buf.readBoolean())
        );
        @Override public Type<ScoreCue> type() { return TYPE; }
    }

    record VoiceCue(ResourceLocation sound, Caption caption) implements CustomPacketPayload {
        static final Type<VoiceCue> TYPE = new Type<>(ForeverAdventures.id("voice_cue"));
        static final StreamCodec<RegistryFriendlyByteBuf, VoiceCue> CODEC = StreamCodec.of(
            (buffer, message) -> {
                buffer.writeResourceLocation(message.sound);
                Caption.CODEC.encode(buffer, message.caption);
            },
            buffer -> new VoiceCue(buffer.readResourceLocation(), Caption.CODEC.decode(buffer))
        );
        @Override public Type<VoiceCue> type() { return TYPE; }
    }

    record TradeView(ItemStack cost, ItemStack result, int remaining) {
        void write(RegistryFriendlyByteBuf buf) {
            ItemStack.STREAM_CODEC.encode(buf, cost);
            ItemStack.STREAM_CODEC.encode(buf, result);
            buf.writeVarInt(remaining);
        }

        static TradeView read(RegistryFriendlyByteBuf buf) {
            return new TradeView(ItemStack.STREAM_CODEC.decode(buf), ItemStack.STREAM_CODEC.decode(buf), buf.readVarInt());
        }
    }

    record ShopView(UUID nonce, String merchant, List<TradeView> trades, String status) implements CustomPacketPayload {
        static final Type<ShopView> TYPE = new Type<>(ForeverAdventures.id("shop_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, ShopView> CODEC = StreamCodec.of(
            (buf, message) -> {
                buf.writeUUID(message.nonce);
                buf.writeUtf(message.merchant, 80);
                buf.writeVarInt(message.trades.size());
                message.trades.forEach(trade -> trade.write(buf));
                buf.writeUtf(message.status, 120);
            },
            buf -> {
                UUID token = buf.readUUID();
                String title = buf.readUtf(80);
                int count = buf.readVarInt();
                if (count < 0 || count > AdventureShop.MAX_TRADES) throw new IllegalArgumentException("Invalid trade count");
                var trades = new ArrayList<TradeView>(count);
                for (int i = 0; i < count; i++) trades.add(TradeView.read(buf));
                return new ShopView(token, title, List.copyOf(trades), buf.readUtf(120));
            }
        );
        @Override public Type<ShopView> type() { return TYPE; }
    }

    record BuyTrade(UUID nonce, int index) implements CustomPacketPayload {
        static final Type<BuyTrade> TYPE = new Type<>(ForeverAdventures.id("buy_trade"));
        static final StreamCodec<RegistryFriendlyByteBuf, BuyTrade> CODEC = StreamCodec.of(
            (buf, message) -> {
                buf.writeUUID(message.nonce);
                buf.writeVarInt(message.index);
            },
            buf -> new BuyTrade(buf.readUUID(), buf.readVarInt())
        );
        @Override public Type<BuyTrade> type() { return TYPE; }
    }

    enum Difficulty {
        EASY("Easy"), NORMAL("Normal"), HARD("Hard");

        final String label;

        Difficulty(String label) { this.label = label; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.optional().playToClient(Caption.TYPE, Caption.CODEC, (message, context) -> showCaption.accept(message));
        registrar.optional().playToClient(Cutscene.TYPE, Cutscene.CODEC, (message, context) -> showCutscene.accept(message));
        registrar.optional().playToClient(Timeline.TYPE, Timeline.CODEC, (message, context) -> showTimeline.accept(message));
        registrar.optional().playToClient(Objective.TYPE, Objective.CODEC, (message, context) -> showObjective.accept(message));
        registrar.optional().playToClient(Atmosphere.TYPE, Atmosphere.CODEC, (message, context) -> showAtmosphere.accept(message));
        registrar.optional().playToClient(ScoreCue.TYPE, ScoreCue.CODEC, (message, context) -> playScore.accept(message));
        registrar.optional().playToServer(SkipScene.TYPE, SkipScene.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                var sessions = AdventureEvents.sessions(player.getServer());
                if (sessions != null) sessions.cinematics.stop(player);
            }
        });
        registrar.optional().playToClient(VoiceCue.TYPE, VoiceCue.CODEC, (message, context) -> playVoice.accept(message));
        registrar.optional().playToClient(ShopView.TYPE, ShopView.CODEC, (message, context) -> showShop.accept(message));
        registrar.optional().playToServer(BuyTrade.TYPE, BuyTrade.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                var sessions = AdventureEvents.sessions(player.getServer());
                if (sessions != null) sessions.shop.buy(player, message);
            }
        });
        registrar.playToClient(Catalog.TYPE, Catalog.CODEC, (message, context) -> showCatalog.accept(message.entries()));
        registrar.playToServer(Select.TYPE, Select.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) select(player, message);
        });
    }

    static void open(ServerPlayer player, BlockPos book) {
        var sessions = AdventureEvents.sessions(player.getServer());
        if (sessions == null || sessions.failure() != null) {
            AdventureSessions.say(player, "The adventure engine is unavailable. Contact a server administrator.");
            return;
        }
        PacketDistributor.sendToPlayer(player, new Catalog(sessions.open(player, book)));
    }

    private static void select(ServerPlayer player, Select message) {
        var sessions = AdventureEvents.sessions(player.getServer());
        if (sessions != null) sessions.select(player, message);
    }

    private BookNetwork() {}
}
