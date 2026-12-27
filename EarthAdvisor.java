package net.runelite.client.plugins.doom;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;

/**
 * Picks which two volatile earths to attack, so the earthen shield clears the acid that matters most: the columns west
 * of the middle that you fight in, then the row in the north where you wait for his charges, then any other.
 *
 * Tiles here are from the middle of those columns (51,61 in the log). Where that is comes from the volatile earths
 * themselves, which only ever appear on certain spots.
 */
class EarthAdvisor
{
	/** Every spot seen in 8 sets of about 22. */
	private static final int[][] SPOTS = {
		{-5, -8}, {-5, -3}, {-5, 8}, {-4, 3}, {-3, 0}, {-2, -5}, {-2, 6}, {-2, 10}, {-1, -9}, {0, -2}, {0,
		2}, {1, 8}, {2, -6}, {2, 1}, {2, 5}, {3, -10}, {4, 3}, {4, 10}, {5, -5}, {5, 7}, {6, -8}, {8, -10},
		{8, 4}, {9, -4}, {9, 1}, {9, 7}, {11, -8}, {11, -1}, {12, -5}, {12, 5}, {13, -11}, {13, -2}, {13,
		1}, {13, 8}
	};
	/** How much of a set has to be on those spots: there may be a few that weren't seen. */
	private static final double MATCH = 0.75;
	private static final int EAST_COLUMN = 1;
	private static final int MIDDLE_COLUMN = -1;
	private static final int WEST_COLUMN = -2;
	private static final int NORTH_ROW = 6;
	private static final int NORTH_ROW_FROM = -2;
	private static final int NORTH_ROW_TO = 5;
	/** Not ones further than this from the middle, which you'd have to leave your side for. */
	private static final int REACH = 10;
	/** Nor any further east than this while he's alive: you walk with the shield for cover, and it's full of acid there. */
	private static final int EAST_ALIVE = 3;

	static final class Weights
	{
		final int east;
		final int west;
		final int middle;
		final int north;

		Weights(int east, int west, int middle, int north)
		{
			this.east = east;
			this.west = west;
			this.middle = middle;
			this.north = north;
		}
	}

	static final class Pick
	{
		final WorldPoint first;
		final WorldPoint second;
		final double score;
		private final int total;
		private final int distance;

		private Pick(WorldPoint first, WorldPoint second, double score, int total, int distance)
		{
			this.first = first;
			this.second = second;
			this.score = score;
			this.total = total;
			this.distance = distance;
		}

		private boolean beats(Pick other)
		{
			if (other == null || score != other.score)
			{
				return other == null || score > other.score;
			}
			return total != other.total ? total > other.total : distance < other.distance;
		}
	}

	private EarthAdvisor()
	{
	}

	/** The middle of your columns, or null if these volatile earths aren't on the known spots. */
	static WorldPoint middle(Collection<WorldPoint> earths)
	{
		WorldPoint best = null;
		int most = 0;
		for (WorldPoint earth : earths)
		{
			for (int[] spot : SPOTS)
			{
				WorldPoint middle = earth.dx(-spot[0]).dy(-spot[1]);
				int matches = 0;
				for (int[] other : SPOTS)
				{
					if (earths.contains(middle.dx(other[0]).dy(other[1])))
					{
						matches++;
					}
				}
				if (matches > most)
				{
					most = matches;
					best = middle;
				}
			}
		}
		return most >= earths.size() * MATCH ? best : null;
	}

	/**
	 * @param earths the ones left to attack
	 * @param first the one already attacked, or null
	 * @param steps how many tiles the shield can clear before the shockwaves end and it goes, if he's alive
	 * @param alive whether you'll need the shield for cover
	 * @return the best two, or null if no pair clears any acid
	 */
	static Pick pick(Collection<WorldPoint> earths, WorldPoint first, WorldPoint middle, Set<WorldPoint> acid, int steps,
		boolean alive, Weights weights)
	{
		Pick best = null;
		for (WorldPoint to : first != null ? List.of(first) : earths)
		{
			if (first == null && !inReach(to, middle, alive))
			{
				continue;
			}
			for (WorldPoint from : earths)
			{
				if (from.equals(to) || !inReach(from, middle, alive))
				{
					continue;
				}
				double score = 0;
				int total = 0;
				List<WorldPoint> path = ShieldPathOverlay.path(from, to);
				for (int i = 0; i < path.size(); i++)
				{
					if (acid.contains(path.get(i)))
					{
						// Past the last shockwave it only gets there if he dies first
						score += weight(path.get(i), middle, weights) * (!alive || i < steps ? 1 : 0.5);
						total++;
					}
				}
				Pick pick = new Pick(to, from, score, total, from.distanceTo2D(middle) + to.distanceTo2D(middle));
				if (total > 0 && pick.beats(best))
				{
					best = pick;
				}
			}
		}
		return best;
	}

	private static boolean inReach(WorldPoint earth, WorldPoint middle, boolean alive)
	{
		return earth.distanceTo2D(middle) <= REACH && (!alive || earth.getX() - middle.getX() <= EAST_ALIVE);
	}

	static int weight(WorldPoint tile, WorldPoint middle, Weights weights)
	{
		int x = tile.getX() - middle.getX();
		int y = tile.getY() - middle.getY();
		int column = x == EAST_COLUMN ? weights.east : x == WEST_COLUMN ? weights.west : x == MIDDLE_COLUMN ? weights.middle : 0;
		int row = y == NORTH_ROW && x >= NORTH_ROW_FROM && x <= NORTH_ROW_TO ? weights.north : 0;
		return Math.max(column, row);
	}
}
