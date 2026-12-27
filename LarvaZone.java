package net.runelite.client.plugins.doom;

import lombok.Getter;
import net.runelite.api.NPC;
import net.runelite.api.coords.WorldPoint;

/**
 * The area a larva explodes in when it dies, anchored to its true (server-side) tile at death.
 */
@Getter
class LarvaZone
{
	/** Tiles the explosion reaches beyond the larva on every side. */
	static final int RADIUS = 1;

	/** The larva this area belongs to, so a wrong prediction can be withdrawn. */
	private final NPC npc;
	/** South-west tile of the larva's footprint when it died (moved to the real death tile if it was predicted). */
	WorldPoint southWestTile;
	private final int npcSize;
	private final int totalTicks;
	int ticksRemaining;
	/** True for a predicted kill whose lethal hit hasn't landed yet. */
	boolean awaitingHit;
	/**
	 * Whether the countdown is running. A predicted area normally counts down through the projectile's
	 * travel time; it's only paused if no projectile could be found to time it, until the hit lands.
	 */
	boolean counting = true;

	/** Whether the explosion will hit Doom too: then it does you no damage. */
	boolean safe;

	LarvaZone(NPC npc, WorldPoint southWestTile, int npcSize, int ticks)
	{
		this.npc = npc;
		this.southWestTile = southWestTile;
		this.npcSize = npcSize;
		this.totalTicks = ticks;
		this.ticksRemaining = ticks;
	}

	/** Side length in tiles of the square drawn: the footprint plus one tile on every side. */
	int getAreaSize()
	{
		return npcSize + 2 * RADIUS;
	}
}
