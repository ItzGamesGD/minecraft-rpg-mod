package dev.itzgamesgd.rpgmod.gear.smithing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.item.Good;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.item.ItemStack;

/**
 * What the smithing window shows, filled in by the server. A boss core on the anvil is shown as a piece of one step: +0 as
 * it was found, +1 once it is worked.
 *
 * @param piece      which piece is on the anvil
 * @param pieces     every piece the player has with them, that one among them
 * @param weapon     the piece as it is now
 * @param next       the piece after a breakthrough, if that is what comes next
 * @param maxLevel   of its tier
 * @param amount     what it {@linkplain Piece#gives() gives} now
 * @param nextAmount the same after what comes next, the same as now if nothing does
 * @param opens      the name of the technique that comes with it, if one does
 * @param costs      what that takes
 * @param ready      whether pressing the button would do it
 * @param note       what the player is told below: why not, or that it cannot fail
 * @param cores      every boss core there is, or none while the player has none
 * @param core       the one on the anvil, if one is; then {@code piece} is where they all go
 */
public record SmithingView(Piece piece, List<Tab> pieces, ItemStack weapon, Optional<ItemStack> next, WeaponState state, int maxLevel, double amount, double nextAmount,
                           Optional<Component> opens, List<Cost> costs, boolean ready, Component note, List<Core> cores, Optional<String> core) {
    /** One piece to choose. @param open whether the smith already works on it */
    public record Tab(Piece piece, ItemStack item, WeaponState state, boolean open) {
        static final Codec<Tab> CODEC = RecordCodecBuilder.create(i -> i.group(
                Piece.CODEC.fieldOf("piece").forGetter(Tab::piece),
                ItemStack.CODEC.fieldOf("item").forGetter(Tab::item),
                WeaponState.CODEC.fieldOf("state").forGetter(Tab::state),
                Codec.BOOL.fieldOf("open").forGetter(Tab::open)).apply(i, Tab::new));
    }

    /** One boss core. @param known empty while the player has not got it */
    public record Core(String id, int grade, boolean forged, Optional<Known> known) {
        static final Codec<Core> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Core::id),
                Codec.INT.fieldOf("grade").forGetter(Core::grade),
                Codec.BOOL.fieldOf("forged").forGetter(Core::forged),
                Known.CODEC.optionalFieldOf("known").forGetter(Core::known)).apply(i, Core::new));

        /** @param about what it does */
        public record Known(ItemStack item, Component about) {
            static final Codec<Known> CODEC = RecordCodecBuilder.create(i -> i.group(
                    ItemStack.CODEC.fieldOf("item").forGetter(Known::item),
                    ComponentSerialization.CODEC.fieldOf("about").forGetter(Known::about)).apply(i, Known::new));
        }
    }

    /** One currency or material: how much of it the player has, and how much it takes. */
    public record Cost(Good good, int need) {
        static final Codec<Cost> CODEC = RecordCodecBuilder.create(i -> i.group(
                Good.CODEC.fieldOf("good").forGetter(Cost::good),
                Codec.INT.fieldOf("need").forGetter(Cost::need)).apply(i, Cost::new));

        public boolean paid() {
            return good.count() >= need;
        }
    }

    public static final Codec<SmithingView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Piece.CODEC.fieldOf("piece").forGetter(SmithingView::piece),
            Tab.CODEC.listOf().fieldOf("pieces").forGetter(SmithingView::pieces),
            ItemStack.CODEC.fieldOf("weapon").forGetter(SmithingView::weapon),
            ItemStack.CODEC.optionalFieldOf("next").forGetter(SmithingView::next),
            WeaponState.CODEC.fieldOf("state").forGetter(SmithingView::state),
            Codec.INT.fieldOf("max_level").forGetter(SmithingView::maxLevel),
            Codec.DOUBLE.fieldOf("amount").forGetter(SmithingView::amount),
            Codec.DOUBLE.fieldOf("next_amount").forGetter(SmithingView::nextAmount),
            ComponentSerialization.CODEC.optionalFieldOf("opens").forGetter(SmithingView::opens),
            Cost.CODEC.listOf().fieldOf("costs").forGetter(SmithingView::costs),
            Codec.BOOL.fieldOf("ready").forGetter(SmithingView::ready),
            ComponentSerialization.CODEC.fieldOf("note").forGetter(SmithingView::note),
            Core.CODEC.listOf().fieldOf("cores").forGetter(SmithingView::cores),
            Codec.STRING.optionalFieldOf("core").forGetter(SmithingView::core)).apply(i, SmithingView::new));

    /** The core on the anvil. */
    public Optional<Core> coreShown() {
        return cores.stream().filter(each -> core.filter(each.id()::equals).isPresent()).findFirst();
    }

    /** Nothing comes after this. */
    public boolean finished() {
        return state.level() >= maxLevel && next.isEmpty();
    }
}
