package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * {@code rpgmod:living_blade} in an item's model file: what goes on and on along the blade of a rune's sword (decision 0103).
 * Fire burns on all of it, lightning breaks out of it, wind runs around it, cold falls off it. It is a layer over the sword
 * itself, in whatever hand, window or place that is.
 *
 * <pre>{@code
 * { "type": "rpgmod:living_blade", "base": "rpgmod:item/rune_sword_fire", "look": "fire", "grade": 2,
 *   "blade": [10.3, 27, 31.4, 2.3, 1] }   // written by tools/items/rune_swords.py, see Blade
 * }</pre>
 */
public final class LivingBlade implements ItemModel, SpecialModelRenderer<LivingBlade.Seen> {
    /**
     * Where the blade is in the model, in sixteenths of a block. It stands upright in the middle, its edges to the left and right.
     *
     * @param low  where it begins, {@code point} where it gets narrower and {@code ends} where it ends
     * @param wide half its width, and {@code deep} half its thickness
     */
    record Blade(float low, float point, float ends, float wide, float deep) {
        private static final Codec<Blade> CODEC = Codec.FLOAT.listOf(5, 5).xmap(all -> new Blade(all.get(0), all.get(1), all.get(2), all.get(3), all.get(4)),
                blade -> List.of(blade.low, blade.point, blade.ends, blade.wide, blade.deep));

        /** Half its width at that height. */
        float half(float y) {
            return y <= point ? wide : wide * Math.max(0, ends - y) / (ends - point);
        }
    }

    /**
     * One sword at one moment.
     *
     * @param charged whether a skill waits in it for the next blow (decision 0102)
     * @param window  whether it is in a window, where everything is seen from the front; also on the anvil, which is no place the game knows
     */
    record Seen(boolean charged, boolean window) {
    }

    private final Blade blade;
    private final BladeLook look;
    private final int grade;
    private final ModelRenderProperties properties;
    private final Matrix4fc place;
    private final Supplier<Vector3fc[]> extents;

    private LivingBlade(Unbaked from, ModelRenderProperties properties, Matrix4fc place) {
        blade = from.blade;
        look = from.look;
        grade = from.grade;
        this.properties = properties;
        this.place = new Matrix4f(place);
        Vector3fc[] ends = {new Vector3f(0.5F, blade.low / 16, 0.5F), new Vector3f(0.5F, blade.ends / 16, 0.5F)};
        extents = () -> ends;
    }

    /** Called once when the client starts. */
    public static void install() {
        ItemModels.ID_MAPPER.put(RpgIds.id("living_blade"), Unbaked.CODEC);
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext context, ClientLevel level, ItemOwner owner, int seed) {
        LivingEntity who = owner == null ? null : owner.asLivingEntity();
        Seen seen = new Seen(who != null && who.getMainHandItem() == stack && Bodies.charged(who.getId()), context == ItemDisplayContext.GUI || context == ItemDisplayContext.NONE);
        output.appendModelIdentityElement(this);
        output.appendModelIdentityElement(seen);
        output.setAnimated();
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setExtents(extents);
        layer.setLocalTransform(place);
        layer.setupSpecialModel(this, seen);
        properties.applyToLayer(layer, context);
    }

    @Override
    public void submit(Seen seen, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
        look.draw(new BladeBrush(pose.last().pose(), seen.window), blade, seen.charged ? grade + 1 : grade, seen, FightEffects.now(),
                (type, drawn) -> collector.submitCustomGeometry(pose, type, (at, buffer) -> drawn.to(at, buffer)));
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        for (Vector3fc one : extents.get()) output.accept(one);
    }

    @Override
    public Seen extractArgument(ItemStack stack) {
        return new Seen(false, false);
    }

    public record Unbaked(Identifier base, BladeLook look, int grade, Blade blade) implements ItemModel.Unbaked {
        private static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(each -> each.group(
                Identifier.CODEC.fieldOf("base").forGetter(Unbaked::base),
                BladeLook.CODEC.fieldOf("look").forGetter(Unbaked::look),
                Codec.INT.fieldOf("grade").forGetter(Unbaked::grade),
                Blade.CODEC.fieldOf("blade").forGetter(Unbaked::blade)).apply(each, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return CODEC;
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            resolver.markDependency(base);
        }

        @Override
        public ItemModel bake(ItemModel.BakingContext context, Matrix4fc place) {
            ResolvedModel model = context.blockModelBaker().getModel(base);
            return new LivingBlade(this, ModelRenderProperties.fromResolvedModel(context.blockModelBaker(), model, model.getTopTextureSlots()), place);
        }
    }
}
