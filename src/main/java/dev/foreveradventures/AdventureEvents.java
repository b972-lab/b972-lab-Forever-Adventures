package dev.foreveradventures;

import java.io.IOException;
import java.util.IdentityHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

final class AdventureEvents {
    private static final Map<MinecraftServer, AdventureSessions> SESSIONS = new IdentityHashMap<>();

    static AdventureSessions sessions(MinecraftServer server) {
        return SESSIONS.get(server);
    }

    static void onStart(ServerStartedEvent event) {
        try {
            SESSIONS.put(event.getServer(), new AdventureSessions(event.getServer()));
        } catch (IOException | RuntimeException exception) {
            ForeverAdventures.LOG.error("Adventure engine could not start", exception);
        }
    }

    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            var sessions = sessions(player.getServer());
            if (sessions != null) sessions.login(player);
            else AdventureInventory.restore(player, null);
        }
    }

    static void dimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom().equals(AdventureSessions.DIMENSION)
            && !event.getTo().equals(AdventureSessions.DIMENSION)
            && event.getEntity() instanceof ServerPlayer player) {
            var service = sessions(player.getServer());
            if (service != null) {
                service.cinematics.stop(player);
                service.shop.invalidate(player);
                service.audio.clear(player);
            }
            AdventureInventory.restore(player, service == null ? null : service.equipment);
        }
    }

    static void travel(EntityTravelToDimensionEvent event) {
        boolean from = inAdventure(event.getEntity().level());
        boolean to = event.getDimension().equals(AdventureSessions.DIMENSION);
        if (from == to) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            var service = sessions(player.getServer());
            if (service != null && service.transitAllowed(player, event.getDimension())) return;
        }
        event.setCanceled(true);
    }

    static void restrictedPickup(ItemEntityPickupEvent.Pre event) {
        if (event.getPlayer() instanceof ServerPlayer player && AdventureInventory.pending(player)) {
            event.setCanPickup(TriState.FALSE);
        }
    }

    static void restrictedToss(ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && AdventureInventory.pending(player)) {
            event.setCanceled(true);
        }
    }

    static void restrictedMenu(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player && AdventureInventory.pending(player)
            && player.containerMenu == event.getContainer() && player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
    }

    static void restrictedGameMode(PlayerEvent.PlayerChangeGameModeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && inAdventure(player.level())
            && AdventureInventory.pending(player) && event.getNewGameMode() != GameType.ADVENTURE) {
            event.setCanceled(true);
        }
    }

    private static final Map<MinecraftServer, Portals> PORTALS = new IdentityHashMap<>();

    static Portals portals(MinecraftServer server) {
        return PORTALS.computeIfAbsent(server, ignored -> new Portals());
    }

    static void tick(ServerTickEvent.Post event) {
        var sessions = sessions(event.getServer());
        if (sessions == null) return;
        if (sessions.failure() != null) {
            Portals portals = PORTALS.get(event.getServer());
            if (portals != null) portals.close();
            return;
        }
        try {
            sessions.tick();
            Portals portals = PORTALS.get(event.getServer());
            if (portals != null) {
                if (sessions.failure() == null) portals.tick();
                else portals.close();
            }
        } catch (RuntimeException exception) {
            sessions.pause(exception);
        }
    }

    static void onStopping(ServerStoppingEvent event) {
        var service = sessions(event.getServer());
        if (service != null && service.level() != null && service.failure() == null) service.play.flushResidents();
    }

    static void onStop(ServerStoppedEvent event) {
        SESSIONS.remove(event.getServer());
        Portals portals = PORTALS.remove(event.getServer());
        if (portals != null) portals.close();
    }

    static void onEntityLoad(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !event.loadedFromDisk()) return;
        if (event.getEntity().getTags().contains(Portals.NPC_TAG)) event.setCanceled(true);
        if (AdventurePlay.combatShot(event.getEntity()) || inAdventure(event.getLevel()) && AdventurePlay.owned(event.getEntity())
            && event.getEntity().getTags().contains(AdventureResidents.VIRTUAL)) event.setCanceled(true);
        if (inAdventure(event.getLevel()) && AdventurePlay.owned(event.getEntity())) {
            var service = sessions(event.getLevel().getServer());
            if (service != null && !service.play.validOwned(event.getEntity())) event.setCanceled(true);
        }
    }

    private static boolean inAdventure(Level level) {
        return level.dimension().equals(AdventureSessions.DIMENSION);
    }

    static void interactBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!inAdventure(event.getLevel())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            var service = sessions(player.getServer());
            if (service != null) service.play.block(player, event.getPos());
        }
    }

    static void interactEntity(PlayerInteractEvent.EntityInteract event) {
        if (!inAdventure(event.getLevel()) && !event.getTarget().getTags().contains(Portals.NPC_TAG)) return;
        event.setCanceled(true);
        if (inAdventure(event.getLevel()) && (!(event.getTarget() instanceof AdventureNpc actor) || actor.combatant())) {
            // Fall through to held-item use so a player can raise a shield or draw a bow while aiming at an enemy.
            event.setCancellationResult(InteractionResult.PASS);
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            var service = sessions(player.getServer());
            if (service != null) service.play.actor(player, event.getTarget());
        }
    }

    static void breakBlock(BlockEvent.BreakEvent event) {
        if (inAdventure(event.getPlayer().level())) event.setCanceled(true);
    }

    static void placeBlock(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && inAdventure(level)) event.setCanceled(true);
    }

    static void explosion(ExplosionEvent.Start event) {
        if (inAdventure(event.getLevel())) event.setCanceled(true);
    }

    static void mobGrief(net.neoforged.neoforge.event.entity.EntityMobGriefingEvent event) {
        if (inAdventure(event.getEntity().level()) && AdventurePlay.owned(event.getEntity())) event.setCanGrief(false);
    }

    static void damage(LivingIncomingDamageEvent event) {
        if (!inAdventure(event.getEntity().level())) return;
        Entity attacker = event.getSource().getEntity();
        Entity direct = event.getSource().getDirectEntity();
        if (attacker == null && event.getSource().getDirectEntity() instanceof Projectile projectile) attacker = projectile.getOwner();
        if (direct != null && AdventurePlay.combatShot(direct)
            && (!(attacker instanceof AdventureNpc npc) || !allowsCombatShot(npc, event.getEntity()))) {
            event.setCanceled(true);
            return;
        }
        if (attacker instanceof AdventureNpc npc && npc.combat() != null
            && (!npc.combat().canUse() || !npc.combat().allows(event.getEntity()))) {
            event.setCanceled(true);
            return;
        }
        if (attacker instanceof ServerPlayer player) {
            var service = sessions(player.getServer());
            var session = service == null ? null : service.current(player);
            if (event.getEntity() instanceof ServerPlayer || session == null || AdventurePlay.slot(event.getEntity()) != session.slot) {
                event.setCanceled(true);
            }
        }
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer damaged) {
            var service = sessions(damaged.getServer());
            if (service != null && service.cinematics.playing(damaged)) {
                event.setCanceled(true);
                service.cinematics.stop(damaged);
            }
        }
    }

    private static boolean allowsCombatShot(AdventureNpc npc, Entity target) {
        if (npc.combat() != null) return npc.combat().canUse() && npc.combat().allows(target);
        if (!npc.scriptedBoss() || !(target instanceof ServerPlayer player)) return false;
        var service = sessions(player.getServer());
        var session = service == null ? null : service.current(player);
        return session != null && session.slot == AdventurePlay.slot(npc) && service.play.activeEnemy(npc);
    }

    static void death(LivingDeathEvent event) {
        if (!inAdventure(event.getEntity().level())) return;
        var service = sessions(event.getEntity().getServer());
        if (event.getEntity() instanceof ServerPlayer player) {
            event.setCanceled(true);
            player.setHealth(player.getMaxHealth());
            player.removeAllEffects();
            player.clearFire();
            var session = service == null ? null : service.current(player);
            var chapter = session == null ? null : service.compatible(session);
            if (chapter != null) {
                AdventurePlay.checkpoint(player, session, chapter);
                player.displayClientMessage(net.minecraft.network.chat.Component.literal("Returned to your checkpoint"), true);
            } else if (service != null) service.login(player);
        } else if (service != null && AdventurePlay.owned(event.getEntity()) && !service.play.defeated(event.getEntity())) {
            event.setCanceled(true);
            event.getEntity().setHealth(1);
        }
    }

    static void drops(LivingDropsEvent event) {
        if (inAdventure(event.getEntity().level()) && AdventurePlay.owned(event.getEntity())) event.setCanceled(true);
    }

    static void experience(LivingExperienceDropEvent event) {
        if (inAdventure(event.getEntity().level()) && AdventurePlay.owned(event.getEntity())) event.setDroppedExperience(0);
    }

    private AdventureEvents() {}
}
