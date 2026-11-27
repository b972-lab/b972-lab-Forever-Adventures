package dev.foreveradventures;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class ShopScreen extends Screen {
    private static final int PANEL = 296;
    private BookNetwork.ShopView view;

    ShopScreen(BookNetwork.ShopView initial) {
        super(Component.literal(initial.merchant()));
        view = initial;
    }

    static void receive(BookNetwork.ShopView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (view.trades().isEmpty()) {
            if (minecraft.screen instanceof ShopScreen screen) screen.onClose();
        } else if (minecraft.screen instanceof ShopScreen screen && screen.view.merchant().equals(view.merchant())) {
            screen.view = view;
            screen.clearWidgets();
            screen.init();
        } else if (view.status().isEmpty()) {
            minecraft.setScreen(new ShopScreen(view));
        }
    }

    private int left() { return (width - PANEL) / 2; }
    private int top() { return (height - (54 + view.trades().size() * 23)) / 2; }

    @Override
    protected void init() {
        for (int i = 0; i < view.trades().size(); i++) {
            int index = i;
            var trade = view.trades().get(i);
            var button = addRenderableWidget(Button.builder(Component.literal(trade.remaining() > 0 ? "Trade" : "Sold out"), b -> {
                for (var widget : children()) if (widget instanceof Button other) other.active = false;
                PacketDistributor.sendToServer(new BookNetwork.BuyTrade(view.nonce(), index));
            }).bounds(left() + 233, top() + 24 + 23 * i, 53, 20).build());
            button.active = trade.remaining() > 0;
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float tick) {
        super.renderBackground(graphics, mouseX, mouseY, tick);
        int x = left();
        int y = top();
        int height = 54 + 23 * view.trades().size();
        graphics.fill(x - 2, y - 2, x + PANEL + 2, y + height + 2, 0xff382537);
        graphics.fill(x, y, x + PANEL, y + height, 0xffead9ae);
        graphics.drawString(font, title, x + 10, y + 9, 0xff352438, false);
        for (int i = 0; i < view.trades().size(); i++) {
            var trade = view.trades().get(i);
            int row = y + 25 + 23 * i;
            graphics.renderItem(trade.cost(), x + 9, row);
            graphics.renderItem(trade.result(), x + 112, row);
            graphics.renderItemDecorations(font, trade.cost(), x + 9, row);
            graphics.renderItemDecorations(font, trade.result(), x + 112, row);
            graphics.drawString(font, font.plainSubstrByWidth(trade.cost().getHoverName().getString(), 78), x + 29, row + 5, 0xff392c37, false);
            graphics.drawString(font, font.plainSubstrByWidth(trade.result().getHoverName().getString(), 94), x + 132, row + 5, 0xff392c37, false);
        }
        String status = view.status().isEmpty() ? "Trades use ordinary items from your inventory." : view.status();
        graphics.drawString(font, status, x + 10, y + height - 13, 0xff553e41, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int offset = mouseY - top() - 24;
        if (offset < 0 || offset >= view.trades().size() * 23) return;
        int x = mouseX - left();
        var trade = view.trades().get(offset / 23);
        if (x >= 8 && x < 108) graphics.renderTooltip(font, trade.cost(), mouseX, mouseY);
        else if (x >= 111 && x < 230) graphics.renderTooltip(font, trade.result(), mouseX, mouseY);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
