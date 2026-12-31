package dev.itzgamesgd.rpgmod.combat;

import dev.itzgamesgd.rpgmod.combat.boss.Ambushes;
import dev.itzgamesgd.rpgmod.combat.boss.BossSites;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.classes.WeaponReissue;
import dev.itzgamesgd.rpgmod.combat.dummy.Dummies;
import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.pack.Packs;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.combat.skill.Techniques;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.combat.status.Vitals;
import dev.itzgamesgd.rpgmod.core.BossCoreLookup;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.GrowthLookup;
import dev.itzgamesgd.rpgmod.core.HuntLookup;
import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RaidLookup;
import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.RuneLookup;
import dev.itzgamesgd.rpgmod.core.StartLookup;
import dev.itzgamesgd.rpgmod.core.StoryLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.VoiceLookup;
import dev.itzgamesgd.rpgmod.core.WeaponLookup;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import java.util.Optional;

/** Combat: classes, skill trees, elite camps and field bosses. For now, the start flow: picking a class (decision 0017). */
public final class CombatModule implements RpgModule {
    @Override
    public String id() {
        return "combat";
    }

    @Override
    public void initialize(RpgServices services) {
        CombatMoves.install(() -> services.find(BossCoreLookup.class));
        FightLooks.install(() -> services.find(RuneLookup.class));
        Goblins.install(services.require(RegionLookup.class), services.require(PlaceLookup.class));
        Bosses.install();
        BossSites.install(services.require(PlaceLookup.class), () -> services.find(VoiceLookup.class));
        Ambushes.install(services.require(TrailLookup.class), services.require(PlaceLookup.class), () -> services.find(StoryLookup.class),
                () -> services.find(NpcLookup.class), () -> services.find(VoiceLookup.class));
        Dummies.install(services.require(PlaceLookup.class));
        RaidLookup raids = Packs.raids();
        services.register(RaidLookup.class, raids);
        services.register(HuntLookup.class, Packs.install(services.require(TrailLookup.class), services.require(PlaceLookup.class), raids));
        ClassSelection selection = ClassSelection.install(services);
        services.register(StartLookup.class, selection);
        GrowthLookup growth = services.require(GrowthLookup.class);
        Vitals vitals = Vitals.install(selection.choice(), growth);
        Techniques.install(() -> services.find(WeaponLookup.class));
        Skills skills = Skills.install(selection.choice(), growth, vitals, () -> services.find(RuneLookup.class));
        services.register(CombatLookup.class, Status.install(vitals, growth, skills, () -> services.find(WeaponLookup.class), () -> services.find(RuneLookup.class),
                () -> services.find(BossCoreLookup.class)));
        Interactions.register(RpgIds.id("reissue_weapon"), (player, stillThere) ->
                Optional.of(WeaponReissue.reissue(player, selection.choice())));
    }
}
