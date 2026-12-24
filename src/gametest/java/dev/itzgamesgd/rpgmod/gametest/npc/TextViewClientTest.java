package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.npc.DialogueView;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Decision 0041: the longest things people say, in the window they say them in. Opt-in with {@code -Drpgmod.textview=true}. */
public final class TextViewClientTest implements FabricClientGameTest {
    private static final int SHOWN = 6;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.textview")) {
            System.out.println("RPG_TEXTVIEW_SKIPPED (set -Drpgmod.textview=true to run)");
            return;
        }
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        RpgWorldView.korean(context);
        List<String> longest = longest();
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("server-port", System.getProperty("rpgmod.view.port", "25565"));
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties);
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.waitTicks(40);
            for (int i = 0; i < longest.size(); i++) {
                Component said = Component.translatable(longest.get(i), "왼쪽 Alt", "R");
                server.runOnServer(s -> {
                    ServerPlayer player = RpgWorldView.player(s);
                    RpgScreens.open(player, NpcModule.npcs().screen(), new DialogueView(player.getId(), Component.translatable("npc.rpgmod.village_guard"), said,
                            List.of(Component.translatable("dialogue.rpgmod.village_guard.road"), Component.translatable("dialogue.rpgmod.city_guard.news"))));
                });
                context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
                // A click writes it out at once.
                context.waitTicks(3);
                context.getInput().setCursorPos(10, 10);
                context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                context.waitTicks(3);
                context.runOnClient(c -> c.gui.toastManager().clear());
                context.takeScreenshot("textview-0" + i);
            }
        }
        System.out.println("RPG_TEXTVIEW_COMPLETE " + longest);
    }

    private static List<String> longest() {
        try (Reader reader = new InputStreamReader(TextViewClientTest.class.getResourceAsStream("/assets/rpgmod/lang/ko_kr.json"), StandardCharsets.UTF_8)) {
            JsonObject words = JsonParser.parseReader(reader).getAsJsonObject();
            return words.keySet().stream().filter(k -> k.startsWith("dialogue.") || k.startsWith("quest."))
                    .sorted(Comparator.comparingInt((String k) -> -words.get(k).getAsString().length())).limit(SHOWN).toList();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
