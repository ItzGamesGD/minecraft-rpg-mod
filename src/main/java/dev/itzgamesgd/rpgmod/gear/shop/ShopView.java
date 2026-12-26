package dev.itzgamesgd.rpgmod.gear.shop;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/** What the shop window shows: the money the player has, and what can be bought with it. */
public record ShopView(Good money, List<Row> rows) {
    /**
     * @param id    of the supply, which the presses name
     * @param good  how it looks and how many the player carries
     * @param about what it does
     * @param price of one
     */
    public record Row(String id, Good good, Component about, int price) {
        static final Codec<Row> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Row::id),
                Good.CODEC.fieldOf("good").forGetter(Row::good),
                ComponentSerialization.CODEC.fieldOf("about").forGetter(Row::about),
                Codec.INT.fieldOf("price").forGetter(Row::price)).apply(i, Row::new));
    }

    public static final Codec<ShopView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Good.CODEC.fieldOf("money").forGetter(ShopView::money),
            Row.CODEC.listOf().fieldOf("rows").forGetter(ShopView::rows)).apply(i, ShopView::new));

    public ShopView {
        rows = List.copyOf(rows);
    }
}
