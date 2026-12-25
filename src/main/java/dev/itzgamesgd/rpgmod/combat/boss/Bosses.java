package dev.itzgamesgd.rpgmod.combat.boss;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** The bosses' entity types and files. Nothing brings them out by itself yet; operators use {@code /summon}. */
public final class Bosses {
    /** A blow no guard can turn aside; the tag {@code bypasses_shield} says so. */
    static final ResourceKey<DamageType> HEAVY_BLOW = ResourceKey.create(Registries.DAMAGE_TYPE, RpgIds.id("heavy_blow"));
    private static final String BANDIT_CHIEF_ID = "bandit_chief";

    private static EntityType<Boss> banditChief;
    private static DataFolder<BossPlan> plans;

    private Bosses() {
    }

    public static EntityType<Boss> banditChief() {
        return banditChief;
    }

    /** How this boss fights. */
    public static BossPlan plan(EntityType<?> type) {
        return plans.get(BuiltInRegistries.ENTITY_TYPE.getKey(type)).orElse(BossPlan.FALLBACK);
    }

    /** Registers them. Called once by the combat module. */
    public static void install() {
        plans = DataFolders.register("bosses", (id, json) -> BossPlan.parse(json), (files, problem) -> {
            if (!files.containsKey(RpgIds.id(BANDIT_CHIEF_ID))) problem.accept("nothing says how " + BANDIT_CHIEF_ID + " fights");
            files.forEach((id, plan) -> plan.site().map(site -> site.minions().mob()).filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob))
                    .ifPresent(mob -> problem.accept("bosses/" + id + ": no mob is called " + mob)));
            files.forEach((id, plan) -> plan.site().ifPresent(site -> {
                site.callWhen().check(text -> problem.accept("bosses/" + id + ": " + text));
                site.beatenWhen().check(text -> problem.accept("bosses/" + id + ": " + text));
            }));
        });
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id(BANDIT_CHIEF_ID));
        banditChief = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Boss>of(Boss::new, MobCategory.MONSTER)
                .sized(0.8F, 2.4F).eyeHeight(2.1F).clientTrackingRange(8).notInPeaceful().noLootTable().build(key));
        FabricDefaultAttributeRegistry.register(banditChief, Boss.attributes());
    }
}
