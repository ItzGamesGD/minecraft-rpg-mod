package dev.itzgamesgd.rpgmod.combat.classes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** What the class selection screen shows: every class in screen order, filled in by the server. */
public record ClassView(List<Entry> classes) {
    /**
     * @param name   translation key; {@code <name>.weapon} and {@code <name>.about} are the weapon's name and the
     *               description
     * @param weapon what the figure holds
     * @param outfit what the figure wears
     * @param stats  1 to 5 for each of {@link ClassDefinition#STATS}, to compare classes only
     */
    public record Entry(String id, String name, boolean open, ItemStack weapon, List<ItemStack> outfit, int health, int mana,
                        List<Integer> stats) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Codec.STRING.fieldOf("name").forGetter(Entry::name),
                Codec.BOOL.fieldOf("open").forGetter(Entry::open),
                ItemStack.OPTIONAL_CODEC.fieldOf("weapon").forGetter(Entry::weapon),
                ItemStack.CODEC.listOf().fieldOf("outfit").forGetter(Entry::outfit),
                Codec.INT.fieldOf("health").forGetter(Entry::health),
                Codec.INT.fieldOf("mana").forGetter(Entry::mana),
                Codec.INT.listOf().fieldOf("stats").forGetter(Entry::stats)).apply(i, Entry::new));

        public Component title() {
            return Component.translatable(name);
        }

        public Component weaponName() {
            return Component.translatable(name + ".weapon");
        }

        public Component about() {
            return Component.translatable(name + ".about");
        }
    }

    public static final Codec<ClassView> CODEC = Entry.CODEC.listOf().xmap(ClassView::new, ClassView::classes);
}
