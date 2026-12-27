package net.runelite.client.plugins.doom;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Stroke;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * The path the earthen shield will take, once you've attacked one volatile earth and have the mouse over another. It
 * rises on the second and goes to the first: diagonally until it's in line, then straight (6 of 6 in the log). Only
 * the middle of the shield is shown, not all three tiles of its width: that's also the only part that clears acid, so
 * the acid on it is highlighted.
 */
class ShieldPathOverlay extends Overlay
{
	private static final Stroke STROKE = new BasicStroke(1);

	private final Client client;
	private final DoomPlugin plugin;
	private final DoomConfig config;

	@Inject
	private ShieldPathOverlay(Client client, DoomPlugin plugin, DoomConfig config)
	{
		super(plugin);
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		WorldPoint first = plugin.getFirstEarth();
		if (first == null || !config.shieldPath())
		{
			return null;
		}
		WorldPoint second = plugin.getSecondEarth();
		if (second == null)
		{
			second = hovered();
		}
		if (second == null || second.equals(first))
		{
			return null;
		}

		Set<WorldPoint> acid = new HashSet<>();
		for (GameObject pool : plugin.getAcid())
		{
			acid.add(pool.getWorldLocation());
		}
		graphics.setStroke(STROKE);
		for (WorldPoint tile : path(second, first))
		{
			graphics.setColor(acid.contains(tile) ? config.clearedColor() : config.shieldColor());
			fill(graphics, tile);
		}
		return null;
	}

	/** The volatile earth under the mouse, or null. */
	private WorldPoint hovered()
	{
		MenuEntry[] entries = client.getMenu().getMenuEntries();
		// The last entry is the left click
		for (int i = entries.length - 1; i >= 0; i--)
		{
			NPC npc = entries[i].getNpc();
			if (npc != null && npc.getId() == NpcID.DOM_SHOCKWAVE_PATH_NODE)
			{
				return npc.getWorldLocation();
			}
		}
		return null;
	}

	/** The tiles of the shield's middle, both ends included. */
	static List<WorldPoint> path(WorldPoint from, WorldPoint to)
	{
		List<WorldPoint> path = new ArrayList<>();
		WorldPoint tile = from;
		path.add(tile);
		while (tile.getX() != to.getX() || tile.getY() != to.getY())
		{
			tile = tile.dx(Integer.signum(to.getX() - tile.getX())).dy(Integer.signum(to.getY() - tile.getY()));
			path.add(tile);
		}
		return path;
	}

	private void fill(Graphics2D graphics, WorldPoint tile)
	{
		LocalPoint point = LocalPoint.fromWorld(client, tile);
		Polygon poly = point == null ? null : Perspective.getCanvasTilePoly(client, point);
		if (poly != null)
		{
			graphics.fill(poly);
			graphics.draw(poly);
		}
	}
}
