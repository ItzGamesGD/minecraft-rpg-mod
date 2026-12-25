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
 * What the smithing window shows, filled in by the server.
 *
 * @param weapon     the player's weapon as it is now
 * @param next       the weapon after a breakthrough, if that is what comes next
 * @param maxLevel   of its tier
 * @param attack     its attack now
 * @param nextAttack its attack after what comes next, the same as now if nothing does
 * @param opens      the name of the technique that comes with it, if one does
 * @param costs      what that takes
 * @param ready      whether pressing the button would do it
 * @param note       what the player is told below: why not, or that it cannot fail
 */
public record SmithingView(ItemStack weapon, Optional<ItemStack> next, WeaponState state, int maxLevel, double attack, double nextAttack,
                           Optional<Component> opens, List<Cost> costs, boolean ready, Component note) {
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
            ItemStack.CODEC.fieldOf("weapon").forGetter(SmithingView::weapon),
            ItemStack.CODEC.optionalFieldOf("next").forGetter(SmithingView::next),
            WeaponState.CODEC.fieldOf("state").forGetter(SmithingView::state),
            Codec.INT.fieldOf("max_level").forGetter(SmithingView::maxLevel),
            Codec.DOUBLE.fieldOf("attack").forGetter(SmithingView::attack),
            Codec.DOUBLE.fieldOf("next_attack").forGetter(SmithingView::nextAttack),
            ComponentSerialization.CODEC.optionalFieldOf("opens").forGetter(SmithingView::opens),
            Cost.CODEC.listOf().fieldOf("costs").forGetter(SmithingView::costs),
            Codec.BOOL.fieldOf("ready").forGetter(SmithingView::ready),
            ComponentSerialization.CODEC.fieldOf("note").forGetter(SmithingView::note)).apply(i, SmithingView::new));

    /** Nothing comes after this. */
    public boolean finished() {
        return state.level() >= maxLevel && next.isEmpty();
    }
}
