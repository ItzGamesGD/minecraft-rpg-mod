package dev.itzgamesgd.rpgmod.client.npc;

import dev.itzgamesgd.rpgmod.client.ui.NoticeHud;
import dev.itzgamesgd.rpgmod.client.ui.Portrait;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.npc.DialogueView;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;

/** What the story has someone say (decision 0065): their face, name and words above the hotbar, while the game goes on. */
public final class SpeechHud implements HudElement {
    public static final SpeechHud INSTANCE = new SpeechHud();
    private static final int WIDTH = 286;
    private static final int PADDING = 7;
    private static final int PORTRAIT = 32;
    private static final int LINE = 11;
    /** Above the bars. */
    private static final int BOTTOM = 44;

    private Optional<DialogueView> said = Optional.empty();
    /** Kept, for someone who falls while they speak. */
    private Optional<LivingEntity> speaker = Optional.empty();

    private SpeechHud() {
    }

    /** Called once when the client starts. What the game writes at the same place moves up meanwhile, and the news ends above it. */
    public static void install(Identifier id) {
        NoticeHud.INSTANCE.endAbove(INSTANCE::top);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id, INSTANCE);
        for (Identifier other : List.of(VanillaHudElements.OVERLAY_MESSAGE, VanillaHudElements.HELD_ITEM_TOOLTIP)) {
            HudElementRegistry.replaceElement(other, text -> (graphics, delta) -> {
                graphics.pose().pushMatrix();
                if (INSTANCE.visible()) graphics.pose().translate(0, -INSTANCE.height(Minecraft.getInstance().font, width(graphics)));
                text.extractRenderState(graphics, delta);
                graphics.pose().popMatrix();
            });
        }
    }

    /** What the server says it is now. */
    public void show(Optional<DialogueView> now) {
        said = now;
        speaker = Optional.empty();
    }

    /** What is on the screen, for tests. */
    public Optional<DialogueView> shown() {
        return said;
    }

    /** Not behind the window of a conversation. */
    private boolean visible() {
        return said.isPresent() && !(Minecraft.getInstance().gui.screen() instanceof DialogueScreen);
    }

    private static int width(GuiGraphicsExtractor graphics) {
        return Math.min(WIDTH, graphics.guiWidth() - 12);
    }

    private boolean faced() {
        return said.orElseThrow().speaker() != DialogueView.UNSEEN;
    }

    /** How much room the face takes. */
    private int face() {
        return faced() ? PORTRAIT + PADDING : 0;
    }

    private List<FormattedCharSequence> lines(Font font, int width) {
        return font.split(said.orElseThrow().text(), width - 2 * PADDING - face());
    }

    private int height(Font font, int width) {
        return Math.max(faced() ? PORTRAIT : 0, LINE + 2 + (lines(font, width).size() + said.orElseThrow().answers().size()) * LINE) + 2 * PADDING;
    }

    private int top(GuiGraphicsExtractor graphics) {
        return graphics.guiHeight() - (visible() ? BOTTOM + height(Minecraft.getInstance().font, width(graphics)) : 0);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!visible() || minecraft.level == null) return;
        Font font = minecraft.font;
        int width = width(graphics);
        int height = height(font, width);
        int x = (graphics.guiWidth() - width) / 2;
        int y = top(graphics);
        RpgStyle.sprite(graphics, "hud_plate", x, y, width, height);
        if (faced()) RpgStyle.inset(graphics, x + PADDING, y + PADDING, PORTRAIT, PORTRAIT);
        if (minecraft.level.getEntity(said.get().speaker()) instanceof LivingEntity there) speaker = Optional.of(there);
        speaker.ifPresent(who -> Portrait.draw(graphics, x + PADDING + 2, y + PADDING + 2, PORTRAIT - 4, PORTRAIT - 4, 28, who));
        int left = x + PADDING + face();
        graphics.text(font, said.get().name(), left, y + PADDING + 1, RpgStyle.ACCENT);
        int line = y + PADDING + LINE + 3;
        for (FormattedCharSequence part : lines(font, width)) {
            graphics.text(font, part, left, line, RpgStyle.TEXT);
            line += LINE;
        }
        // How to answer them.
        for (Component hint : said.get().answers()) {
            graphics.text(font, hint, x + width - PADDING - font.width(hint), line, RpgStyle.TEXT_QUIET);
            line += LINE;
        }
    }
}
