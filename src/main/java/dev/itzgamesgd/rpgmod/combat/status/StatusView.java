package dev.itzgamesgd.rpgmod.combat.status;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.combat.skill.SkillsView;
import dev.itzgamesgd.rpgmod.core.Stat;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.item.ItemStack;

/**
 * What the status window shows.
 *
 * @param core  the boss core in the armor
 * @param goods currencies as in {@link StatusLine}, then every material
 */
public record StatusView(Body body, Growth growth, SkillsView skills, Optional<Weapon> weapon, Optional<Core> core, List<Good> goods, boolean moves) {
    /** @param className translation key */
    public record Body(String className, int health, int maxHealth, int mana, int maxMana) {
        static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("class").forGetter(Body::className),
                Codec.INT.fieldOf("health").forGetter(Body::health),
                Codec.INT.fieldOf("max_health").forGetter(Body::maxHealth),
                Codec.INT.fieldOf("mana").forGetter(Body::mana),
                Codec.INT.fieldOf("max_mana").forGetter(Body::maxMana)).apply(i, Body::new));
    }

    /**
     * @param needed experience for the next level; 0 at the highest one
     * @param points not spent yet
     * @param stats  every {@link Stat}, in its order
     */
    public record Growth(int level, int experience, int needed, int points, List<StatNow> stats) {
        static final Codec<Growth> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("level").forGetter(Growth::level),
                Codec.INT.fieldOf("experience").forGetter(Growth::experience),
                Codec.INT.fieldOf("needed").forGetter(Growth::needed),
                Codec.INT.fieldOf("points").forGetter(Growth::points),
                StatNow.CODEC.listOf().fieldOf("stats").forGetter(Growth::stats)).apply(i, Growth::new));

        public Growth {
            stats = List.copyOf(stats);
        }
    }

    /**
     * @param value    everything counted: class, level, points and what is worn
     * @param spent    points in it
     * @param perPoint what one more adds
     */
    public record StatNow(Stat stat, double value, int spent, double perPoint) {
        static final Codec<StatNow> CODEC = RecordCodecBuilder.create(i -> i.group(
                Stat.CODEC.fieldOf("stat").forGetter(StatNow::stat),
                Codec.DOUBLE.fieldOf("value").forGetter(StatNow::value),
                Codec.INT.fieldOf("spent").forGetter(StatNow::spent),
                Codec.DOUBLE.fieldOf("per_point").forGetter(StatNow::perPoint)).apply(i, StatNow::new));
    }

    public record Weapon(ItemStack item, int level, int maxLevel) {
        static final Codec<Weapon> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Weapon::item),
                Codec.INT.fieldOf("level").forGetter(Weapon::level),
                Codec.INT.fieldOf("max_level").forGetter(Weapon::maxLevel)).apply(i, Weapon::new));

        /** Item stacks do not compare by themselves. */
        @Override
        public boolean equals(Object other) {
            return other instanceof Weapon w && level == w.level && maxLevel == w.maxLevel && ItemStack.matches(item, w.item);
        }

        @Override
        public int hashCode() {
            return level;
        }
    }

    /** @param about what it does @param works whether it does so now, or rests until the whole armor is worn */
    public record Core(ItemStack item, Component about, boolean works) {
        static final Codec<Core> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Core::item),
                ComponentSerialization.CODEC.fieldOf("about").forGetter(Core::about),
                Codec.BOOL.fieldOf("works").forGetter(Core::works)).apply(i, Core::new));

        /** Item stacks do not compare by themselves. */
        @Override
        public boolean equals(Object other) {
            return other instanceof Core c && works == c.works && about.equals(c.about) && ItemStack.matches(item, c.item);
        }

        @Override
        public int hashCode() {
            return about.hashCode();
        }
    }

    public static final Codec<StatusView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Body.CODEC.fieldOf("body").forGetter(StatusView::body),
            Growth.CODEC.fieldOf("growth").forGetter(StatusView::growth),
            SkillsView.CODEC.fieldOf("skills").forGetter(StatusView::skills),
            Weapon.CODEC.optionalFieldOf("weapon").forGetter(StatusView::weapon),
            Core.CODEC.optionalFieldOf("core").forGetter(StatusView::core),
            Good.CODEC.listOf().fieldOf("goods").forGetter(StatusView::goods),
            Codec.BOOL.fieldOf("moves").forGetter(StatusView::moves)).apply(i, StatusView::new));

    public StatusView {
        goods = List.copyOf(goods);
    }
}
