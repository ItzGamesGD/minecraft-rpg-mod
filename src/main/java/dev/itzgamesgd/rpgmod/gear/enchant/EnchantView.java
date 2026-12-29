package dev.itzgamesgd.rpgmod.gear.enchant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.List;
import java.util.Optional;

/**
 * What the enchanting window shows, decided entirely on the server (decision 0089).
 *
 * @param money the player's gold
 * @param cards every available enchant in display order
 * @param note  translation key of why the last click did nothing
 */
public record EnchantView(Good money, List<Card> cards, Optional<String> note) {
    /**
     * @param id       enchant id sent back when its button is pressed
     * @param name     translation key of the enchant name
     * @param about    translation key of the one-line effect description
     * @param active   whether this enchant is currently on the weapon
     * @param cost     gold needed to apply it (0 when the first free enchant is still available)
     * @param canApply whether the button is clickable right now
     */
    public record Card(String id, String name, String about, boolean active, int cost, boolean canApply) {
        static final Codec<Card> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Card::id),
                Codec.STRING.fieldOf("name").forGetter(Card::name),
                Codec.STRING.fieldOf("about").forGetter(Card::about),
                Codec.BOOL.fieldOf("active").forGetter(Card::active),
                Codec.INT.fieldOf("cost").forGetter(Card::cost),
                Codec.BOOL.fieldOf("can_apply").forGetter(Card::canApply)).apply(i, Card::new));
    }

    public static final Codec<EnchantView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Good.CODEC.fieldOf("money").forGetter(EnchantView::money),
            Card.CODEC.listOf().fieldOf("cards").forGetter(EnchantView::cards),
            Codec.STRING.optionalFieldOf("note").forGetter(EnchantView::note)).apply(i, EnchantView::new));

    public EnchantView {
        cards = List.copyOf(cards);
    }
}
