package dev.itzgamesgd.rpgmod.gear.exchange;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.List;

/** What the exchange window shows: each two neighbours, and how much of each the player has. */
public record ExchangeView(List<Pair> pairs) {
    /**
     * @param id   of the higher currency, which the presses name
     * @param rate so many of the lower are one of the higher
     */
    public record Pair(String id, Good lower, Good higher, int rate) {
        static final Codec<Pair> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Pair::id),
                Good.CODEC.fieldOf("lower").forGetter(Pair::lower),
                Good.CODEC.fieldOf("higher").forGetter(Pair::higher),
                Codec.INT.fieldOf("rate").forGetter(Pair::rate)).apply(i, Pair::new));
    }

    public static final Codec<ExchangeView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Pair.CODEC.listOf().fieldOf("pairs").forGetter(ExchangeView::pairs)).apply(i, ExchangeView::new));

    public ExchangeView {
        pairs = List.copyOf(pairs);
    }
}
