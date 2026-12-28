package dev.itzgamesgd.rpgmod.core.ui;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;

/**
 * Something that has just happened, shown for a while.
 *
 * @param large in the middle of the screen, one after the other; otherwise a card at the right edge
 * @param ticks how long it stays; with none it takes back whatever has this title ({@link Notices#takeBack})
 * @param sound what is heard as it comes, so that two of them do not sound at once either
 */
public record Notice(Look look, boolean large, Component title, List<Component> lines, int ticks, Optional<Identifier> sound) {
    /** What it is about, which decides its color. */
    public enum Look {
        /** Something done, and what it brought. */
        DONE,
        LEVEL,
        PLACE,
        DANGER,
        /** How something works. */
        LESSON;

        static final Codec<Look> CODEC = Codec.STRING.xmap(name -> valueOf(name.toUpperCase(Locale.ROOT)), look -> look.name().toLowerCase(Locale.ROOT));
    }

    public static final Codec<Notice> CODEC = RecordCodecBuilder.create(i -> i.group(
            Look.CODEC.fieldOf("look").forGetter(Notice::look),
            Codec.BOOL.fieldOf("large").forGetter(Notice::large),
            ComponentSerialization.CODEC.fieldOf("title").forGetter(Notice::title),
            ComponentSerialization.CODEC.listOf().fieldOf("lines").forGetter(Notice::lines),
            Codec.INT.fieldOf("ticks").forGetter(Notice::ticks),
            Identifier.CODEC.optionalFieldOf("sound").forGetter(Notice::sound)).apply(i, Notice::new));

    public Notice {
        // An effect that gives nothing has nothing to say.
        lines = lines.stream().filter(line -> !line.getString().isBlank()).toList();
    }

    /** The same once more, without its sound. */
    public Notice again() {
        return new Notice(look, large, title, lines, ticks, Optional.empty());
    }
}
