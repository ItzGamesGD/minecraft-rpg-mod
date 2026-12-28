package dev.itzgamesgd.rpgmod.client.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

/** News (decision 0065): large ones one after the other below the arrow of the tracker, small ones as cards at the right edge. */
public final class NoticeHud implements HudElement {
    public static final NoticeHud INSTANCE = new NoticeHud();
    /** Below the tracker's arrow and above the middle of the screen. */
    private static final int BANNER_TOP = 62;
    private static final int BANNER_HEIGHT = 40;
    private static final int BANNER_END = 32;
    private static final int CARD_WIDTH = 176;
    private static final int CARD_PADDING = 9;
    private static final int CARDS = 3;
    private static final int LINE = 11;
    /** Below a banner, which may be as wide as to reach them, and above the skills. */
    private static final int CARDS_TOP = BANNER_TOP + BANNER_HEIGHT + 4;
    private static final int CARDS_BOTTOM = 42;
    private static final int COMING = 220;
    private static final int GOING = 350;
    private static final float SOUND = 0.7F;

    private final Deque<Notice> large = new ArrayDeque<>();
    private final Deque<Notice> small = new ArrayDeque<>();
    private final List<Shown> cards = new ArrayList<>();
    /** The upper edge of what is drawn below the cards: the words of whoever speaks. */
    private ToIntFunction<GuiGraphicsExtractor> below = GuiGraphicsExtractor::guiHeight;
    private Shown banner;
    /** Milliseconds during which news could be seen: it stands still behind a window. */
    private long clock;
    private long before;

    /** @param since when it came, by {@link #clock} */
    private record Shown(Notice notice, long since) {
        long left(long now) {
            return since + notice.ticks() * 50L - now;
        }

        /** From 0 to 1 as it comes, and back as it goes. */
        float there(long now) {
            return Math.clamp(Math.min((now - since) / (float) COMING, left(now) / (float) GOING), 0, 1);
        }
    }

    private NoticeHud() {
    }

    /** Called once when the client starts, by whoever draws below the cards: they end above that. */
    public void endAbove(ToIntFunction<GuiGraphicsExtractor> top) {
        below = top;
    }

    /** One more, or with nothing, as when the player leaves, none at all any more. */
    public void show(Optional<Notice> notice) {
        if (notice.isEmpty()) {
            large.clear();
            small.clear();
            cards.clear();
            banner = null;
            return;
        }
        Notice news = notice.get();
        if (news.ticks() <= 0) takeBack(news.title().getString());
        else if (!news.large()) small.add(news);
        else if (news.look() != Notice.Look.DANGER) large.add(news);
        else {
            // What is dangerous is so now. What it covers comes again, unless it could be read already.
            if (banner != null && banner.left(clock) > banner.notice.ticks() * 25L) large.addFirst(banner.notice.again());
            large.addFirst(news);
            banner = null;
        }
    }

    /** No longer so: it goes at once, or does not come at all. */
    private void takeBack(String title) {
        large.removeIf(waits -> waits.title().getString().equals(title));
        small.removeIf(waits -> waits.title().getString().equals(title));
        if (banner != null) banner = goes(banner, title);
        cards.replaceAll(card -> goes(card, title));
    }

    private Shown goes(Shown shown, String title) {
        return shown.left(clock) > GOING && shown.notice.title().getString().equals(title) ? new Shown(shown.notice, clock + GOING - shown.notice.ticks() * 50L) : shown;
    }

    /** Everything on the screen or still to come, the large one first, for tests. */
    public List<Notice> shown() {
        List<Notice> all = new ArrayList<>();
        if (banner != null) all.add(banner.notice);
        all.addAll(large);
        cards.forEach(card -> all.add(card.notice));
        all.addAll(small);
        return all;
    }

    private static int color(Notice.Look look) {
        return switch (look) {
            case DONE -> RpgStyle.ACCENT;
            case LEVEL -> RpgStyle.ENOUGH;
            case PLACE -> RpgStyle.TEXT;
            case DANGER -> RpgStyle.LACKING;
            case LESSON -> 0xFF9AD4FF;
        };
    }

    private static int faded(int color, float there) {
        return Math.round((color >>> 24) * there) << 24 | color & 0xFFFFFF;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        long millis = Util.getMillis();
        long passed = Math.clamp(millis - before, 0, 250);
        before = millis;
        // Windows cover it, and the answers of a conversation do, too.
        if (minecraft.gui.screen() != null && !(minecraft.gui.screen() instanceof ChatScreen)) return;
        clock += passed;
        long now = clock;
        if (banner != null && banner.left(now) <= 0) banner = null;
        if (banner == null && !large.isEmpty()) banner = comes(large.poll(), now);
        if (banner != null) banner(graphics, minecraft.font, banner.notice, banner.there(now));

        for (Iterator<Shown> all = cards.iterator(); all.hasNext(); ) if (all.next().left(now) <= 0) all.remove();
        int most = Math.min(graphics.guiHeight() - CARDS_BOTTOM, below.applyAsInt(graphics)) - CARDS_TOP;
        int high = 0;
        for (Shown card : cards) high += height(minecraft.font, width(graphics), card.notice) + 4;
        // Someone has begun to speak below them. What makes room comes again, unless it could be read already.
        while (cards.size() > 1 && high > most) {
            Shown last = cards.removeLast();
            high -= height(minecraft.font, width(graphics), last.notice) + 4;
            if (last.left(now) > last.notice.ticks() * 25L) small.addFirst(last.notice.again());
        }
        while (cards.size() < CARDS && !small.isEmpty()) {
            int more = height(minecraft.font, width(graphics), small.peek()) + 4;
            if (!cards.isEmpty() && high + more > most) break;
            high += more;
            cards.add(comes(small.poll(), now));
        }
        // On a small screen even one may be too high for the room left. It begins further up then, where only a banner would be in its way.
        int y = CARDS_TOP - (banner == null ? Math.max(0, high - most) : 0);
        for (Shown card : cards) y += card(graphics, minecraft.font, card.notice, y, card.there(now)) + 4;
    }

    private static Shown comes(Notice notice, long now) {
        notice.sound().flatMap(BuiltInRegistries.SOUND_EVENT::getOptional).ifPresent(sound -> Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1, SOUND)));
        return new Shown(notice, now);
    }

    /** The title and one line on the plate, and whatever else there is below it. */
    private static void banner(GuiGraphicsExtractor graphics, Font font, Notice notice, float there) {
        if (there < 0.05F) return;
        int middle = graphics.guiWidth() / 2;
        int most = graphics.guiWidth() - 2 * BANNER_END - 8;
        List<Component> lines = notice.lines();
        int text = Math.min(most, Math.max(font.width(notice.title()), lines.isEmpty() ? 0 : font.width(lines.getFirst())));
        int width = Math.max(140, text + 2 * BANNER_END);
        int y = BANNER_TOP - Math.round(6 * (1 - there));
        int x = middle - width / 2;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, RpgIds.id("banner"), x, y, width, BANNER_HEIGHT, faded(0xFFFFFFFF, there));
        centered(graphics, font, notice.title(), middle, y + (lines.isEmpty() ? 16 : 10), most, faded(color(notice.look()), there));
        if (lines.isEmpty()) return;
        centered(graphics, font, lines.getFirst(), middle, y + 22, most, faded(RpgStyle.TEXT, there));
        int below = y + BANNER_HEIGHT + 1;
        for (Component line : lines.subList(1, lines.size())) {
            for (FormattedCharSequence part : font.split(line, most)) {
                int half = font.width(part) / 2 + 6;
                graphics.fill(middle - half, below - 1, middle + half, below + LINE - 1, faded(0xB0100C08, there));
                graphics.text(font, part, middle - font.width(part) / 2, below, faded(RpgStyle.ACCENT, there));
                below += LINE;
            }
        }
    }

    private static void centered(GuiGraphicsExtractor graphics, Font font, Component text, int middle, int y, int width, int color) {
        FormattedCharSequence fits = RpgStyle.fit(font, text, width);
        graphics.text(font, fits, middle - font.width(fits) / 2, y, color);
    }

    private static int width(GuiGraphicsExtractor graphics) {
        return Math.min(CARD_WIDTH, graphics.guiWidth() / 2);
    }

    private static int height(Font font, int width, Notice notice) {
        int room = width - 2 * CARD_PADDING - 3;
        int lines = font.split(notice.title(), room).size() + notice.lines().stream().mapToInt(line -> font.split(line, room).size()).sum();
        return lines * LINE + (notice.lines().isEmpty() ? 0 : 2) + 2 * CARD_PADDING - 4;
    }

    /** Slides in from the edge. Returns how high it is. */
    private static int card(GuiGraphicsExtractor graphics, Font font, Notice notice, int y, float there) {
        int width = width(graphics);
        List<FormattedCharSequence> title = font.split(notice.title(), width - 2 * CARD_PADDING - 3);
        List<FormattedCharSequence> lines = notice.lines().stream().flatMap(line -> font.split(line, width - 2 * CARD_PADDING - 3).stream()).toList();
        int height = height(font, width, notice);
        if (there < 0.05F) return height;
        // Quick at first.
        float still = (1 - there) * (1 - there);
        int x = graphics.guiWidth() - 6 - width + Math.round((width + 6) * still);
        int color = color(notice.look());
        RpgStyle.sprite(graphics, "hud_plate", x, y, width, height);
        graphics.fill(x + 5, y + CARD_PADDING - 1, x + 7, y + height - CARD_PADDING + 1, color);
        int at = y + CARD_PADDING - 1;
        for (FormattedCharSequence part : title) {
            graphics.text(font, part, x + CARD_PADDING + 3, at, color);
            at += LINE;
        }
        at += 2;
        for (FormattedCharSequence part : lines) {
            graphics.text(font, part, x + CARD_PADDING + 3, at, RpgStyle.TEXT);
            at += LINE;
        }
        return height;
    }
}
