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
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Projectile;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

/**
 * Doom's own attacks: the tiles they'll land on, the ticks on his projectiles, and over him his hp, rock throw
 * and attack counters, the volatile earth countdown and when he'll die.
 */
class AttackOverlay extends Overlay
{
	private static final Stroke STROKE = new BasicStroke(1);
	private static final int CYCLES_PER_TICK = 30;
	private static final int RENDER_DISTANCE = 12;
	private static final float HP_SIZE = 12f;
	private static final int SHIELD_HP = 500;
	/** His max hp at delve 3, the first with a shield. */
	private static final int FIRST_SHIELD_MAX_HP = 575;
	/** Red from this share (%): within 5% above the 75% he gets his first shield at. */
	private static final int NEAR_SHIELD = 80;
	/** How many tiles wide Doom is. */
	private static final int SIZE = 5;

	private final Client client;
	private final DoomPlugin plugin;
	private final DoomConfig config;

	@Inject
	private AttackOverlay(Client client, DoomPlugin plugin, DoomConfig config)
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
		Font oldFont = graphics.getFont();
		if (config.chargeLane() && !plugin.getLane().isEmpty())
		{
			renderLane(graphics);
		}
		if (config.groundMarks() && !plugin.getGroundMarks().isEmpty())
		{
			renderGround(graphics);
		}
		boolean charging = config.meleeCharge() && plugin.isMeleeCharge() && plugin.getDoom() != null;
		if (charging)
		{
			renderCharge(graphics, plugin.getDoom());
		}
		if (config.projectileTicks() && !plugin.getProjectiles().isEmpty())
		{
			renderProjectiles(graphics);
		}
		if (config.throwCounter() && plugin.getThrower() != null)
		{
			graphics.setFont(config.throwFont().getFont());
			String text = Integer.toString(plugin.getThrowTicks());
			Point point = plugin.getThrower().getCanvasTextLocation(graphics, text, 0);
			if (point != null)
			{
				OverlayUtil.renderTextLocation(graphics, point, text, charging ? config.meleeChargeColor() : config.throwColor());
			}
		}
		// The attack he won't live to make isn't worth showing
		boolean dying = config.killCounter() && plugin.getKillTicks() > 0;
		if (plugin.getDoom() != null && (dying || config.attackCounter() && plugin.getAttackTicks() > 0))
		{
			graphics.setFont(config.throwFont().getFont());
			String text = Integer.toString(dying ? plugin.getKillTicks() : plugin.getAttackTicks());
			Point point = plugin.getDoom().getCanvasTextLocation(graphics, text, 0);
			if (point != null)
			{
				// A line down, clear of the others
				OverlayUtil.renderTextLocation(graphics, new Point(point.getX(), point.getY() + graphics.getFontMetrics().getHeight()),
					text, dying ? config.killColor() : config.attackColor());
			}
		}
		if (config.hp() && plugin.getDoom() != null)
		{
			renderHp(graphics, plugin.getDoom());
		}
		if (plugin.getEarthTicks() > 0 && plugin.getDoom() != null)
		{
			int ticks = plugin.getEarthTicks();
			String text = Integer.toString(ticks);
			graphics.setFont(config.earthFont().getFont());
			Point point = plugin.getDoom().getCanvasTextLocation(graphics, text, 0);
			if (point != null)
			{
				// Above the rock throw counter and his hp
				int up = graphics.getFontMetrics(config.throwFont().getFont()).getHeight() + graphics.getFontMetrics(hpFont()).getHeight();
				OverlayUtil.renderTextLocation(graphics, new Point(point.getX(), point.getY() - up),
					text, ticks <= 5 ? Color.RED : ticks <= 10 ? Color.ORANGE : Color.WHITE);
			}
		}
		graphics.setFont(oldFont);
		return null;
	}

	private void renderLane(Graphics2D graphics)
	{
		graphics.setColor(config.laneColor());
		for (WorldPoint tile : plugin.getLane())
		{
			LocalPoint point = LocalPoint.fromWorld(client, tile);
			Polygon poly = point == null ? null : Perspective.getCanvasTilePoly(client, point);
			if (poly != null)
			{
				graphics.fill(poly);
			}
		}
	}

	private Font hpFont()
	{
		return config.throwFont().getFont().deriveFont(HP_SIZE);
	}

	/** Straight from his health bar, on the line above the rock throw counter. */
	private void renderHp(Graphics2D graphics, NPC doom)
	{
		int hp = client.getVarbitValue(VarbitID.HPBAR_HUD_HP);
		int max = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
		if (hp <= 0 || max < SHIELD_HP)
		{
			// The bar isn't his yet
			return;
		}
		// The share is rounded up, so it only reads 0 at 0
		String text = "HP: " + hp + "/" + max + " (" + (hp * 100 + max - 1) / max + "%)";
		int up = graphics.getFontMetrics(config.throwFont().getFont()).getHeight();
		graphics.setFont(hpFont());
		Point point = doom.getCanvasTextLocation(graphics, text, 0);
		if (point != null)
		{
			OverlayUtil.renderTextLocation(graphics, new Point(point.getX(), point.getY() - up), text,
				hpColor(hp, max, plugin.isShielded()));
		}
	}

	/** @param shielded whether he's had his shield up yet */
	static Color hpColor(int hp, int max, boolean shielded)
	{
		if (max == SHIELD_HP)
		{
			return Color.CYAN;
		}
		// His first shield comes 2 to 14 ticks after he gets to 75% (11 of 11 in the log)
		return !shielded && max >= FIRST_SHIELD_MAX_HP && hp * 100 <= max * NEAR_SHIELD ? Color.RED : Color.GREEN;
	}

	private void renderCharge(Graphics2D graphics, NPC doom)
	{
		// His own tile is the south-west one
		LocalPoint tile = LocalPoint.fromWorld(client, doom.getWorldLocation());
		int middle = (SIZE - 1) * Perspective.LOCAL_HALF_TILE_SIZE;
		Polygon poly = tile == null ? null : Perspective.getCanvasTileAreaPoly(client, tile.plus(middle, middle), SIZE);
		if (poly != null)
		{
			Color color = config.meleeChargeColor();
			OverlayUtil.renderPolygon(graphics, poly, color, new Color(color.getRed(), color.getGreen(), color.getBlue(), 50),
				new BasicStroke(3));
		}
	}

	private void renderGround(Graphics2D graphics)
	{
		Player player = client.getLocalPlayer();
		LocalPoint me = player == null ? null : player.getLocalLocation();
		if (me == null)
		{
			return;
		}
		Color border = config.groundBorder();
		Color fill = config.groundFill();
		graphics.setFont(config.font().getFont());
		graphics.setStroke(STROKE);
		for (GroundMark mark : plugin.getGroundMarks())
		{
			if (Math.max(Math.abs(mark.tile.getSceneX() - me.getSceneX()), Math.abs(mark.tile.getSceneY() - me.getSceneY())) > RENDER_DISTANCE)
			{
				continue;
			}
			Polygon poly = Perspective.getCanvasTilePoly(client, mark.tile);
			if (poly == null)
			{
				continue;
			}
			graphics.setColor(fill);
			graphics.fill(poly);
			graphics.setColor(border);
			graphics.draw(poly);
			String text = Integer.toString(mark.ticks);
			Point point = Perspective.getCanvasTextLocation(client, graphics, mark.tile, text, 0);
			if (point != null)
			{
				OverlayUtil.renderTextLocation(graphics, point, text, Color.WHITE);
			}
		}
	}

	private void renderProjectiles(Graphics2D graphics)
	{
		graphics.setFont(config.projectileFont().getFont());
		for (Projectile projectile : plugin.getProjectiles())
		{
			int cycles = projectile.getRemainingCycles();
			if (cycles <= 0)
			{
				// Landed this frame: it's removed on the next game tick
				continue;
			}
			Point point = Perspective.localToCanvas(client, (int) projectile.getX(), (int) projectile.getY(), (int) projectile.getZ());
			if (point != null)
			{
				OverlayUtil.renderTextLocation(graphics, point, Integer.toString(cycles / CYCLES_PER_TICK), color(projectile.getId()));
			}
		}
	}

	private Color color(int id)
	{
		switch (id)
		{
			case SpotanimID.VFX_STANDARD_PROJECTILE_MAGIC:
			case SpotanimID.VFX_ROCK_PROJECTILE_LAUNCH_MAGIC:
				return config.magicColor();
			case SpotanimID.VFX_STANDARD_PROJECTILE_RANGE:
			case SpotanimID.VFX_ROCK_PROJECTILE_LAUNCH_RANGE:
				return config.rangedColor();
			default:
				return config.meleeColor();
		}
	}
}
