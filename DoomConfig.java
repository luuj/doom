package net.runelite.client.plugins.doom;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.FontType;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup("jdoom")
public interface DoomConfig extends Config
{
	@ConfigSection(
		name = "Demonic larvae",
		description = "The explosion when a larva dies",
		position = 0
	)
	String larvaSection = "larvaSection";

	@ConfigSection(
		name = "Volatile earth",
		description = "The countdown from when volatile earth appears",
		position = 1
	)
	String earthSection = "earthSection";

	@ConfigSection(
		name = "Acid",
		description = "The acid pools on the floor",
		position = 2
	)
	String acidSection = "acidSection";

	@ConfigSection(
		name = "Attacks",
		description = "Doom's own attacks",
		position = 3
	)
	String attackSection = "attackSection";

	@ConfigSection(
		name = "Volatile earth picks",
		description = "Which two volatile earths to attack, by the acid the shield would clear",
		position = 4
	)
	String suggestSection = "suggestSection";

	@ConfigItem(
		keyName = "larvaWarnings",
		name = "Mark explosions",
		description = "Mark the area a larva explodes in when it dies: 3x3, or 4x4 for a giant one",
		position = 0,
		section = larvaSection
	)
	default boolean larvaWarnings()
	{
		return true;
	}

	@ConfigItem(
		keyName = "predictDeaths",
		name = "Predict deaths",
		description = "Mark the area as soon as your own hit is known to kill it (from your XP drop), before the hitsplat "
			+ "and death animation",
		position = 1,
		section = larvaSection
	)
	default boolean predictDeaths()
	{
		return true;
	}

	@Range(min = 1, max = 10)
	@Units(Units.TICKS)
	@ConfigItem(
		keyName = "larvaTicks",
		name = "Duration",
		description = "How long the area stays marked after the larva dies",
		position = 2,
		section = larvaSection
	)
	default int larvaTicks()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "showTicks",
		name = "Show ticks remaining",
		description = "Show how many ticks each area will stay marked",
		position = 3,
		section = larvaSection
	)
	default boolean showTicks()
	{
		return true;
	}

	@ConfigItem(
		keyName = "fade",
		name = "Fade out",
		description = "Fade the areas as their duration runs out",
		position = 4,
		section = larvaSection
	)
	default boolean fade()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "borderColor",
		name = "Border color",
		description = "Outline color of the marked area",
		position = 5,
		section = larvaSection
	)
	default Color borderColor()
	{
		return new Color(0x28FF8C00, true);
	}

	@Alpha
	@ConfigItem(
		keyName = "fillColor",
		name = "Fill color",
		description = "Fill color of the marked area",
		position = 6,
		section = larvaSection
	)
	default Color fillColor()
	{
		return new Color(0x19FF8C00, true);
	}

	@Alpha
	@ConfigItem(
		keyName = "safeColor",
		name = "Safe color",
		description = "Outline color when the explosion will also hit Doom, which means it can't hurt you. These get no "
			+ "fill or ticks. Make it fully transparent to hide them.",
		position = 7,
		section = larvaSection
	)
	default Color safeColor()
	{
		return new Color(0x2800FF80, true);
	}

	@Range(min = 1, max = 5)
	@ConfigItem(
		keyName = "borderWidth",
		name = "Border width",
		description = "Thickness of the outline",
		position = 8,
		section = larvaSection
	)
	default int borderWidth()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "font",
		name = "Font",
		description = "Font for the ticks remaining, on the attacks' tiles too",
		position = 9,
		section = larvaSection
	)
	default FontType font()
	{
		return new FontType("Arial", 12, true, false, null);
	}

	@ConfigItem(
		keyName = "earthTimer",
		name = "Countdown",
		description = "A number over Doom counting down from when volatile earth appears: white, orange for the last 10 ticks "
			+ "and red for the last 5",
		position = 0,
		section = earthSection
	)
	default boolean earthTimer()
	{
		return true;
	}

	@Range(min = 1, max = 100)
	@Units(Units.TICKS)
	@ConfigItem(
		keyName = "earthTicks",
		name = "Ticks",
		description = "What the countdown starts from",
		position = 1,
		section = earthSection
	)
	default int earthTicks()
	{
		return 20;
	}

	@ConfigItem(
		keyName = "earthFont",
		name = "Font",
		description = "Font for the countdown",
		position = 2,
		section = earthSection
	)
	default FontType earthFont()
	{
		return new FontType("Arial", 26, false, false, null);
	}

	@ConfigItem(
		keyName = "shieldPath",
		name = "Earthen shield path",
		description = "Once you've attacked one volatile earth, show the path the shield will take when you hover over another",
		position = 3,
		section = earthSection
	)
	default boolean shieldPath()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "shieldPathColor",
		name = "Path color",
		description = "Color of the tiles the middle of the shield will pass over",
		position = 4,
		section = earthSection
	)
	default Color shieldColor()
	{
		return new Color(0x5800FFFF, true);
	}

	@Alpha
	@ConfigItem(
		keyName = "clearedColor",
		name = "Cleared acid color",
		description = "Color of the acid on the path, which the shield will clear as it goes over",
		position = 5,
		section = earthSection
	)
	default Color clearedColor()
	{
		return new Color(0xA000FF00, true);
	}

	@ConfigItem(
		keyName = "suggestEarths",
		name = "Suggest which to attack",
		description = "Mark the volatile earth to attack first (1) and second (2), so the shield clears the acid that matters most. "
			+ "If you attack another one first, 2 changes to the best one for that",
		position = 0,
		section = suggestSection
	)
	default boolean suggestEarths()
	{
		return true;
	}

	@ConfigItem(
		keyName = "suggestColor",
		name = "Color",
		description = "Color of the two marks",
		position = 1,
		section = suggestSection
	)
	default Color suggestColor()
	{
		return Color.WHITE;
	}

	@Range(max = 10)
	@ConfigItem(
		keyName = "eastColumn",
		name = "East column",
		description = "How much each acid pool in the eastern of your three columns counts. 0: not at all",
		position = 2,
		section = suggestSection
	)
	default int eastColumn()
	{
		return 10;
	}

	@Range(max = 10)
	@ConfigItem(
		keyName = "westColumn",
		name = "West column",
		description = "How much each acid pool in the western of your three columns counts",
		position = 3,
		section = suggestSection
	)
	default int westColumn()
	{
		return 7;
	}

	@Range(max = 10)
	@ConfigItem(
		keyName = "middleColumn",
		name = "Middle column",
		description = "How much each acid pool in the column between them counts",
		position = 4,
		section = suggestSection
	)
	default int middleColumn()
	{
		return 3;
	}

	@Range(max = 10)
	@ConfigItem(
		keyName = "northRow",
		name = "North row",
		description = "How much each acid pool counts in the row where you wait for his first charge",
		position = 5,
		section = suggestSection
	)
	default int northRow()
	{
		return 5;
	}

	@ConfigItem(
		keyName = "acidPools",
		name = "Mark acid pools",
		description = "Mark the tiles with acid on them",
		position = 0,
		section = acidSection
	)
	default boolean acidPools()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "acidColor",
		name = "Color",
		description = "Color of the marked acid tiles",
		position = 1,
		section = acidSection
	)
	default Color acidColor()
	{
		return new Color(0x40FF2020, true);
	}

	@ConfigItem(
		keyName = "throwCounter",
		name = "Rock throw counter",
		description = "Count down over Doom from when he throws a rock, to the tick to melee him if he starts charging his beam",
		position = 0,
		section = attackSection
	)
	default boolean throwCounter()
	{
		return true;
	}

	@Range(min = 1, max = 20)
	@Units(Units.TICKS)
	@ConfigItem(
		keyName = "throwTicks",
		name = "Rock throw ticks",
		description = "What the rock throw counter starts from",
		position = 1,
		section = attackSection
	)
	default int throwTicks()
	{
		return 4;
	}

	@Alpha
	@ConfigItem(
		keyName = "throwColor",
		name = "Rock throw color",
		description = "Color of the rock throw counter",
		position = 2,
		section = attackSection
	)
	default Color throwColor()
	{
		return Color.MAGENTA;
	}

	@ConfigItem(
		keyName = "throwFont",
		name = "Counter font",
		description = "Font for the rock throw, attack and kill counters",
		position = 3,
		section = attackSection
	)
	default FontType throwFont()
	{
		return new FontType("Arial", 26, false, false, null);
	}

	@ConfigItem(
		keyName = "projectileTicks",
		name = "Projectile counters",
		description = "The ticks until each of his attacks and thrown rocks lands, on the projectile",
		position = 4,
		section = attackSection
	)
	default boolean projectileTicks()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "magicColor",
		name = "Magic",
		description = "Color for magic projectiles",
		position = 5,
		section = attackSection
	)
	default Color magicColor()
	{
		return Color.CYAN;
	}

	@Alpha
	@ConfigItem(
		keyName = "rangedColor",
		name = "Ranged",
		description = "Color for ranged projectiles",
		position = 6,
		section = attackSection
	)
	default Color rangedColor()
	{
		return Color.GREEN;
	}

	@Alpha
	@ConfigItem(
		keyName = "meleeColor",
		name = "Melee",
		description = "Color for melee projectiles",
		position = 7,
		section = attackSection
	)
	default Color meleeColor()
	{
		return Color.RED;
	}

	@ConfigItem(
		keyName = "projectileFont",
		name = "Projectile font",
		description = "Font for the projectile counters",
		position = 8,
		section = attackSection
	)
	default FontType projectileFont()
	{
		return new FontType("Arial", 23, false, false, null);
	}

	@ConfigItem(
		keyName = "groundMarks",
		name = "Falling rocks and charges",
		description = "Mark the tiles rocks are about to fall on, and where he's about to charge to while burrowed, with the ticks until it happens",
		position = 9,
		section = attackSection
	)
	default boolean groundMarks()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "groundBorder",
		name = "Tile border",
		description = "Outline color of those tiles",
		position = 10,
		section = attackSection
	)
	default Color groundBorder()
	{
		return new Color(0xEDFF0000, true);
	}

	@Alpha
	@ConfigItem(
		keyName = "groundFill",
		name = "Tile fill",
		description = "Fill color of those tiles",
		position = 11,
		section = attackSection
	)
	default Color groundFill()
	{
		return new Color(0x8CFF0000, true);
	}

	@ConfigItem(
		keyName = "killCounter",
		name = "Kill counter",
		description = "Count down over Doom to when he dies, from the moment you fire the shot that kills him",
		position = 12,
		section = attackSection
	)
	default boolean killCounter()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "killColor",
		name = "Kill counter color",
		description = "Color of the kill counter",
		position = 13,
		section = attackSection
	)
	default Color killColor()
	{
		return Color.GREEN;
	}

	@ConfigItem(
		keyName = "meleeCharge",
		name = "Melee charge",
		description = "Light up the tiles under Doom while he charges his beam with protect from magic and missiles on, until you "
			+ "melee him. The rock throw counter turns the same color",
		position = 14,
		section = attackSection
	)
	default boolean meleeCharge()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "meleeChargeColor",
		name = "Melee charge color",
		description = "Color for the melee charge",
		position = 15,
		section = attackSection
	)
	default Color meleeChargeColor()
	{
		return Color.YELLOW;
	}

	@ConfigItem(
		keyName = "hp",
		name = "Doom's hp",
		description = "A small hp over Doom, like \"HP: 494/625 (80%)\", in green. Red from 80% until his first shield, which "
			+ "comes once he's at 75% (delve 3 and deeper). While he's shielded it's the shield's, in cyan",
		position = 16,
		section = attackSection
	)
	default boolean hp()
	{
		return true;
	}

	@ConfigItem(
		keyName = "attackCounter",
		name = "Attack counter",
		description = "The ticks until his next attack, under the other numbers. Not while he's shielded, burrowed, sending "
			+ "shockwaves or waiting to be meleed. The kill counter takes its place",
		position = 17,
		section = attackSection
	)
	default boolean attackCounter()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "attackColor",
		name = "Attack counter color",
		description = "Color of the attack counter",
		position = 18,
		section = attackSection
	)
	default Color attackColor()
	{
		return new Color(0x66B2FF);
	}

	@ConfigItem(
		keyName = "chargeLane",
		name = "Charge lane",
		description = "Fill the whole 5-wide lane he's about to charge through while burrowed",
		position = 19,
		section = attackSection
	)
	default boolean chargeLane()
	{
		return true;
	}

	@Alpha
	@ConfigItem(
		keyName = "laneColor",
		name = "Lane color",
		description = "Color of the charge lane",
		position = 20,
		section = attackSection
	)
	default Color laneColor()
	{
		return new Color(0x38FF8000, true);
	}
}
