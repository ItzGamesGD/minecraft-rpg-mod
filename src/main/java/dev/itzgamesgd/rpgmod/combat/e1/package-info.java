/**
 * Experiment E1 (decision 0009): one-handed sword combat against one elite, in two styles that differ only in
 * how a defended attack is rewarded (parry and groggy, or dodge and counter). Gray box: vanilla blocks, mob,
 * particles and sounds only.
 *
 * <p>The plain Java classes ({@link dev.itzgamesgd.rpgmod.combat.e1.E1Config},
 * {@link dev.itzgamesgd.rpgmod.combat.e1.EliteBrain}, {@link dev.itzgamesgd.rpgmod.combat.e1.ComboTracker},
 * {@link dev.itzgamesgd.rpgmod.combat.e1.DefenseState}, {@link dev.itzgamesgd.rpgmod.combat.e1.Shapes},
 * {@link dev.itzgamesgd.rpgmod.combat.e1.RunLog}) are plain Java and covered by unit tests. The rest connect
 * them to the game.
 */
package dev.itzgamesgd.rpgmod.combat.e1;
