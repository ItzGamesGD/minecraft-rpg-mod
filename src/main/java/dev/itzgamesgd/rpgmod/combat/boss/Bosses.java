package dev.itzgamesgd.rpgmod.combat.boss;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** The bosses' entity types and files. The bandit chief comes out at his own place ({@link BossSites}), the others because the story brings them. */
public final class Bosses {
    /** What a boss has besides its file: a body and a voice. */
    public enum Kind {
        BANDIT_CHIEF("bandit_chief", 0.8F, 2.4F, 0xFFD9A0, SoundEvents.VINDICATOR_HURT, SoundEvents.VINDICATOR_DEATH),
        /** The first boss of the story (decision 0058). A violet stone sticks in its chest. */
        GOBLIN_LEADER("goblin_leader", 0.9F, 2.1F, 0xD8F0A0, SoundEvents.PIGLIN_HURT, SoundEvents.PIGLIN_DEATH),
        /** The knight of the training yard, who fights like a boss but only to teach (decision 0063). */
        SPARRING_KNIGHT("sparring_knight", 0.7F, 2.0F, 0xE8F0FF, SoundEvents.VINDICATOR_HURT, SoundEvents.VINDICATOR_DEATH),
        /** Whom the buyer of the violet stones brought along. Halfway through the fight they grow out of him (decision 0072). */
        STONE_MERCENARY("stone_mercenary", 0.8F, 2.3F, 0xCDA8FF, SoundEvents.VINDICATOR_HURT, SoundEvents.VINDICATOR_DEATH),
        /** The hooded one, whom one meets again in the old ruin. It is not killed: with the stones gone it is an elf again (decision 0094). */
        FALLEN_ELF("fallen_elf", 0.7F, 2.1F, 0xB070FF, SoundEvents.ILLUSIONER_HURT, SoundEvents.AMETHYST_CLUSTER_BREAK);

        private final String id;
        private final float width;
        private final float height;
        /** Of what its weapon leaves in the air. */
        final int color;
        final SoundEvent hurt;
        final SoundEvent death;

        Kind(String id, float width, float height, int color, SoundEvent hurt, SoundEvent death) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.color = color;
            this.hurt = hurt;
            this.death = death;
        }

        public String id() {
            return id;
        }
    }

    /** A blow no guard can turn aside; the tag {@code bypasses_shield} says so. */
    public static final ResourceKey<DamageType> HEAVY_BLOW = ResourceKey.create(Registries.DAMAGE_TYPE, RpgIds.id("heavy_blow"));

    private static final Map<Kind, EntityType<Boss>> TYPES = new EnumMap<>(Kind.class);
    private static DataFolder<BossPlan> plans;

    private Bosses() {
    }

    public static EntityType<Boss> type(Kind kind) {
        return TYPES.get(kind);
    }

    /** The kind an entity type belongs to, if it is a boss. */
    static Optional<Kind> kind(Identifier type) {
        return Arrays.stream(Kind.values()).filter(kind -> RpgIds.id(kind.id).equals(type)).findFirst();
    }

    /** How this boss fights. */
    public static BossPlan plan(EntityType<?> type) {
        return plans.get(BuiltInRegistries.ENTITY_TYPE.getKey(type)).orElse(BossPlan.FALLBACK);
    }

    /** Registers them. Called once by the combat module. */
    public static void install() {
        plans = DataFolders.register("bosses", (id, json) -> BossPlan.parse(json), (files, problem) -> {
            for (Kind kind : Kind.values()) if (!files.containsKey(RpgIds.id(kind.id))) problem.accept("nothing says how " + kind.id + " fights");
            files.forEach((id, plan) -> {
                if (!BuiltInRegistries.ITEM.containsKey(plan.weapon())) problem.accept("bosses/" + id + ": no item is called " + plan.weapon());
                plan.thrown().filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).ifPresent(item -> problem.accept("bosses/" + id + ": no item is called " + item));
            });
            files.forEach((id, plan) -> plan.site().map(site -> site.minions().mob()).filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob))
                    .ifPresent(mob -> problem.accept("bosses/" + id + ": no mob is called " + mob)));
            files.forEach((id, plan) -> plan.site().ifPresent(site -> {
                site.callWhen().check(text -> problem.accept("bosses/" + id + ": " + text));
                site.beatenWhen().check(text -> problem.accept("bosses/" + id + ": " + text));
            }));
        });
        for (Kind kind : Kind.values()) {
            ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id(kind.id));
            EntityType<Boss> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder
                    .<Boss>of((t, level) -> new Boss(t, level, kind), MobCategory.MONSTER)
                    .sized(kind.width, kind.height).eyeHeight(kind.height * 0.875F).clientTrackingRange(8).notInPeaceful().noLootTable().build(key));
            TYPES.put(kind, type);
            FabricDefaultAttributeRegistry.register(type, Boss.attributes());
        }
    }
}
