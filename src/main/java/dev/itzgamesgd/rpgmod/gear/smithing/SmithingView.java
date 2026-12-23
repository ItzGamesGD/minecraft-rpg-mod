package dev.itzgamesgd.rpgmod.gear.smithing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * What the smithing window shows, filled in by the server.
 *
 * @param weapon     the player's weapon as it is now
 * @param attack     its attack now
 * @param nextAttack its attack after the next step, the same as now at the highest level
 * @param costs      materials for the next step, none at the highest level
 * @param outcome    what pressing the button would do, as {@link Smithing.Outcome} in lower case
 */
public record SmithingView(ItemStack weapon, WeaponState state, int maxLevel, double attack, double nextAttack,
                           int money, int price, List<Cost> costs, String outcome) {
    /** One material: the item to draw, how many the player has and how many it takes. */
    public record Cost(ItemStack icon, int have, int need) {
        static final Codec<Cost> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemStack.CODEC.fieldOf("icon").forGetter(Cost::icon),
                Codec.INT.fieldOf("have").forGetter(Cost::have),
                Codec.INT.fieldOf("need").forGetter(Cost::need)).apply(i, Cost::new));
    }

    public static final Codec<SmithingView> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemStack.CODEC.fieldOf("weapon").forGetter(SmithingView::weapon),
            WeaponState.CODEC.fieldOf("state").forGetter(SmithingView::state),
            Codec.INT.fieldOf("max_level").forGetter(SmithingView::maxLevel),
            Codec.DOUBLE.fieldOf("attack").forGetter(SmithingView::attack),
            Codec.DOUBLE.fieldOf("next_attack").forGetter(SmithingView::nextAttack),
            Codec.INT.fieldOf("money").forGetter(SmithingView::money),
            Codec.INT.fieldOf("price").forGetter(SmithingView::price),
            Cost.CODEC.listOf().fieldOf("costs").forGetter(SmithingView::costs),
            Codec.STRING.fieldOf("outcome").forGetter(SmithingView::outcome)).apply(i, SmithingView::new));

    public boolean atMaximum() {
        return state.level() >= maxLevel;
    }

    /** Whether pressing the button would raise the weapon. */
    public boolean ready() {
        return outcome.equals(Smithing.Outcome.DONE.key());
    }
}
