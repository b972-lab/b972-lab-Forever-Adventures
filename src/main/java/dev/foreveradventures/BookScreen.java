package dev.foreveradventures;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public final class BookScreen extends Screen {
    private static final int PAGE_WIDTH = 304;
    private static final int PAGE_HEIGHT = 172;
    private final List<BookNetwork.Entry> entries;
    private int index;
    private BookNetwork.Difficulty difficulty = BookNetwork.Difficulty.NORMAL;

    BookScreen(List<BookNetwork.Entry> entries) {
        super(Component.literal("The Living Book"));
        this.entries = entries;
    }

    @Override
    protected void init() {
        if (entries.isEmpty()) return;
        BookNetwork.Entry chapter = entries.get(index);
        int x = (width - PAGE_WIDTH) / 2;
        int y = (height - PAGE_HEIGHT) / 2;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> move(-1)).bounds(x + 14, y + 141, 22, 20).build()).active = index > 0;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> move(1)).bounds(x + 38, y + 141, 22, 20).build()).active = index + 1 < entries.size();
        addRenderableWidget(Button.builder(Component.literal(difficulty.label), b -> {
            var values = BookNetwork.Difficulty.values();
            difficulty = values[(difficulty.ordinal() + 1) % values.length];
            b.setMessage(Component.literal(difficulty.label));
        }).bounds(x + 158, y + 141, 59, 20).build());
        Button select = addRenderableWidget(Button.builder(Component.literal(chapter.status() == BookNetwork.Status.ACTIVE ? "Resume" : "Summon"), b -> {
            PacketDistributor.sendToServer(new BookNetwork.Select(chapter.id(), difficulty));
            onClose();
        }).bounds(x + 221, y + 141, 68, 20).build());
        select.active = chapter.status() != BookNetwork.Status.LOCKED;
    }

    private void move(int delta) {
        index += delta;
        clearWidgets();
        init();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x = (width - PAGE_WIDTH) / 2;
        int y = (height - PAGE_HEIGHT) / 2;
        g.fill(x - 3, y - 3, x + PAGE_WIDTH + 3, y + PAGE_HEIGHT + 3, 0xff382537);
        g.fill(x, y, x + PAGE_WIDTH, y + PAGE_HEIGHT, 0xffcfa77b);
        g.fill(x + 4, y + 3, x + 151, y + PAGE_HEIGHT - 3, 0xffeddbb2);
        g.fill(x + 153, y + 3, x + PAGE_WIDTH - 4, y + PAGE_HEIGHT - 3, 0xffe8d4a8);
        g.drawString(font, title, x + 14, y + 11, 0xff392c37, false);
        if (entries.isEmpty()) {
            g.drawString(font, "No chapters are available.", x + 161, y + 32, 0xff392c37, false);
        } else {
            BookNetwork.Entry chapter = entries.get(index);
            g.blit(chapter.artwork(), x + 13, y + 25, 0, 0, 128, 108, 128, 108);
            g.drawWordWrap(font, Component.literal(chapter.title()), x + 162, y + 11, 129, 0xff362332);
            g.drawString(font, chapter.status().name(), x + 162, y + 34, 0xff695032, false);
            g.drawWordWrap(font, Component.literal(chapter.summary()), x + 162, y + 49, 129, 0xff392c37);
            g.drawString(font, (index + 1) + " / " + entries.size(), x + 77, y + 147, 0xff695032, false);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
