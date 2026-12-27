package net.runelite.client.plugins.doom;

import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Stroke;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.Perspective;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Marks the acid pools on the floor. */
class AcidOverlay extends Overlay
{
	private static final Stroke STROKE = new BasicStroke(1);

	private final Client client;
	private final DoomPlugin plugin;
	private final DoomConfig config;

	@Inject
	private AcidOverlay(Client client, DoomPlugin plugin, DoomConfig config)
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
		if (plugin.getAcid().isEmpty() || !config.acidPools())
		{
			return null;
		}

		graphics.setColor(config.acidColor());
		graphics.setStroke(STROKE);
		for (GameObject pool : plugin.getAcid())
		{
			Polygon poly = Perspective.getCanvasTileAreaPoly(client, pool.getLocalLocation(), pool.sizeX());
			if (poly != null)
			{
				graphics.fill(poly);
				graphics.draw(poly);
			}
		}
		return null;
	}
}
