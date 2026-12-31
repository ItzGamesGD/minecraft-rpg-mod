package dev.itzgamesgd.rpgmod.gear.bosscore;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * What the window that puts a core into the armor shows, filled in by the server.
 *
 * @param armor the chestplate, if the player has it with them
 * @param grade of the whole armor, 1 for E
 * @param whole whether every piece is worn, so that the core works
 * @param cores every core there is
 * @param note  translation key of why the last press did nothing
 */
public record CoresView(Optional<ItemStack> armor, int grade, boolean whole, List<Entry> cores, Optional<String> note, Optional<Weapon> weapon) {
    /** @param known empty while the player has not got it */
    public record Entry(String id, int grade, boolean forged, boolean set, Optional<Known> known) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Entry::id),
                Codec.INT.fieldOf("grade").forGetter(Entry::grade),
                Codec.BOOL.fieldOf("forged").forGetter(Entry::forged),
                Codec.BOOL.fieldOf("set").forGetter(Entry::set),
                Known.CODEC.optionalFieldOf("known").forGetter(Entry::known)).apply(i, Entry::new));
    }

    /**
     * @param about what it does
     * @param why   translation key of why it cannot be set; empty if it can
     */
    public record Known(ItemStack item, Component about, Optional<String> why) {
        static final Codec<Known> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Known::item),
                ComponentSerialization.CODEC.fieldOf("about").forGetter(Known::about),
                Codec.STRING.optionalFieldOf("why").forGetter(Known::why)).apply(i, Known::new));
    }

    /** The weapon in the hand, for the way back to its rune. @param rune its picture */
    public record Weapon(ItemStack item, Optional<Identifier> rune) {
        static final Codec<Weapon> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("item").forGetter(Weapon::item),
                Identifier.CODEC.optionalFieldOf("rune").forGetter(Weapon::rune)).apply(i, Weapon::new));
    }

    public static final Codec<CoresView> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemStack.CODEC.optionalFieldOf("armor").forGetter(CoresView::armor),
            Codec.INT.fieldOf("grade").forGetter(CoresView::grade),
            Codec.BOOL.fieldOf("whole").forGetter(CoresView::whole),
            Entry.CODEC.listOf().fieldOf("cores").forGetter(CoresView::cores),
            Codec.STRING.optionalFieldOf("note").forGetter(CoresView::note),
            Weapon.CODEC.optionalFieldOf("weapon").forGetter(CoresView::weapon)).apply(i, CoresView::new));

    public CoresView {
        cores = List.copyOf(cores);
    }

    /** The one in the armor. */
    public Optional<Entry> set() {
        return cores.stream().filter(Entry::set).findFirst();
    }
}
