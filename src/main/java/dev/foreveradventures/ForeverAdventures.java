package dev.foreveradventures;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(ForeverAdventures.ID)
public final class ForeverAdventures {
    public static final String ID = "forever_adventures";
    public static final Logger LOG = LogUtils.getLogger();

    public ForeverAdventures(IEventBus bus) {
        AdventureControl.BLOCKS.register(bus);
        LivingBook.BLOCKS.register(bus);
        LivingBook.ITEMS.register(bus);
        LivingBook.ENTITIES.register(bus);
        AdventureNpc.TYPES.register(bus);
        bus.addListener(AdventureNpc::attributes);
        bus.addListener(BookNetwork::register);
        bus.addListener(AdventureEquipment::register);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::onStart);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::onLogin);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::dimensionChange);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AdventureEvents::travel);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AdventureEvents::restrictedPickup);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AdventureEvents::restrictedToss);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AdventureEvents::restrictedMenu);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AdventureEvents::restrictedGameMode);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::tick);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::onStopping);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::onStop);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::onEntityLoad);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::interactBlock);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::interactEntity);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::breakBlock);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::placeBlock);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::explosion);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AdventureEvents::mobGrief);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::damage);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::death);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::drops);
        NeoForge.EVENT_BUS.addListener(AdventureEvents::experience);
        NeoForge.EVENT_BUS.addListener(AdventureCommands::register);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
