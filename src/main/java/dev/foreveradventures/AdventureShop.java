package dev.foreveradventures;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

final class AdventureShop {
    static final int MAX_TRADES = 6;
    private static final int TIMEOUT = 1200;
    private static final String STOCK = "ForeverAdventuresTradeStock";
    private final AdventureSessions sessions;
    private final Map<UUID, Offer> offers = new HashMap<>();

    record Trade(String id, String cost, int price, String reward, int count, int stock) {}
    record Definition(List<Trade> trades, int firstObjective) {}
    private record Offer(UUID nonce, int expires, int slot, int objective, String chapter,
                         Scenario.Actor actor, Entity entity) {}

    AdventureShop(AdventureSessions sessions) { this.sessions = sessions; }

    static void validate(Definition shop, int goals) throws IOException {
        if (shop == null) return;
        AdventureCatalog.require(shop.trades != null && !shop.trades.isEmpty() && shop.trades.size() <= MAX_TRADES
            && shop.firstObjective >= 0 && shop.firstObjective < goals, "Invalid merchant definition");
        var ids = new HashSet<String>();
        for (var trade : shop.trades) {
            AdventureCatalog.require(trade != null && Scenario.key(trade.id) && ids.add(trade.id)
                && trade.stock >= 1 && trade.stock <= 64, "Invalid trade ID or stock");
            ItemStack cost = stack(trade.cost, trade.price);
            ItemStack reward = stack(trade.reward, trade.count);
            AdventureCatalog.require(!cost.isEmpty() && !reward.isEmpty() && !cost.is(reward.getItem()), "Invalid merchant item or amount");
        }
    }

    private static ItemStack stack(String identifier, int count) {
        if (identifier == null || count < 1 || count > 99) return ItemStack.EMPTY;
        ResourceLocation id = ResourceLocation.tryParse(identifier);
        if (id == null || !id.getNamespace().equals("minecraft")) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        var result = new ItemStack(item, count);
        return count <= result.getMaxStackSize() ? result : ItemStack.EMPTY;
    }

    void open(ServerPlayer player, AdventureJournal.Session session, Scenario.Actor actor, Entity entity) {
        if (!player.connection.hasChannel(BookNetwork.ShopView.TYPE)) {
            AdventureSessions.say(player, "Update your Forever Adventures client to trade here.");
            return;
        }
        if (session.objective < actor.shop().firstObjective) {
            AdventureSessions.say(player, "This trader will open after the current task.");
            return;
        }
        var offer = new Offer(UUID.randomUUID(), player.getServer().getTickCount() + TIMEOUT, session.slot, session.objective,
            session.chapter, actor, entity);
        offers.put(player.getUUID(), offer);
        send(player, offer, "");
    }

    void buy(ServerPlayer player, BookNetwork.BuyTrade message) {
        Offer offer = offers.get(player.getUUID());
        if (offer == null || !offer.nonce.equals(message.nonce())) return;
        if (!valid(player, offer)) {
            invalidate(player);
            return;
        }
        if (message.index() < 0 || message.index() >= offer.actor.shop().trades.size()) return;
        Trade trade = offer.actor.shop().trades.get(message.index());
        int used = used(player, offer, trade);
        String status;
        if (used >= trade.stock) status = "This trade is sold out.";
        else {
            var inventory = player.getInventory();
            var replacement = exchange(inventory.items, stack(trade.cost, trade.price), stack(trade.reward, trade.count));
            status = replacement.message;
            if (replacement.items != null) {
                // The cost, result and stock all change on the server thread and save in the same player NBT.
                for (int i = 0; i < replacement.items.size(); i++) inventory.items.set(i, replacement.items.get(i));
                var data = player.getPersistentData().getCompound(STOCK);
                data.putInt(stockKey(offer, trade), used + 1);
                player.getPersistentData().put(STOCK, data);
                inventory.setChanged();
                player.inventoryMenu.broadcastChanges();
                player.playNotifySound(SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, .55f, 1);
            }
        }
        // An application-level replay cannot reuse the previous request token.
        Offer renewed = new Offer(UUID.randomUUID(), offer.expires, offer.slot, offer.objective, offer.chapter, offer.actor, offer.entity);
        offers.put(player.getUUID(), renewed);
        send(player, renewed, status);
    }

    record Exchange(List<ItemStack> items, String message) {}

    static Exchange exchange(List<ItemStack> current, ItemStack cost, ItemStack reward) {
        var inventory = current.stream().map(item -> new TradePlan.Slot(item.getCount(), item.getMaxStackSize(),
            ItemStack.isSameItemSameComponents(item, cost), ItemStack.isSameItemSameComponents(item, reward))).toList();
        var plan = TradePlan.exchange(inventory, cost.getCount(), reward.getCount(), reward.getMaxStackSize());
        if (plan.counts() == null) return new Exchange(null, plan.message());
        var next = new ArrayList<ItemStack>(current.size());
        for (int i = 0; i < current.size(); i++) {
            ItemStack before = current.get(i);
            int count = plan.counts()[i];
            if (count == 0) next.add(ItemStack.EMPTY);
            else if (plan.replaced()[i]) next.add(reward.copyWithCount(count));
            else next.add(before.copyWithCount(count));
        }
        return new Exchange(next, plan.message());
    }

    void tick(int now) {
        if (now % 10 != 0) return;
        for (UUID id : List.copyOf(offers.keySet())) {
            var player = sessions.level().getPlayerByUUID(id);
            if (!(player instanceof ServerPlayer target)) offers.remove(id);
            else if (!valid(target, offers.get(id))) invalidate(target);
        }
    }

    private boolean valid(ServerPlayer player, Offer offer) {
        var session = sessions.current(player);
        return player.isAlive() && !player.isSpectator() && sessions.failure() == null && session != null
            && session.stage == AdventureJournal.Stage.READY && session.slot == offer.slot && session.objective == offer.objective
            && player.getServer().getTickCount() - offer.expires < 0 && !offer.entity.isRemoved()
            && offer.entity.level() == player.level() && player.distanceToSqr(offer.entity) <= 36;
    }

    void invalidate(ServerPlayer player) {
        if (offers.remove(player.getUUID()) != null && player.connection.hasChannel(BookNetwork.ShopView.TYPE)) {
            PacketDistributor.sendToPlayer(player, new BookNetwork.ShopView(new UUID(0, 0), "", List.of(), ""));
        }
    }

    private static String stockKey(Offer offer, Trade trade) {
        return offer.chapter + "/" + offer.actor.id() + "/" + trade.id;
    }

    private static int used(ServerPlayer player, Offer offer, Trade trade) {
        CompoundTag data = player.getPersistentData().getCompound(STOCK);
        return Math.clamp(data.getInt(stockKey(offer, trade)), 0, trade.stock);
    }

    private static void send(ServerPlayer player, Offer offer, String status) {
        var trades = offer.actor.shop().trades.stream().map(trade ->
            new BookNetwork.TradeView(stack(trade.cost, trade.price), stack(trade.reward, trade.count),
                trade.stock - used(player, offer, trade))).toList();
        PacketDistributor.sendToPlayer(player, new BookNetwork.ShopView(offer.nonce, offer.actor.name(), trades, status));
    }
}
