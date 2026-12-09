package imaginaerum_ships.common.init.blocks.init_blocks_ships.screens;

import imaginaerum_ships.network.AssembleShipyardPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public class ShipyardScreen extends Screen {
    private static final int W = 256, H = 180;
    private static final int LEFT_W = W * 5 / 8; // 160, правые 96 px зарезервированы
    private int left, top;

    private final BlockPos pos;

    public ShipyardScreen(BlockPos pos) {
        super(Component.translatable("gui.imaginaerum_ships.shipyard.title"));
        this.pos = pos;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;

        // Правая область: x от left+LEFT_W до left+W-8 (88 px)
        int bx = left + LEFT_W + 4;
        int bw = W - LEFT_W - 12; // 84 px
        addRenderableWidget(Button.builder(
                        Component.translatable("gui.imaginaerum_ships.shipyard.activate"),
                        btn -> {
                            PacketDistributor.sendToServer(new AssembleShipyardPayload(pos));
                            onClose();
                        })
                .bounds(bx, top + 20, bw, 20)
                .build());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        panel(g, left, top, W, H, false);                        // общая панель
        panel(g, left + 8, top + 20, LEFT_W - 16, H - 54, true); // рамка 5/8
        g.drawString(font, title, left + 8, top + 7, 0x404040, false);
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h, boolean inset) {
        int hi = inset ? 0xFF373737 : 0xFFFFFFFF, lo = inset ? 0xFFFFFFFF : 0xFF555555;
        g.fill(x, y, x + w, y + h, inset ? 0xFF8B8B8B : 0xFFC6C6C6);
        g.fill(x, y, x + w, y + 1, hi);         g.fill(x, y, x + 1, y + h, hi);
        g.fill(x, y + h - 1, x + w, y + h, lo); g.fill(x + w - 1, y, x + w, y + h, lo);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}