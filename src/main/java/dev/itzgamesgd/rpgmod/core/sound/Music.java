package dev.itzgamesgd.rpgmod.core.sound;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * A piece of music, or that there is to be none.
 *
 * @param sound which one, as {@code assets/rpgmod/sounds.json} names it; empty for silence
 * @param pause seconds after its end until it comes again; with 0 it goes round without one
 */
public record Music(Optional<Identifier> sound, int pause) {
    /** Not even the game's own is heard then. */
    public static final Music SILENCE = new Music(Optional.empty(), 0);

    /** One that goes on for as long as what it belongs to. */
    public static Music round(Identifier sound) {
        return new Music(Optional.of(sound), 0);
    }

    /** From a data file: {@code {"sound": "rpgmod:music.village", "pause": 90}}. */
    public static Music parse(JsonElement element) {
        Fields fields = Fields.of(element, "music");
        Music music = new Music(Optional.of(Identifier.parse(fields.text("sound"))), fields.whole("pause", 0, 3600));
        fields.end();
        return music;
    }

    /** What a client is to play from now on. Without any the game's own music is heard, as anywhere else. */
    public record Asked(Optional<Music> music) implements CustomPacketPayload {
        public static final Type<Asked> TYPE = new Type<>(RpgIds.id("music"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Asked> CODEC = StreamCodec.of(Asked::write, Asked::read);

        private static void write(RegistryFriendlyByteBuf buffer, Asked asked) {
            buffer.writeOptional(asked.music, (to, music) -> {
                to.writeOptional(music.sound, (at, sound) -> at.writeIdentifier(sound));
                to.writeVarInt(music.pause);
            });
        }

        private static Asked read(RegistryFriendlyByteBuf buffer) {
            return new Asked(buffer.readOptional(from -> new Music(from.readOptional(at -> at.readIdentifier()), from.readVarInt())));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
