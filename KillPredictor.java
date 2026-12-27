package net.runelite.client.plugins.doom;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Works out when Doom dies from your shots in the air. Your XP drop gives a shot's damage the moment you fire, and never
 * more than the hp he has left.
 *
 * The XP per damage goes with his XP bonus. It starts from the wiki's 62.5% and is then learned from your own hits, for
 * each max hp he can have, in case it changes with the delve.
 */
class KillPredictor
{
	private static final double COMBAT_XP = 4.0;
	private static final double HITPOINTS_XP = 4.0 / 3.0;
	private static final double WIKI_BONUS = 1.625;

	private static final class Shot
	{
		/** The damage without any bonus. */
		private final double xpDamage;
		private final int lands;
		private final boolean teaches;

		private Shot(double xpDamage, int lands, boolean teaches)
		{
			this.xpDamage = xpDamage;
			this.lands = lands;
			this.teaches = teaches;
		}
	}

	private static final class Rate
	{
		private double xpDamage;
		private int damage;
	}

	private final Deque<Shot> shots = new ArrayDeque<>();
	private final Map<Integer, Rate> rates = new HashMap<>();

	void clearShots()
	{
		shots.clear();
	}

	/**
	 * @param combatXp the XP in Attack, Strength, Defence and Ranged, or 0 for magic, which adds XP for the spell itself
	 * @param lands the tick it lands
	 * @param teaches whether to learn the XP bonus from it: not melee, which can get bonus damage for stopping his beam
	 */
	void onShot(int combatXp, int hitpointsXp, int lands, boolean teaches)
	{
		shots.add(new Shot(combatXp > 0 ? combatXp / COMBAT_XP : hitpointsXp / HITPOINTS_XP, lands, teaches));
	}

	/** Your hits on him this tick, together. */
	void onHit(int damage, int maxHp, int tick)
	{
		for (Iterator<Shot> i = shots.iterator(); i.hasNext(); )
		{
			Shot shot = i.next();
			if (Math.abs(shot.lands - tick) <= 1)
			{
				i.remove();
				if (shot.teaches)
				{
					Rate rate = rates.computeIfAbsent(maxHp, k -> new Rate());
					rate.xpDamage += shot.xpDamage;
					rate.damage += damage;
				}
				return;
			}
		}
	}

	/** XP bonuses come in steps of 2.5%. */
	double bonus(int maxHp)
	{
		Rate rate = rates.get(maxHp);
		return rate == null ? WIKI_BONUS : Math.max(1, Math.round(rate.xpDamage / rate.damage * 40) / 40.0);
	}

	/** Ticks until the shot that kills him lands, or 0 if none in the air does. */
	int ticksToKill(int hp, int maxHp, int tick)
	{
		// Landed, or missed him somehow
		shots.removeIf(shot -> shot.lands < tick);
		double bonus = bonus(maxHp);
		int left = hp;
		for (Shot shot : shots)
		{
			left -= (int) Math.round(shot.xpDamage / bonus);
			if (left <= 0)
			{
				return hp <= 0 ? 0 : Math.max(0, shot.lands - tick);
			}
		}
		return 0;
	}
}
