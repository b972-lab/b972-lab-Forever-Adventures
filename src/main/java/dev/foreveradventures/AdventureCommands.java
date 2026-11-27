package dev.foreveradventures;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

final class AdventureCommands {
    private static final SimpleCommandExceptionType UNAVAILABLE = error("Adventure engine unavailable. Check the server log.");
    private static final SimpleCommandExceptionType NO_SESSION = error("Unknown session.");
    private static final SimpleCommandExceptionType NO_CHAPTER = error("Unknown chapter.");
    private static final SimpleCommandExceptionType INVALID_OBJECTIVE = error("Objective number is out of range or the session is unavailable.");

    static void register(RegisterCommandsEvent event) {
        var root = Commands.literal("fa")
            .then(Commands.literal("journal").executes(ctx -> {
                var service = service(ctx);
                return output(ctx, service.play.journal(ctx.getSource().getPlayerOrException()));
            }))
            .then(Commands.literal("leave").executes(ctx -> {
                var service = service(ctx);
                return output(ctx, service.leave(ctx.getSource().getPlayerOrException())
                    ? "Visit ended. Reopen the book to resume."
                    : "No visit could be ended.");
            }))
            .then(Commands.literal("trophies").executes(ctx -> {
                var service = service(ctx);
                var profile = service.state().profiles.get(ctx.getSource().getPlayerOrException().getUUID());
                if (profile == null || profile.trophies.isEmpty()) return output(ctx, "Your trophy collection is empty.");
                output(ctx, "Adventure trophies");
                for (String id : profile.trophies) {
                    var chapter = service.chapters().get(id);
                    output(ctx, chapter == null ? id : chapter.scenario().trophy());
                }
                return profile.trophies.size();
            }))
            .then(Commands.literal("cinematics").executes(ctx -> {
                var service = service(ctx);
                var player = ctx.getSource().getPlayerOrException();
                var profile = service.state().profiles.computeIfAbsent(player.getUUID(), ignored -> new AdventureJournal.Profile());
                profile.cinematics = !profile.cinematics;
                if (!service.commit()) throw UNAVAILABLE.create();
                if (!profile.cinematics) service.cinematics.stop(player);
                return output(ctx, "Cinematic camera " + (profile.cinematics ? "enabled." : "disabled."));
            }))
            .then(Commands.literal("markers").executes(ctx -> {
                var service = service(ctx);
                UUID id = ctx.getSource().getPlayerOrException().getUUID();
                var profile = profile(service, id);
                profile.markers = !profile.markers;
                if (!service.commit()) throw UNAVAILABLE.create();
                return output(ctx, "Objective markers " + (profile.markers ? "enabled." : "disabled."));
            }));

        var admin = Commands.literal("admin").requires(source -> source.hasPermission(2))
            .then(Commands.literal("list").executes(ctx -> {
                var service = service(ctx);
                output(ctx, service.state().sessions.size() + "/" + service.limit() + " sessions");
                for (var session : service.state().sessions.values()) {
                    output(ctx, "#" + session.slot + " " + session.chapter + " " + session.stage + " " + session.difficulty.label
                        + " objective " + (session.objective + 1) + " · " + session.members.size() + " registered");
                }
                return service.state().sessions.size();
            }))
            .then(Commands.literal("validate").executes(ctx -> {
                try {
                    int count = AdventureCatalog.load(ctx.getSource().getServer()).latest().size();
                    return output(ctx, count + " chapter definitions passed server validation.");
                } catch (IOException exception) { throw error(exception.getMessage()).create(); }
            }))
            .then(Commands.literal("reload").executes(ctx -> {
                try { return output(ctx, "Loaded " + service(ctx).reload() + " compatible chapter definitions."); }
                catch (IOException exception) { throw error(exception.getMessage()).create(); }
            }))
            .then(Commands.literal("diagnose").executes(ctx -> {
                var service = service(ctx);
                output(ctx, "Adventure dimension " + service.level().dimension().location() + ", chapters " + service.chapters().size()
                    + ", next slot " + service.state().nextSlot + ", durable visits " + service.state().visits.size());
                output(ctx, service.budgets());
                output(ctx, service.equipment.summary());
                if (service.failure() != null) output(ctx, "Journal or runtime error · " + service.failure());
                for (var session : service.state().sessions.values()) {
                    if (service.compatible(session) == null) output(ctx, "Session " + session.slot + " requires revision " + session.revision);
                }
                return 1;
            }))
            .then(Commands.literal("reset").then(slot().executes(ctx -> {
                var service = service(ctx);
                var session = session(ctx, service);
                if (service.compatible(session) == null) throw error("Restore the pinned chapter revision before resetting this session.").create();
                service.reset(session);
                if (service.failure() != null) throw UNAVAILABLE.create();
                return output(ctx, "Session " + session.slot + " queued for extraction and cleanup.");
            })))
            .then(Commands.literal("extract").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                if (!service(ctx).leave(EntityArgument.getPlayer(ctx, "player"))) throw error("No visit could be ended.").create();
                return output(ctx, "Visit ended.");
            })))
            .then(Commands.literal("objective").then(slot().then(Commands.argument("index", IntegerArgumentType.integer(1, 64)).executes(ctx -> {
                var service = service(ctx);
                var session = session(ctx, service);
                var chapter = service.compatible(session);
                int index = IntegerArgumentType.getInteger(ctx, "index") - 1;
                if (chapter == null || index >= chapter.scenario().goals().size() || index < session.objective
                    || session.stage != AdventureJournal.Stage.READY) throw INVALID_OBJECTIVE.create();
                session.objective = index;
                session.progress = 0;
                session.flags.clear();
                service.play.dirty(session.slot);
                if (!service.commit()) throw UNAVAILABLE.create();
                return output(ctx, "Active objective set to " + chapter.scenario().goals().get(index).title());
            }))))
            .then(Commands.literal("progress").then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(ctx -> {
                var service = service(ctx);
                for (var gameProfile : GameProfileArgument.getGameProfiles(ctx, "player")) {
                    var profile = service.state().profiles.get(gameProfile.getId());
                    String progress = profile == null ? "No progress recorded." : "Completed " + profile.completed + " · Trophies "
                        + profile.trophies + " · Access overrides " + profile.access;
                    output(ctx, gameProfile.getName() + " · " + progress);
                }
                return 1;
            })))
            .then(chapterChange("grant", (profile, id) -> profile.completed.add(id)))
            .then(chapterChange("revoke", (profile, id) -> profile.completed.remove(id)))
            .then(chapterChange("unlock", (profile, id) -> !Boolean.TRUE.equals(profile.access.put(id, true))))
            .then(chapterChange("lock", (profile, id) -> !Boolean.FALSE.equals(profile.access.put(id, false))))
            .then(chapterChange("default-access", (profile, id) -> profile.access.remove(id) != null));
        event.getDispatcher().register(root.then(admin));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> chapterChange(String command, ProfileChange change) {
        return Commands.literal(command).then(Commands.argument("player", GameProfileArgument.gameProfile())
            .then(Commands.argument("chapter", StringArgumentType.word()).suggests((ctx, suggestions) -> {
                var service = AdventureEvents.sessions(ctx.getSource().getServer());
                return SharedSuggestionProvider.suggest(service == null ? java.util.Set.of() : service.chapters().keySet(), suggestions);
            }).executes(ctx -> {
                var service = service(ctx);
                String id = StringArgumentType.getString(ctx, "chapter");
                if (!service.chapters().containsKey(id)) throw NO_CHAPTER.create();
                int changes = 0;
                for (var gameProfile : GameProfileArgument.getGameProfiles(ctx, "player")) {
                    if (change.apply(profile(service, gameProfile.getId()), id)) changes++;
                }
                if (!service.commit()) throw UNAVAILABLE.create();
                return output(ctx, "Updated " + changes + " player records.");
            })));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Integer> slot() {
        return Commands.argument("session", IntegerArgumentType.integer(1, AdventureSessions.LAST_SLOT)).suggests((ctx, builder) -> {
            var service = AdventureEvents.sessions(ctx.getSource().getServer());
            var values = service == null ? java.util.stream.Stream.<String>empty() :
                service.state().sessions.keySet().stream().map(Object::toString);
            return SharedSuggestionProvider.suggest(values, builder);
        });
    }

    private static AdventureJournal.Session session(CommandContext<CommandSourceStack> ctx, AdventureSessions service) throws CommandSyntaxException {
        var session = service.state().sessions.get(IntegerArgumentType.getInteger(ctx, "session"));
        if (session == null) throw NO_SESSION.create();
        return session;
    }

    private static AdventureSessions service(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var service = AdventureEvents.sessions(ctx.getSource().getServer());
        if (service == null) throw UNAVAILABLE.create();
        return service;
    }

    private static AdventureJournal.Profile profile(AdventureSessions service, UUID id) {
        return service.state().profiles.computeIfAbsent(id, ignored -> new AdventureJournal.Profile());
    }

    private static SimpleCommandExceptionType error(String message) {
        return new SimpleCommandExceptionType(Component.literal(message));
    }

    private static int output(CommandContext<CommandSourceStack> ctx, String message) {
        ctx.getSource().sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    @FunctionalInterface
    private interface ProfileChange {
        boolean apply(AdventureJournal.Profile profile, String id);
    }

    private AdventureCommands() {}
}
