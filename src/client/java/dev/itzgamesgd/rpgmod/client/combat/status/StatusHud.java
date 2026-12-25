package dev.itzgamesgd.rpgmod.client.combat.status;

import dev.itzgamesgd.rpgmod.client.combat.MoveKeys;
import dev.itzgamesgd.rpgmod.client.ui.Rings;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.combat.status.StatusLine;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The bottom of the screen: a health bar in place of the hearts, mana in place of the food, the level between them over
 * its experience, and in the left corner the way to the status window (decision 0065), the money and the weapon.
 */
public final class StatusHud {
    public static final StatusHud INSTANCE = new StatusHud();
    public static final Identifier PURSE = RpgIds.id("purse");
    private static final int BAR_WIDTH = 81;
    private static final int BAR_HEIGHT = 10;
    /** Where the hearts and the food were. */
    private static final int BAR_TOP = 40;
    private static final int EXPERIENCE_TOP = 29;
    private static final int EXPERIENCE_HEIGHT = 5;
    private static final int HOTBAR_HALF = 91;
    private static final int EDGE = 6;
    private static final int PLATE_HEIGHT = 30;
    private static final int PLATE_PADDING = 7;
    private static final int CHAT_UP = 40;

    private Optional<StatusLine> line = Optional.empty();

    private StatusHud() {
    }

    /** Called once when the client starts. */
    public static void install() {
        HudElementRegistry.replaceElement(VanillaHudElements.HEALTH_BAR, hearts -> INSTANCE::health);
        HudElementRegistry.replaceElement(VanillaHudElements.FOOD_BAR, food -> INSTANCE::mana);
        // The game's own experience is not shown and not used; its bar and number make room for ours.
        HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, bar -> INSTANCE::experience);
        HudElementRegistry.removeElement(VanillaHudElements.EXPERIENCE_LEVEL);
        // One bar however much health there is, so what stands on it does not move up.
        HudStatusBarHeightRegistry.addLeft(VanillaHudElements.HEALTH_BAR, player -> BAR_HEIGHT);
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, PURSE, INSTANCE::purse);
        // The lines of the chat are as wide as half the screen: above the bars and the reward line, not across them.
        HudElementRegistry.replaceElement(VanillaHudElements.CHAT, chat -> (graphics, delta) -> {
            graphics.pose().pushMatrix();
            graphics.pose().translate(0, -CHAT_UP);
            chat.extractRenderState(graphics, delta);
            graphics.pose().popMatrix();
        });
    }

    /** What the server says it is now. */
    public void show(Optional<StatusLine> now) {
        line = now;
    }

    /** What is on the screen, for tests. */
    public Optional<StatusLine> shown() {
        return line;
    }

    private void health(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) return;
        String fill = player.hasEffect(MobEffects.WITHER) ? "bar_wither" : player.hasEffect(MobEffects.POISON) ? "bar_poison" : "bar_health";
        int extra = Mth.ceil(player.getAbsorptionAmount());
        String text = Mth.ceil(player.getHealth()) + " / " + Mth.ceil(player.getMaxHealth()) + (extra > 0 ? " +" + extra : "");
        bar(graphics, minecraft.font, fill, graphics.guiWidth() / 2 - HOTBAR_HALF, graphics.guiHeight() - BAR_TOP, BAR_WIDTH,
                player.getHealth() / player.getMaxHealth(), text);
    }

    private void mana(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        line.filter(now -> now.maxMana() > 0).ifPresent(now -> bar(graphics, Minecraft.getInstance().font, "bar_mana",
                graphics.guiWidth() / 2 + HOTBAR_HALF - BAR_WIDTH, graphics.guiHeight() - BAR_TOP, BAR_WIDTH,
                (float) now.mana() / now.maxMana(), now.mana() + " / " + now.maxMana()));
    }

    private void experience(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        // Neither creative nor watching: whoever has the two bars above.
        if (minecraft.gameMode == null || !minecraft.gameMode.canHurtPlayer()) return;
        Font font = minecraft.font;
        line.ifPresent(now -> {
            bar(graphics, "bar_experience", graphics.guiWidth() / 2 - HOTBAR_HALF, graphics.guiHeight() - EXPERIENCE_TOP,
                    2 * HOTBAR_HALF, EXPERIENCE_HEIGHT, now.needed() == 0 ? 1 : (float) now.experience() / now.needed());
            // The level, with a plus while there are points to spend.
            String level = Integer.toString(now.level());
            int x = graphics.guiWidth() / 2 - font.width(level + (now.points() > 0 ? "+" : "")) / 2;
            int y = graphics.guiHeight() - BAR_TOP + 1;
            graphics.text(font, level, x, y, RpgStyle.ACCENT);
            if (now.points() > 0) graphics.text(font, "+", x + font.width(level), y, RpgStyle.ENOUGH);
        });
    }

    /** A bar filled this far from 0 to 1, with words on it. Its height is always {@link #BAR_HEIGHT}. */
    static void bar(GuiGraphicsExtractor graphics, Font font, String fill, int x, int y, int width, float part, String text) {
        bar(graphics, fill, x, y, width, BAR_HEIGHT, part);
        graphics.centeredText(font, text, x + width / 2, y + 1, RpgStyle.TEXT);
    }

    private static void bar(GuiGraphicsExtractor graphics, String fill, int x, int y, int width, int height, float part) {
        RpgStyle.sprite(graphics, "bar", x, y, width, height);
        // Nearly nothing left still shows, and nothing left does not.
        int filled = part <= 0 ? 0 : Math.clamp(Math.round((width - 2) * part), 2, width - 2);
        if (filled > 0) RpgStyle.sprite(graphics, fill, x + 1, y + 1, filled, height - 2);
    }

    /** In the bottom left corner: the player's face with the key of the status window, and the money and weapon beside it. */
    private void purse(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (line.isEmpty() || player == null || player.isSpectator()) return;
        StatusLine now = line.get();
        Font font = minecraft.font;
        int y = graphics.guiHeight() - Rings.HEIGHT - 2;
        RpgStyle.sprite(graphics, now.points() > 0 ? "ring_ready" : "ring", EDGE, y, Rings.SIZE, Rings.SIZE);
        PlayerFaceExtractor.extractRenderState(graphics, player.getSkin(), EDGE + 7, y + 7, 16);
        if (now.points() > 0) RpgStyle.sprite(graphics, "dot", EDGE + Rings.SIZE - 9, y, 9, 9);
        Rings.key(graphics, font, MoveKeys.status(), EDGE, y);

        int x = EDGE + Rings.SIZE + 3;
        int room = graphics.guiWidth() / 2 - HOTBAR_HALF - 3 - RpgStyle.besideHotbar(HumanoidArm.LEFT) - x - 2 * PLATE_PADDING;
        // The name goes before its level does.
        Optional<Component> weapon = now.weapon().map(name -> font.width(name) <= room ? name : Component.translatable("hud.rpgmod.weapon", now.weaponLevel()));
        // The newest currency matters most; two of them is all there is room for.
        List<Good> money = now.money().subList(Math.max(0, now.money().size() - 2), now.money().size());
        while (money.size() > 1 && width(font, money) > room) money = money.subList(1, money.size());
        int width = Math.max(width(font, money), weapon.map(font::width).orElse(0));
        // Too narrow a screen for anything there.
        if (width > room) return;
        int top = graphics.guiHeight() - PLATE_HEIGHT - 2;
        RpgStyle.sprite(graphics, "hud_plate", x, top, width + 2 * PLATE_PADDING, PLATE_HEIGHT);
        int at = x + PLATE_PADDING;
        for (Good good : money) {
            String amount = RpgStyle.amount(good.count());
            if (good.icon().isPresent()) RpgStyle.sprite(graphics, good.icon().get().withSuffix("_small"), at, top + 5, 9, 9);
            graphics.text(font, amount, at + 12, top + 6, RpgStyle.ACCENT);
            at += 12 + font.width(amount) + 5;
        }
        weapon.ifPresent(name -> graphics.text(font, name, x + PLATE_PADDING, top + 17, RpgStyle.TEXT));
    }

    private static int width(Font font, List<Good> money) {
        return money.stream().mapToInt(good -> 12 + font.width(RpgStyle.amount(good.count())) + 5).sum() - 5;
    }
}
