package dev.itzgamesgd.rpgmod.core.ui;

import com.mojang.serialization.Codec;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;

/**
 * The server side of what stays on the screen during play (decision 0034). Unlike {@link RpgScreens} nothing can be
 * pressed on it: the server says what it shows and the client only draws. A client forgets it when it leaves, so a
 * feature shows its part again when a player joins.
 */
public final class RpgHuds {
    private RpgHuds() {
    }

    /** Registers the message. Called once, before the features start. */
    public static void install() {
        PayloadTypeRegistry.clientboundPlay().register(HudMessage.TYPE, HudMessage.CODEC);
    }

    /** Adds a part of the display. Call it while the mod starts, on both sides. */
    public static <T> HudType<T> register(Identifier id, Codec<T> codec) {
        return new HudType<>(id, codec);
    }

    /** Shows these values, or nothing. False if the player's client cannot show them, or cannot yet while it joins. */
    public static <T> boolean show(ServerPlayer player, HudType<T> type, Optional<T> values) {
        if (!ServerPlayNetworking.canSend(player, HudMessage.TYPE)) return false;
        Optional<Tag> encoded = values.map(v -> type.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, player.registryAccess()), v)
                .getOrThrow(error -> new IllegalStateException("hud " + type.id() + ": " + error)));
        ServerPlayNetworking.send(player, new HudMessage(type.id(), encoded));
        return true;
    }
}
