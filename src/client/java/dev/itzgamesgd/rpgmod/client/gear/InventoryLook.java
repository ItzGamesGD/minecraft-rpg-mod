package dev.itzgamesgd.rpgmod.client.gear;

import dev.itzgamesgd.rpgmod.client.combat.MoveKeys;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusHud;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.RecipeBookType;

/**
 * The game's inventory window in the look of the mod's (decision 0066): its picture is replaced, as are those of chests and
 * the crafting table (decision 0074), the recipe book is gone,
 * and beside it stands the pouch with money and materials, which take no slots.
 */
public final class InventoryLook {
    private static final int WIDTH = 176;
    private static final int HEIGHT = 166;
    private static final int GAP = 3;
    private static final int POUCH = 112;
    private static final int PADDING = 9;
    private static final int ROW = 20;

    private InventoryLook() {
    }

    /** Called once when the client starts. */
    public static void install() {
        ScreenEvents.BEFORE_INIT.register((minecraft, screen, width, height) -> {
            // Open, it would push the window aside, and nothing would close it any more.
            if (withoutRecipes(screen) && minecraft.player != null) minecraft.player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, false);
        });
        ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> {
            if (withoutRecipes(screen)) Screens.getWidgets(screen).removeIf(ImageButton.class::isInstance);
            if (!(screen instanceof InventoryScreen)) return;
            ScreenEvents.afterBackground(screen).register((window, graphics, mouseX, mouseY, delta) ->
                    pouch(graphics, minecraft.font, window.width, window.height, mouseX, mouseY));
        });
    }

    /** The recipe book is as light as the game's own windows, and nobody needs it here. */
    private static boolean withoutRecipes(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof CraftingScreen;
    }

    private static void pouch(GuiGraphicsExtractor graphics, Font font, int screenWidth, int screenHeight, int mouseX, int mouseY) {
        StatusHud.INSTANCE.shown().ifPresent(line -> {
            int right = (screenWidth - WIDTH) / 2 - GAP;
            // On a narrow screen without the names.
            int width = Math.min(POUCH, right - 2);
            int x = right - width;
            int y = (screenHeight - HEIGHT) / 2;
            RpgStyle.sprite(graphics, "hud_plate", x, y, width, HEIGHT);
            graphics.text(font, RpgStyle.fit(font, Component.translatable("screen.rpgmod.inventory.pouch"), width - 2 * PADDING), x + PADDING, y + PADDING, RpgStyle.ACCENT);
            graphics.fill(x + PADDING, y + PADDING + 12, x + width - PADDING, y + PADDING + 13, 0x60FFD36B);
            List<Good> goods = new ArrayList<>(line.money());
            goods.addAll(line.materials());
            int room = (HEIGHT - 2 * PADDING - 16 - 14) / ROW;
            for (int i = 0; i < Math.min(room, goods.size()); i++) {
                Good good = goods.get(i);
                int row = y + PADDING + 17 + i * ROW;
                String amount = RpgStyle.amount(good.count());
                int end = x + width - PADDING;
                RpgStyle.good(graphics, good, x + PADDING, row);
                graphics.text(font, amount, end - font.width(amount), row + 5, good.count() > 0 ? RpgStyle.TEXT : RpgStyle.TEXT_QUIET);
                int name = end - font.width(amount) - 4 - (x + PADDING + 20);
                if (name > 12) graphics.text(font, RpgStyle.fit(font, good.name(), name), x + PADDING + 20, row + 5, RpgStyle.TEXT_QUIET);
                if (mouseX >= x && mouseX < x + width && mouseY >= row && mouseY < row + ROW) {
                    graphics.setTooltipForNextFrame(font, Component.translatable("screen.rpgmod.inventory.good", good.name(), String.format("%,d", good.count())), mouseX, mouseY);
                }
            }
            Component hint = Component.translatable("screen.rpgmod.inventory.status", MoveKeys.status());
            graphics.text(font, RpgStyle.fit(font, hint, width - 2 * PADDING), x + PADDING, y + HEIGHT - PADDING - 8, RpgStyle.TEXT_QUIET);
        });
    }
}
