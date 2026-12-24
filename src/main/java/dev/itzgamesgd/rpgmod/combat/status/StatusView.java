package dev.itzgamesgd.rpgmod.combat.status;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;

/** What the status window shows. */
public record StatusView(Body body, Optional<Weapon> weapon, int money, List<Material> materials, boolean moves) {
    /** @param className translation key */
    public record Body(String className, int health, int maxHealth, int mana, int maxMana, int armor) {
        static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("class").forGetter(Body::className),
                Codec.INT.fieldOf("health").forGetter(Body::health),
                Codec.INT.fieldOf("max_health").forGetter(Body::maxHealth),
                Codec.INT.fieldOf("mana").forGetter(Body::mana),
                Codec.INT.fieldOf("max_mana").forGetter(Body::maxMana),
                Codec.INT.fieldOf("armor").forGetter(Body::armor)).apply(i, Body::new));
    }

    public record Weapon(ItemStack item, int level, int maxLevel, double attack) {
        static final Codec<Weapon> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Weapon::item),
                Codec.INT.fieldOf("level").forGetter(Weapon::level),
                Codec.INT.fieldOf("max_level").forGetter(Weapon::maxLevel),
                Codec.DOUBLE.fieldOf("attack").forGetter(Weapon::attack)).apply(i, Weapon::new));

        /** Item stacks do not compare by themselves. */
        @Override
        public boolean equals(Object other) {
            return other instanceof Weapon w && level == w.level && maxLevel == w.maxLevel && attack == w.attack && ItemStack.matches(item, w.item);
        }

        @Override
        public int hashCode() {
            return 31 * level + Double.hashCode(attack);
        }
    }

    public record Material(ItemStack icon, int count) {
        static final Codec<Material> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("icon").forGetter(Material::icon),
                Codec.INT.fieldOf("count").forGetter(Material::count)).apply(i, Material::new));

        @Override
        public boolean equals(Object other) {
            return other instanceof Material m && count == m.count && ItemStack.matches(icon, m.icon);
        }

        @Override
        public int hashCode() {
            return count;
        }
    }

    public static final Codec<StatusView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Body.CODEC.fieldOf("body").forGetter(StatusView::body),
            Weapon.CODEC.optionalFieldOf("weapon").forGetter(StatusView::weapon),
            Codec.INT.fieldOf("money").forGetter(StatusView::money),
            Material.CODEC.listOf().fieldOf("materials").forGetter(StatusView::materials),
            Codec.BOOL.fieldOf("moves").forGetter(StatusView::moves)).apply(i, StatusView::new));

    public StatusView {
        materials = List.copyOf(materials);
    }
}
