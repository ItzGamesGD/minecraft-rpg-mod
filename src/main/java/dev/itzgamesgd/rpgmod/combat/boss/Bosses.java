package dev.itzgamesgd.rpgmod.combat.boss;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import java.util.List;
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
    private static final String SPARRING_KNIGHT_ID = "sparring_knight";

    private static EntityType<Boss> banditChief;
    private static EntityType<Boss> sparringKnight;
    private static DataFolder<BossPlan> plans;

    private Bosses() {
    }

    public static EntityType<Boss> banditChief() {
        return banditChief;
    }

    /** The knight of the training yard, who fights like a boss but only to teach (decision 0063). */
    public static EntityType<Boss> sparringKnight() {
        return sparringKnight;
    }

    /** How this boss fights. */
    public static BossPlan plan(EntityType<?> type) {
        return plans.get(BuiltInRegistries.ENTITY_TYPE.getKey(type)).orElse(BossPlan.FALLBACK);
    }

    /** Registers them. Called once by the combat module. */
    public static void install() {
        plans = DataFolders.register("bosses", (id, json) -> BossPlan.parse(json), (files, problem) -> {
            for (String boss : List.of(BANDIT_CHIEF_ID, SPARRING_KNIGHT_ID)) {
                if (!files.containsKey(RpgIds.id(boss))) problem.accept("nothing says how " + boss + " fights");
            }
            files.forEach((id, plan) -> {
                if (!BuiltInRegistries.ITEM.containsKey(plan.weapon())) problem.accept("bosses/" + id + ": no item is called " + plan.weapon());
            });
            files.forEach((id, plan) -> plan.site().map(site -> site.minions().mob()).filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob))
                    .ifPresent(mob -> problem.accept("bosses/" + id + ": no mob is called " + mob)));
            files.forEach((id, plan) -> plan.site().ifPresent(site -> {
                site.callWhen().check(text -> problem.accept("bosses/" + id + ": " + text));
                site.beatenWhen().check(text -> problem.accept("bosses/" + id + ": " + text));
            }));
        });
        banditChief = register(BANDIT_CHIEF_ID, 0.8F, 2.4F);
        sparringKnight = register(SPARRING_KNIGHT_ID, 0.7F, 2.0F);
    }

    private static EntityType<Boss> register(String id, float width, float height) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, RpgIds.id(id));
        EntityType<Boss> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Boss>of(Boss::new, MobCategory.MONSTER)
                .sized(width, height).eyeHeight(height * 0.875F).clientTrackingRange(8).notInPeaceful().noLootTable().build(key));
        FabricDefaultAttributeRegistry.register(type, Boss.attributes());
        return type;
    }
}
