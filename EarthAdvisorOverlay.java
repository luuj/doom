package net.runelite.client.plugins.doom;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Stroke;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

/** Marks the two volatile earths to attack, 1 and then 2 (see EarthAdvisor). */
class EarthAdvisorOverlay extends Overlay
{
	private static final Stroke STROKE = new BasicStroke(3);
	private static final int FILL_ALPHA = 60;

	private final Client client;
	private final DoomPlugin plugin;
	private final DoomConfig config;

	@Inject
	private EarthAdvisorOverlay(Client client, DoomPlugin plugin, DoomConfig config)
	{
		super(plugin);
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
		setPriority(PRIORITY_HIGH);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		EarthAdvisor.Pick pick = plugin.getEarthPick();
		if (pick == null || !config.suggestEarths())
		{
			return null;
		}
		Font oldFont = graphics.getFont();
		graphics.setFont(config.earthFont().getFont());
		if (plugin.getFirstEarth() == null)
		{
			mark(graphics, pick.first, "1");
		}
		mark(graphics, pick.second, "2");
		graphics.setFont(oldFont);
		return null;
	}

	private void mark(Graphics2D graphics, WorldPoint tile, String text)
	{
		LocalPoint point = LocalPoint.fromWorld(client, tile);
		Polygon poly = point == null ? null : Perspective.getCanvasTilePoly(client, point);
		if (poly == null)
		{
			return;
		}
		Color color = config.suggestColor();
		OverlayUtil.renderPolygon(graphics, poly, color, new Color(color.getRed(), color.getGreen(), color.getBlue(), FILL_ALPHA), STROKE);
		Point at = Perspective.getCanvasTextLocation(client, graphics, point, text, 0);
		if (at != null)
		{
			OverlayUtil.renderTextLocation(graphics, at, text, color);
		}
	}
}
