package dev.itzgamesgd.rpgmod.core.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The only messages screens need, whatever the screen: show these values, close, and "the player pressed this". The
 * {@code visit} numbers one opening of a screen, see {@link OpenScreens}.
 */
public final class ScreenMessages {
    /** The action a client sends when the player closed the screen themselves. */
    public static final String CLOSED = "closed";
    private static final int MAX_ACTION = 64;
    private static final int MAX_ARGUMENT = 256;

    private ScreenMessages() {
    }

    /** Server to client: open this screen with these values, or put the new values on it if this visit is on display. */
    public record Show(Identifier screen, int visit, Tag values) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(RpgIds.id("screen_show"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Show> CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, Show::screen, ByteBufCodecs.VAR_INT, Show::visit,
                ByteBufCodecs.TRUSTED_TAG, Show::values, Show::new);

        @Override
        public Type<Show> type() {
            return TYPE;
        }
    }

    /** Server to client: close this visit if it is on display. */
    public record Close(int visit) implements CustomPacketPayload {
        public static final Type<Close> TYPE = new Type<>(RpgIds.id("screen_close"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Close> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Close::visit, Close::new);

        @Override
        public Type<Close> type() {
            return TYPE;
        }
    }

    /** Client to server: the player pressed {@code action} (for example {@code choose}) with {@code argument} ({@code mage}). */
    public record Press(Identifier screen, int visit, String action, String argument) implements CustomPacketPayload {
        public static final Type<Press> TYPE = new Type<>(RpgIds.id("screen_press"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Press> CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, Press::screen, ByteBufCodecs.VAR_INT, Press::visit,
                ByteBufCodecs.stringUtf8(MAX_ACTION), Press::action,
                ByteBufCodecs.stringUtf8(MAX_ARGUMENT), Press::argument, Press::new);

        @Override
        public Type<Press> type() {
            return TYPE;
        }
    }
}
