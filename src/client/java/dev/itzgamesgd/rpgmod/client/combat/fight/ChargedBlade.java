package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.serialization.MapCodec;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperties;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** {@code rpgmod:charged} in an item's model file: whether whoever holds it has a skill on it that waits for the next blow (decision 0102). */
public record ChargedBlade() implements ConditionalItemModelProperty {
    private static final MapCodec<ChargedBlade> CODEC = MapCodec.unit(new ChargedBlade());

    /** Called once when the client starts. */
    public static void install() {
        ConditionalItemModelProperties.ID_MAPPER.put(RpgIds.id("charged"), CODEC);
    }

    @Override
    public boolean get(ItemStack stack, ClientLevel level, LivingEntity owner, int seed, ItemDisplayContext context) {
        return owner != null && owner.getMainHandItem() == stack && Flames.charged(owner.getId());
    }

    @Override
    public MapCodec<ChargedBlade> type() {
        return CODEC;
    }
}
