package dev.itzgamesgd.rpgmod.level.hunting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.level.hunting.HuntingReward.Amount;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** Decision 0023: how much one kill gives. */
class HuntingRewardTest {
    @Test
    void aRollStaysInRangeAndComesUpAboutAsOftenAsItsChance() {
        HuntingReward reward = new HuntingReward(Set.of(Identifier.parse("minecraft:zombie")), new Amount(1, 6, 10),
                Map.of("iron_scrap", new Amount(0.7, 1, 2)));
        RandomSource random = RandomSource.create(1);
        int kills = 10_000;
        int withScrap = 0;
        for (int i = 0; i < kills; i++) {
            HuntingReward.Loot loot = reward.roll(random);
            assertTrue(loot.money() >= 6 && loot.money() <= 10, "money " + loot.money());
            Integer scrap = loot.materials().get("iron_scrap");
            if (scrap == null) continue;
            assertTrue(scrap == 1 || scrap == 2, "scrap " + scrap);
            withScrap++;
        }
        assertEquals(0.7, withScrap / (double) kills, 0.03);
    }

    @Test
    void amountsThatMakeNoSenseAreRefused() {
        for (String broken : new String[] {"5", "{\"min\": 1}", "{\"min\": 0, \"max\": 1}", "{\"min\": 3, \"max\": 2}",
                "{\"min\": 1, \"max\": 2.5}", "{\"min\": 1, \"max\": 1, \"chance\": 0}", "{\"min\": 1, \"max\": 1, \"chance\": 1.5}"}) {
            assertThrows(IllegalArgumentException.class, () -> Amount.parse(JsonParser.parseString(broken), "money"), broken);
        }
        assertEquals(new Amount(1, 2, 4), Amount.parse(JsonParser.parseString("{\"min\": 2, \"max\": 4}"), "money"));
    }
}
