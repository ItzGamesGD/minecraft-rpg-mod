package dev.itzgamesgd.rpgmod.gametest.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.client.ui.ClientScreens;
import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.client.ui.RpgScreen;
import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Decision 0021 with a real client and a dedicated server: the server opens a sample screen, a click reaches the server,
 * the server's new values appear, and closing works from both sides. Opt-in with {@code -Drpgmod.ui=true}. It also
 * photographs the shared frame and buttons. The sample screen exists only here.
 */
public final class ScreenClientTest implements FabricClientGameTest {
    /** {@code filler} makes the long-text case; {@code pressed} is how often the server counted the button. */
    private record Sample(int pressed, String filler) {
        static final Codec<Sample> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("pressed").forGetter(Sample::pressed),
                Codec.STRING.fieldOf("filler").forGetter(Sample::filler)).apply(i, Sample::new));
    }

    private static final List<String> HEARD = new CopyOnWriteArrayList<>();
    private static ScreenType<Sample> type;

    private static final class SampleScreen extends RpgScreen<Sample> {
        SampleScreen(Sample values) {
            super(type, values, Component.literal("공용 화면 시험"), 380, 214);
        }

        Sample shown() {
            return values();
        }

        @Override
        protected void build() {
            int column = (panelWidth - 3 * PADDING) / 2;
            int y = top + HEADER + PADDING;
            addRenderableWidget(RpgButton.card(left + PADDING, y, column, 22, Component.literal("고른 카드"),
                    CommonComponents.EMPTY, true, () -> press("card", "one")));
            addRenderableWidget(RpgButton.card(left + PADDING, y + 26, column, 22, Component.literal("다른 카드"),
                    Component.literal("메모"), false, () -> press("card", "two")));
            addRenderableWidget(RpgButton.card(left + PADDING, y + 52, column, 22, Component.literal("잠긴 카드"),
                    Component.literal("준비 중"), false, () -> press("card", "three")).enabled(false));
            addRenderableWidget(RpgButton.card(left + PADDING, y + 78, column, 22, Component.literal(values().filler()),
                    Component.literal(values().filler()), false, () -> press("card", "four")));
            addRenderableWidget(RpgButton.primary(left + 2 * PADDING + column, top + panelHeight - PADDING - 24, column, 24,
                    Component.literal("누르기"), () -> press("add", "1")));
        }

        @Override
        protected void drawContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            int column = (panelWidth - 3 * PADDING) / 2;
            int x = left + 2 * PADDING + column;
            int y = top + HEADER + PADDING;
            RpgStyle.box(graphics, x, y, column, 48, RpgStyle.INSET, RpgStyle.LINE);
            graphics.text(font, Component.literal("서버가 센 횟수"), x + 6, y + 8, RpgStyle.TEXT_QUIET);
            graphics.text(font, Component.literal(Integer.toString(values().pressed())), x + 6, y + 26, RpgStyle.ACCENT);
        }
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.ui")) {
            System.out.println("RPG_UI_SKIPPED (set -Drpgmod.ui=true to run)");
            return;
        }
        type = RpgScreens.register(RpgIds.id("sample"), Sample.CODEC, ScreenClientTest::pressed);
        context.runOnClient(c -> ClientScreens.register(type, SampleScreen::new));
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties);
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.waitTicks(40);

            open(server, "짧은 글");
            context.waitFor(c -> c.gui.screen() instanceof SampleScreen);
            expect(shown(context).equals(new Sample(0, "짧은 글")), "the first values should be on the screen");
            shot(context, "ui-01-open");

            click(context, "잠긴 카드");
            click(context, "누르기");
            context.waitFor(c -> c.gui.screen() instanceof SampleScreen s && s.shown().pressed() == 1);
            expect(HEARD.equals(List.of("add 1")), "the server should hear one press, heard " + HEARD);
            shot(context, "ui-02-pressed");

            Screen before = context.computeOnClient(c -> c.gui.screen());
            open(server, "아주 긴 글이 칸을 넘어가면 줄임표로 잘려야 합니다");
            context.waitFor(c -> c.gui.screen() instanceof SampleScreen s && s.shown().filler().startsWith("아주"));
            expect(context.computeOnClient(c -> c.gui.screen()) == before, "an update should keep the same screen");
            shot(context, "ui-03-long-text");

            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen() == null);
            waitForServer(context, server, false);

            open(server, "다시 연 창");
            context.waitFor(c -> c.gui.screen() instanceof SampleScreen);
            waitForServer(context, server, true);
            server.runOnServer(s -> RpgScreens.close(player(s), type));
            context.waitFor(c -> c.gui.screen() == null);
            waitForServer(context, server, false);
            expect(HEARD.equals(List.of("add 1")), "closing must not reach the screen's own handler, heard " + HEARD);
            // Leave the world with a screen open, as when the connection drops.
            open(server, "연 채로 나가기");
            context.waitFor(c -> c.gui.screen() instanceof SampleScreen);
        }
        System.out.println("RPG_UI_COMPLETE");
    }

    private static void pressed(ServerPlayer player, String action, String argument) {
        HEARD.add(action + " " + argument);
        RpgScreens.open(player, type, new Sample(HEARD.size(), "짧은 글"));
    }

    private static void open(TestDedicatedServerContext server, String filler) {
        boolean sent = server.computeOnServer(s -> RpgScreens.open(player(s), type, new Sample(HEARD.size(), filler)));
        expect(sent, "the client should be able to show screens");
    }

    private static Sample shown(ClientGameTestContext context) {
        return context.computeOnClient(c -> ((SampleScreen) c.gui.screen()).shown());
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.waitTicks(4);
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot(name);
    }

    /** Moves the real cursor onto the widget and clicks; the test API's own button click knows only vanilla buttons. */
    private static void click(ClientGameTestContext context, String label) {
        double[] at = context.computeOnClient(c -> {
            for (var child : c.gui.screen().children()) {
                if (child instanceof RpgButton b && b.getMessage().getString().equals(label)) {
                    double scale = c.getWindow().getGuiScale();
                    return new double[] {(b.getX() + b.getWidth() / 2.0) * scale, (b.getY() + b.getHeight() / 2.0) * scale};
                }
            }
            throw new AssertionError("no button " + label);
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTicks(2);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
    }

    private static void waitForServer(ClientGameTestContext context, TestDedicatedServerContext server, boolean open) {
        for (int i = 0; i < 40; i++) {
            if (server.computeOnServer(s -> RpgScreens.isOpen(player(s), type)) == open) return;
            context.waitTicks(2);
        }
        throw new AssertionError("the server should see the screen as " + (open ? "open" : "closed"));
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void expect(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
