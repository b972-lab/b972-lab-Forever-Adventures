package dev.foreveradventures;

import java.util.List;

final class TradePlan {
    record Slot(int count, int maximum, boolean pays, boolean receives) {}
    record Result(int[] counts, boolean[] replaced, String message) {}

    static Result exchange(List<Slot> slots, int price, int amount, int rewardCapacity) {
        boolean[] replaced = new boolean[slots.size()];
        int[] counts = slots.stream().mapToInt(Slot::count).toArray();
        for (int i = 0; i < counts.length && price > 0; i++) {
            if (!slots.get(i).pays) continue;
            int paid = Math.min(counts[i], price);
            counts[i] -= paid;
            price -= paid;
        }
        if (price != 0) return new Result(null, null, "You do not have the required plain items in your inventory.");
        for (int i = 0; i < counts.length && amount > 0; i++) {
            if (!slots.get(i).receives) continue;
            int added = Math.min(Math.max(0, slots.get(i).maximum - counts[i]), amount);
            counts[i] += added;
            amount -= added;
        }
        for (int i = 0; i < counts.length && amount > 0; i++) {
            if (counts[i] != 0) continue;
            int added = Math.min(rewardCapacity, amount);
            counts[i] = added;
            replaced[i] = true;
            amount -= added;
        }
        return amount == 0 ? new Result(counts, replaced, "Trade completed.") : new Result(null, null, "Make room for the result.");
    }

    private TradePlan() {}
}
