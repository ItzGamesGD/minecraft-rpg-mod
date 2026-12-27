package dev.itzgamesgd.rpgmod.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;

/**
 * A player in survival mode without a client. The game's own mock player always says it is in creative mode, so mobs
 * leave it alone, and counts as still loading, so nothing hurts it.
 */
public final class SurvivalPlayer {
    private static final AtomicInteger NUMBER = new AtomicInteger();
    /** What has been sent to each and not been looked at yet. */
    private static final Map<ServerPlayer, EmbeddedChannel> SENT = Collections.synchronizedMap(new WeakHashMap<>());

    private SurvivalPlayer() {
    }

    /** Joins under a name of its own, so commands can name it. */
    public static ServerPlayer join(GameTestHelper ctx) {
        return join(ctx, new GameProfile(UUID.randomUUID(), "survivor" + NUMBER.incrementAndGet()));
    }

    /** Joins as someone who may have been here before. */
    public static ServerPlayer join(GameTestHelper ctx, GameProfile who) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(who, false);
        MinecraftServer server = ctx.getLevel().getServer();
        ServerPlayer player = new ServerPlayer(server, ctx.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        SENT.put(player, new EmbeddedChannel(connection));
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        return player;
    }
    /** Every sound the player has been sent since the last time this was asked, or since they came. */
    public static List<String> heard(ServerPlayer player) {
        List<String> sounds = new ArrayList<>();
        for (Object sent; (sent = SENT.get(player).readOutbound()) != null; ) sounds(sent, sounds);
        return sounds;
    }

    private static void sounds(Object sent, List<String> sounds) {
        switch (sent) {
            case ClientboundBundlePacket bundle -> bundle.subPackets().forEach(one -> sounds(one, sounds));
            case ClientboundSoundPacket sound -> sounds.add(sound.getSound().value().location().toString());
            case ClientboundSoundEntityPacket sound -> sounds.add(sound.getSound().value().location().toString());
            default -> {
            }
        }
    }
}
