package dev.itzgamesgd.rpgmod.client.gear;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.mob.MobModelFile;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

/**
 * Armor with a shape of its own over the skin (decision 0076). A piece wears the look its {@code minecraft:equippable} names
 * as {@code asset_id}, if there is an {@code assets/rpgmod/worn/<id>.json}; {@code tools/items/build.py} makes those. The
 * game itself has no equipment of that name and so draws nothing.
 *
 * <p>Over it goes the ornament of the boss core the chestplate is marked with (decision 0100), from
 * {@code assets/rpgmod/worn_cores/<core>.json}, which {@code tools/items/cores.py} makes.
 */
public final class WornArmor extends RenderLayer<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private static final int FULL_LIGHT = 0xF000F0;

    private final Map<Identifier, Map<EquipmentSlot, Piece>> looks;
    private final Map<String, Ornament> ornaments;

    private WornArmor(RenderLayerParent<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> parent, ResourceManager resources) {
        super(parent);
        looks = read(resources, parent.getModel());
        ornaments = readOrnaments(resources, parent.getModel());
    }

    /** Everything built like a person can wear it. */
    public static void install() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, layers, context) -> {
            if (renderer.getModel() instanceof HumanoidModel<?>) layers.register(new WornArmor(person(renderer), context.getResourceManager()));
        });
    }

    /** A humanoid model is always drawn with a humanoid's state. */
    @SuppressWarnings("unchecked")
    private static RenderLayerParent<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> person(LivingEntityRenderer<?, ?, ?> renderer) {
        return (RenderLayerParent<HumanoidRenderState, HumanoidModel<HumanoidRenderState>>) (RenderLayerParent<?, ?>) renderer;
    }

    private static Map<Identifier, Map<EquipmentSlot, Piece>> read(ResourceManager resources, HumanoidModel<HumanoidRenderState> body) {
        Map<Identifier, Map<EquipmentSlot, Piece>> looks = new HashMap<>();
        for (Map.Entry<Identifier, Resource> file : resources.listResources("worn", path -> path.getNamespace().equals(RpgIds.MOD_ID) && path.getPath().endsWith(".json")).entrySet()) {
            String path = file.getKey().getPath();
            String id = path.substring("worn/".length(), path.length() - ".json".length());
            try (Reader reader = file.getValue().openAsReader()) {
                Map<EquipmentSlot, Piece> pieces = new EnumMap<>(EquipmentSlot.class);
                Identifier texture = RpgIds.id("textures/entity/worn/" + id + ".png");
                for (Map.Entry<String, JsonElement> slot : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("slots").entrySet()) {
                    pieces.put(EquipmentSlot.byName(slot.getKey()), new Piece((JsonObject) slot.getValue(), texture, body));
                }
                looks.put(RpgIds.id(id), pieces);
            } catch (IOException e) {
                throw new UncheckedIOException("worn armor " + id, e);
            }
        }
        return looks;
    }

    private static Map<String, Ornament> readOrnaments(ResourceManager resources, HumanoidModel<HumanoidRenderState> body) {
        Map<String, Ornament> ornaments = new HashMap<>();
        Identifier texture = RpgIds.id("textures/entity/worn/cores.png");
        for (Map.Entry<Identifier, Resource> file : resources.listResources("worn_cores", path -> path.getNamespace().equals(RpgIds.MOD_ID) && path.getPath().endsWith(".json")).entrySet()) {
            String path = file.getKey().getPath();
            String id = path.substring("worn_cores/".length(), path.length() - ".json".length());
            try (Reader reader = file.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                ornaments.put(id, new Ornament(new Piece(json.getAsJsonObject("plain"), texture, body),
                        json.has("glowing") ? Optional.of(new Piece(json.getAsJsonObject("glowing"), texture, body)) : Optional.empty()));
            } catch (IOException e) {
                throw new UncheckedIOException("ornament " + id, e);
            }
        }
        return ornaments;
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yaw, float pitch) {
        put(pose, collector, light, state, state.chestEquipment, EquipmentSlot.CHEST);
        put(pose, collector, light, state, state.legsEquipment, EquipmentSlot.LEGS);
        put(pose, collector, light, state, state.feetEquipment, EquipmentSlot.FEET);
        put(pose, collector, light, state, state.headEquipment, EquipmentSlot.HEAD);
        Ornament ornament = ItemMarks.bossCore(state.chestEquipment).map(ornaments::get).orElse(null);
        if (ornament == null) return;
        put(pose, collector, light, state, ornament.plain());
        ornament.glowing().ifPresent(piece -> put(pose, collector, FULL_LIGHT, state, piece));
    }

    private void put(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, ItemStack stack, EquipmentSlot slot) {
        Equippable goes = stack.get(DataComponents.EQUIPPABLE);
        if (goes == null || goes.slot() != slot || goes.assetId().isEmpty()) return;
        Piece piece = looks.getOrDefault(goes.assetId().get().identifier(), Map.of()).get(slot);
        if (piece != null) put(pose, collector, light, state, piece);
    }

    private static void put(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, Piece piece) {
        collector.submitModel(piece, state, pose, RenderTypes.armorCutoutNoCull(piece.texture), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
    }

    /** What a boss core looks like on its wearer. @param glowing what of it is as bright in the dark */
    private record Ornament(Piece plain, Optional<Piece> glowing) {
    }

    /** What is worn in one slot. Each of its parts moves with a part of the body. */
    private static final class Piece extends Model<HumanoidRenderState> {
        private final Identifier texture;
        private final HumanoidModel<HumanoidRenderState> body;
        private final Map<ModelPart, ModelPart> follows = new HashMap<>();

        Piece(JsonObject json, Identifier texture, HumanoidModel<HumanoidRenderState> body) {
            super(MobModelFile.parse(json).root(), RenderTypes::armorCutoutNoCull);
            this.texture = texture;
            this.body = body;
            ModelPart parts = root().getChild("root");
            follows.put(parts.getChild("head"), body.head);
            follows.put(parts.getChild("body"), body.body);
            follows.put(parts.getChild("right_arm"), body.rightArm);
            follows.put(parts.getChild("left_arm"), body.leftArm);
            follows.put(parts.getChild("right_leg"), body.rightLeg);
            follows.put(parts.getChild("left_leg"), body.leftLeg);
        }

        @Override
        public void setupAnim(HumanoidRenderState state) {
            super.setupAnim(state);
            // It is drawn after everyone was posed, so the body has to take this one's pose again.
            body.setupAnim(state);
            follows.forEach((part, limb) -> part.loadPose(limb.storePose()));
        }
    }
}
