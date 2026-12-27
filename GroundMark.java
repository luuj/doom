package net.runelite.client.plugins.doom;

import net.runelite.api.coords.LocalPoint;

/** A tile one of Doom's attacks is about to land on. */
class GroundMark
{
	final LocalPoint tile;
	int ticks;

	GroundMark(LocalPoint tile, int ticks)
	{
		this.tile = tile;
		this.ticks = ticks;
	}
}
