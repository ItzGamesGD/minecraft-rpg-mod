package dev.itzgamesgd.rpgmod.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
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
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        return player;
    }
}
