package dev.itzgamesgd.rpgmod.combat.skill;

import com.mojang.math.Axis;
import com.mojang.math.Transformation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** The great sword that falls out of the sky (decision 0101). It is only seen: whom it hits, {@link SkillCast} says. */
final class SkySword extends Display.ItemDisplay {
    /** The model stands on its tip, this far below its middle, in blocks. */
    private static final double TIP = 1.5;
    /** How deep it is in the ground in the end, of its length below the middle. */
    private static final double DEEP = 0.22;
    private static final int STANDS = 9;
    private static final int FADES = 4;

    private final int falls;
    private final double height;
    private final float size;
    private final float yaw;

    /** @param height from where it falls */
    SkySword(ServerLevel level, Vec3 ground, float yaw, double height, int falls, Identifier model, double size) {
        super(EntityTypes.ITEM_DISPLAY, level);
        this.falls = falls;
        this.height = height;
        this.size = (float) size;
        this.yaw = yaw;
        ItemStack what = new ItemStack(Items.PAPER);
        what.set(DataComponents.ITEM_MODEL, model);
        setItemStack(what);
        setItemTransform(ItemDisplayContext.NONE);
        setBrightnessOverride(new Brightness(15, 15));
        setViewRange(2);
        setPos(ground);
        place(0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (tickCount > falls + STANDS + FADES) discard();
        else place(tickCount);
    }

    private void place(int tick) {
        double fallen = Math.min(1, (double) (tick + 1) / falls);
        // Faster and faster.
        double up = height * (1 - fallen * fallen);
        float left = Math.min(1, (falls + STANDS + FADES - tick) / (float) FADES);
        Matrix4f how = new Matrix4f().translate(0, (float) (TIP * size * (1 - DEEP) + up), 0).rotate(Axis.YP.rotationDegrees(-yaw)).rotate(Axis.ZP.rotationDegrees(4))
                .scale(size * left, size, size * left);
        setTransformationInterpolationDelay(0);
        setTransformationInterpolationDuration(1);
        setTransformation(new Transformation(how));
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
