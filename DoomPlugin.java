package net.runelite.client.plugins.doom;

import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.FakeXpDrop;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GraphicChanged;
import net.runelite.api.events.GraphicsObjectCreated;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.ProjectileMoved;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.SpotanimID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;

/**
 * For the Doom of Mokhaiotl:
 * - marks the area a demonic larva explodes in when it dies, as soon as your own hit is known to kill it (your XP drop
 *   comes before the hitsplat for ranged and magic), and whether it's harmless because it hits Doom too
 * - counts down over him from when volatile earth appears
 * - marks acid pools
 * - his own attacks: a counter from his rock throw, the ticks on his projectiles, and the tiles where rocks fall and he
 *   charges to
 * - the ticks until his next attack, and the lane he's about to charge through
 * - when he's charging his beam and has to be meleed
 * - when he'll die, from the moment you fire the shot that kills him
 * - the path the earthen shield will take, and which volatile earths to attack for the best one
 */
@Slf4j
@PluginDescriptor(
	name = "<html><font color=#b82584>[J] Doom",
	enabledByDefault = false,
	description = "Doom of Mokhaiotl: marks where demonic larvae explode and acid pools, and counts down the volatile earth",
	tags = {"doom", "mokhaiotl", "larva", "earth", "acid", "delve", "timer", "overlay"}
)
public class DoomPlugin extends Plugin
{
	/**
	 * If a predicted death hasn't happened (and the NPC still has HP) this many ticks after the
	 * prediction, the prediction was wrong and its area is removed.
	 */
	private static final int PREDICTION_GRACE_TICKS = 4;
	private static final int CYCLES_PER_TICK = 30;
	/** Doom's max hp at delves 1 to 8, and deeper than that. */
	private static final int[] DOOM_HP = {525, 550, 575, 600, 625, 650, 650, 675};
	private static final int DEEP_HP = 625;
	/** Shockwaves at delves 1 to 8, and the same as 8 from there on: the first this long after volatile earth, then every 2 ticks. */
	private static final int[] SHOCKWAVES = {1, 1, 2, 2, 3, 3, 4, 5};
	private static final int FIRST_SHOCKWAVE_TICKS = 21;
	private static final int EARTHS_UP_TICKS = 3;
	private static final int SHIELD_TICKS = 15;
	/** From when he appears to his first attack, and from when he surfaces to the next. */
	private static final int FIRST_ATTACK_TICKS = 6;
	private static final int EMERGED_TICKS = 5;
	/** From the telegraph until he's got to the end of his charge (3 ticks before he moves, then up to 3), plus 1. */
	private static final int LANE_TICKS = 7;
	/** The most ticks between a rock throw and the melee charge that comes with it. */
	private static final int MELEE_CHARGE_TICKS = 4;

	/** The larvae's hp by id, the same as the Demonic Larva Tracker plugin's. */
	private static final Map<Integer, Integer> LARVA_HP = Map.of(
		NpcID.DOM_DEMONIC_ENERGY, 2,
		NpcID.DOM_DEMONIC_ENERGY_RANGE, 2,
		NpcID.DOM_DEMONIC_ENERGY_MAGE, 2,
		NpcID.DOM_DEMONIC_ENERGY_MELEE, 2,
		NpcID.DOM_DEMONIC_ENERGY_GIANT_RANGE, 4,
		NpcID.DOM_DEMONIC_ENERGY_GIANT_MAGE, 4);

	/** Combat XP per point of damage, and Hitpoints XP per point of damage. */
	private static final double COMBAT_XP_PER_DAMAGE = 4.0;
	private static final double HITPOINTS_XP_PER_DAMAGE = 4.0 / 3.0;

	@Inject
	private Client client;

	@Inject
	private DoomConfig config;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private LarvaOverlay overlay;

	@Inject
	private AcidOverlay acidOverlay;

	@Inject
	private AttackOverlay attackOverlay;

	@Inject
	private ShieldPathOverlay shieldPathOverlay;

	@Inject
	private EarthAdvisorOverlay earthAdvisorOverlay;

	/** The volatile earth countdown, or 0. */
	@Getter(AccessLevel.PACKAGE)
	private int earthTicks;

	@Getter(AccessLevel.PACKAGE)
	private final List<LarvaZone> zones = new ArrayList<>();

	/** The acid pools on the floor. */
	@Getter(AccessLevel.PACKAGE)
	private final Set<GameObject> acid = new HashSet<>();

	/** Ticks from each floor graphic to what it warns of, plus 1 for the tick it appears on (all the same every time in the log). */
	private static final Map<Integer, Integer> GROUND_TICKS = Map.of(
		// The shadows of a thrown rock's debris
		SpotanimID.GARGBOSS_DEBRIS_SHADOW_90_SMALL, 3,
		// The rocks that fall as he burrows
		SpotanimID.DT2_GUARDIAN_ROCK_FALL, 7,
		// Where he's about to charge to
		SpotanimID.VFX_DOOM_BOSS_BURROWED_MOVEMENT_TELEGRAPH, 4);
	private static final Set<Integer> PROJECTILES = Set.of(
		SpotanimID.VFX_STANDARD_PROJECTILE_MELEE,
		SpotanimID.VFX_STANDARD_PROJECTILE_MAGIC,
		SpotanimID.VFX_STANDARD_PROJECTILE_RANGE,
		SpotanimID.VFX_ROCK_PROJECTILE_LAUNCH_MAGIC,
		SpotanimID.VFX_ROCK_PROJECTILE_LAUNCH_RANGE);

	/** Doom, while he's alive: other bosses share some of his floor graphics. */
	@Getter(AccessLevel.PACKAGE)
	private NPC doom;
	/** Doom while his rock throw counter runs, or null. */
	@Getter(AccessLevel.PACKAGE)
	private NPC thrower;
	@Getter(AccessLevel.PACKAGE)
	private int throwTicks;
	/** The tick he last threw a rock. */
	private int lastThrow = -100;
	/** Whether he's charging his beam with his prayers on, for you to melee him. */
	@Getter(AccessLevel.PACKAGE)
	private boolean meleeCharge;
	private String lastOverhead = "";
	/** Ticks until his next attack, or 0 if that isn't known. Use getAttackTicks(). */
	private int attackTicks;
	private int spawnTick;
	/** The tiles he's about to charge over, and when to stop showing them. */
	@Getter(AccessLevel.PACKAGE)
	private final Set<WorldPoint> lane = new HashSet<>();
	private WorldPoint laneEnd;
	private int laneTicks;
	/** Whether he's had his shield up yet. */
	@Getter(AccessLevel.PACKAGE)
	private boolean shielded;
	@Getter(AccessLevel.PACKAGE)
	private final List<GroundMark> groundMarks = new ArrayList<>();
	@Getter(AccessLevel.PACKAGE)
	private final Set<Projectile> projectiles = new HashSet<>();

	private final KillPredictor killPredictor = new KillPredictor();
	/** Ticks until he dies from a shot in the air, or 0. */
	@Getter(AccessLevel.PACKAGE)
	private int killTicks;
	/** Your damage to him this tick. */
	private int myHits;

	private final Set<NPC> earths = new HashSet<>();
	/** The volatile earth you attacked first, which the shield will go to, and second, where it rises. */
	@Getter(AccessLevel.PACKAGE)
	private WorldPoint firstEarth;
	@Getter(AccessLevel.PACKAGE)
	private WorldPoint secondEarth;
	private boolean shieldUp;
	/** The tick this set of volatile earth appeared. */
	private int earthTick;
	/** The two to attack, or null. */
	@Getter(AccessLevel.PACKAGE)
	private EarthAdvisor.Pick earthPick;

	// Larvae already marked (by prediction or a real death), so later events don't mark them twice.
	private final Set<NPC> marked = new HashSet<>();

	// HP tracking for prediction, of every larva around.
	private final Map<NPC, TrackedNpc> tracked = new HashMap<>();

	// XP bookkeeping: last known XP per skill and XP gained during the current tick.
	private final Map<Skill, Integer> lastXp = new EnumMap<>(Skill.class);
	private final Map<Skill, Integer> xpThisTick = new EnumMap<>(Skill.class);

	@Provides
	DoomConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(DoomConfig.class);
	}

	@Override
	protected void startUp()
	{
		overlayManager.add(overlay);
		overlayManager.add(acidOverlay);
		overlayManager.add(attackOverlay);
		overlayManager.add(shieldPathOverlay);
		overlayManager.add(earthAdvisorOverlay);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		overlayManager.remove(acidOverlay);
		overlayManager.remove(attackOverlay);
		overlayManager.remove(shieldPathOverlay);
		overlayManager.remove(earthAdvisorOverlay);
		reset();
		lastXp.clear();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			reset();
			// The next login sends every skill's XP again; treat that as a fresh baseline, not as XP gained.
			lastXp.clear();
		}
		else if (state == GameState.LOADING)
		{
			// Whatever is still there spawns again
			acid.clear();
			groundMarks.clear();
			lane.clear();
			projectiles.clear();
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Skill skill = event.getSkill();
		int xp = event.getXp();
		Integer previous = lastXp.put(skill, xp);
		if (previous != null && xp > previous)
		{
			xpThisTick.merge(skill, xp - previous, Integer::sum);
		}
	}

	/**
	 * Skills at 200M XP (and some other cases) don't actually gain XP; the game shows a "fake" drop instead.
	 * Count those too so prediction still works.
	 */
	@Subscribe
	public void onFakeXpDrop(FakeXpDrop event)
	{
		if (event.getXp() > 0)
		{
			xpThisTick.merge(event.getSkill(), event.getXp(), Integer::sum);
		}
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		NPC npc = event.getNpc();
		if (isDoom(npc))
		{
			doom = npc;
			shielded = false;
			spawnTick = client.getTickCount();
			attackTicks = FIRST_ATTACK_TICKS + 1;
		}
		else if (npc.getId() == NpcID.DOM_SHOCKWAVE_PATH_NODE)
		{
			if (earths.isEmpty())
			{
				resetShield();
				earthTick = client.getTickCount();
			}
			earths.add(npc);
			// Volatile earth: one countdown for the whole set, from the first piece
			if (config.earthTimer() && earthTicks == 0 && doom != null)
			{
				earthTicks = config.earthTicks();
			}
		}
		else if (npc.getId() == NpcID.DOM_SHOCKWAVE_SHIELD)
		{
			resetShield();
			shieldUp = true;
		}
		else if (config.larvaWarnings() && config.predictDeaths() && isLarva(npc))
		{
			track(npc);
		}
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		GameObject object = event.getGameObject();
		if (object.getId() == ObjectID.DOM_ACIDPOOL || object.getId() == ObjectID.DOM_ACIDPOOL_DIAGONAL)
		{
			acid.add(object);
		}
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned event)
	{
		acid.remove(event.getGameObject());
	}

	private void resetShield()
	{
		firstEarth = null;
		secondEarth = null;
		shieldUp = false;
		earthPick = null;
	}

	private EarthAdvisor.Pick pickEarths()
	{
		int tick = client.getTickCount();
		// They take a few ticks to all appear
		if (earths.isEmpty() || shieldUp || secondEarth != null || tick < earthTick + EARTHS_UP_TICKS)
		{
			return null;
		}
		Set<WorldPoint> all = new HashSet<>();
		Set<WorldPoint> left = new HashSet<>();
		for (NPC earth : earths)
		{
			all.add(earth.getWorldLocation());
			if (!earth.isDead())
			{
				left.add(earth.getWorldLocation());
			}
		}
		if (firstEarth != null)
		{
			all.add(firstEarth);
		}
		WorldPoint middle = EarthAdvisor.middle(all);
		if (middle == null)
		{
			return null;
		}
		Set<WorldPoint> pools = new HashSet<>();
		for (GameObject pool : acid)
		{
			pools.add(pool.getWorldLocation());
		}
		// While he's alive it rises 15 ticks after they appear at the soonest, and goes with the last shockwave
		int delve = client.getVarpValue(VarPlayerID.DOM_CURRENT_LEVEL_TEMP) + 1;
		int waves = SHOCKWAVES[Math.min(delve, SHOCKWAVES.length) - 1];
		int steps = earthTick + FIRST_SHOCKWAVE_TICKS + 2 * (waves - 1) - Math.max(tick + 1, earthTick + SHIELD_TICKS);
		return EarthAdvisor.pick(left, firstEarth, middle, pools, steps, doom != null,
			new EarthAdvisor.Weights(config.eastColumn(), config.westColumn(), config.middleColumn(), config.northRow()));
	}

	/** You attacked this one: seen from your projectile as you fire, or else from its graphic or hitsplat. */
	private void attackedEarth(Actor actor)
	{
		if (shieldUp || !(actor instanceof NPC) || ((NPC) actor).getId() != NpcID.DOM_SHOCKWAVE_PATH_NODE)
		{
			return;
		}
		WorldPoint tile = actor.getWorldLocation();
		if (firstEarth == null)
		{
			firstEarth = tile;
		}
		else if (secondEarth == null && !tile.equals(firstEarth))
		{
			secondEarth = tile;
		}
	}

	@Subscribe
	public void onGraphicChanged(GraphicChanged event)
	{
		if (event.getActor().getSpotAnims().iterator().hasNext())
		{
			attackedEarth(event.getActor());
		}
	}

	private static boolean isDoom(NPC npc)
	{
		int id = npc.getId();
		return id == NpcID.DOM_BOSS || id == NpcID.DOM_BOSS_SHIELDED || id == NpcID.DOM_BOSS_BURROWED;
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		if (!(event.getActor() instanceof NPC) || !isDoom((NPC) event.getActor()) || event.getActor().isDead())
		{
			return;
		}
		doom = (NPC) event.getActor();
		countToAttack(doom.getAnimation());
		if (doom.getAnimation() == AnimationID.DOM_ROCK_THROW_ATTACK)
		{
			thrower = doom;
			// This tick's GameTick is still to come
			throwTicks = config.throwTicks() + 1;
			lastThrow = client.getTickCount();
		}
		else if (doom.getAnimation() == AnimationID.DOM_BEAM_CHARGE)
		{
			// Always 2 ticks after a throw (10 of 10 in the log). He starts his shield the same way, but 10 or more after
			meleeCharge = client.getTickCount() - lastThrow <= MELEE_CHARGE_TICKS;
		}
		else if (doom.getAnimation() != AnimationID.DOM_BEAM_CHARGE_LOOP && doom.getAnimation() != -1)
		{
			meleeCharge = false;
		}
	}

	/** Ticks until his next attack, or 0. Not right after a rock throw: a melee charge can still follow, 2 ticks later. */
	int getAttackTicks()
	{
		return client.getTickCount() - lastThrow < 2 ? 0 : attackTicks;
	}

	/** His next attack follows his last by a fixed time. One more here for this tick's GameTick. */
	private void countToAttack(int animation)
	{
		switch (animation)
		{
			case AnimationID.DOM_STANDARD_RANGE_ATTACK:
				attackTicks = attackSpeed() + 1;
				break;
			case AnimationID.DOM_ROCK_THROW_ATTACK:
				int speed = attackSpeed();
				attackTicks = (speed == 4 ? 3 * speed : 2 * speed) + 1;
				break;
			case AnimationID.DOM_BEAM_CANCEL:
				if (meleeCharge)
				{
					attackTicks = attackSpeed() + 2;
				}
				break;
			case AnimationID.DOM_BURROWED_EMERGE:
				// He does this as he first appears too
				if (client.getTickCount() != spawnTick)
				{
					attackTicks = EMERGED_TICKS + 1;
				}
				break;
			case AnimationID.DOM_BEAM_CHARGE:
			case AnimationID.DOM_AREA_CHARGE:
			case AnimationID.DOM_BURROW:
				attackTicks = 0;
				break;
			default:
				break;
		}
	}

	/** 6 ticks at delves 1 and 2, 5 at 3 to 6, and 4 from 7 on, or -1 if the delve isn't certain. */
	private int attackSpeed()
	{
		return attackSpeed(client.getVarpValue(VarPlayerID.DOM_CURRENT_LEVEL_TEMP) + 1, client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP));
	}

	/**
	 * @param delve can be left over from your last run at delve 1, so his max hp has to agree with it
	 */
	static int attackSpeed(int delve, int maxHp)
	{
		if (delve > DOOM_HP.length ? maxHp == DEEP_HP : delve >= 1 && maxHp == DOOM_HP[delve - 1])
		{
			return delve <= 2 ? 6 : delve <= 6 ? 5 : 4;
		}
		// These can only be one speed
		return maxHp == 525 || maxHp == 550 ? 6 : maxHp == 575 || maxHp == 600 ? 5 : maxHp == 675 ? 4 : -1;
	}

	/** The 5x5 he covers at every step, from where he is to the telegraph: that's where his middle ends up. */
	private void markLane(WorldPoint end)
	{
		lane.clear();
		laneTicks = LANE_TICKS;
		laneEnd = end;
		for (WorldPoint middle : ShieldPathOverlay.path(doom.getWorldLocation().dx(2).dy(2), end))
		{
			for (int dx = -2; dx <= 2; dx++)
			{
				for (int dy = -2; dy <= 2; dy++)
				{
					lane.add(middle.dx(dx).dy(dy));
				}
			}
		}
	}

	@Subscribe
	public void onGraphicsObjectCreated(GraphicsObjectCreated event)
	{
		Integer ticks = GROUND_TICKS.get(event.getGraphicsObject().getId());
		if (ticks != null && doom != null)
		{
			groundMarks.add(new GroundMark(event.getGraphicsObject().getLocation(), ticks));
			if (event.getGraphicsObject().getId() == SpotanimID.VFX_DOOM_BOSS_BURROWED_MOVEMENT_TELEGRAPH)
			{
				markLane(WorldPoint.fromLocal(client, event.getGraphicsObject().getLocation()));
			}
		}
	}

	@Subscribe
	public void onProjectileMoved(ProjectileMoved event)
	{
		Projectile projectile = event.getProjectile();
		if (PROJECTILES.contains(projectile.getId())
			&& (projectile.getTargetActor() == null || projectile.getTargetActor() == client.getLocalPlayer()))
		{
			projectiles.add(projectile);
		}
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (!(event.getActor() instanceof NPC))
		{
			return;
		}

		NPC npc = (NPC) event.getActor();
		if (event.getHitsplat().isMine())
		{
			attackedEarth(npc);
			if (npc == doom)
			{
				myHits += event.getHitsplat().getAmount();
			}
		}
		TrackedNpc t = tracked.get(npc);
		if (t == null)
		{
			return;
		}

		// Every hitsplat is visible, including other players', so the HP estimate stays exact
		// as long as we've followed the NPC since it was at full health.
		Hitsplat hitsplat = event.getHitsplat();
		int amount = hitsplat.getAmount();
		if (hitsplat.getHitsplatType() == HitsplatID.HEAL)
		{
			t.hp += amount;
		}
		else
		{
			t.hp -= amount;
		}

		if (t.hp <= 0)
		{
			// The lethal hit has landed: a predicted area's countdown starts now.
			startCountdown(npc);
		}

		if (hitsplat.isMine())
		{
			// Usually this damage was already counted from an earlier XP drop and has now landed.
			// For melee the hitsplat arrives in the same tick as its XP, before GameTick, so keep any
			// damage that wasn't pending yet as credit to cancel out this tick's XP.
			int matched = Math.min(t.pendingDamage, amount);
			t.pendingDamage -= matched;
			t.landedBeforeXp += amount - matched;
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		Actor actor = event.getActor();
		if (actor instanceof NPC)
		{
			if (isDoom((NPC) actor))
			{
				// Nothing he had coming happens any more
				doom = null;
				thrower = null;
				meleeCharge = false;
				attackTicks = 0;
				lane.clear();
				earthTicks = 0;
				groundMarks.clear();
				killTicks = 0;
				killPredictor.clearShots();
			}
			markDeath((NPC) actor, false);
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		NPC npc = event.getNpc();
		if (npc == doom)
		{
			doom = null;
			thrower = null;
			meleeCharge = false;
			attackTicks = 0;
			lane.clear();
			killTicks = 0;
			killPredictor.clearShots();
		}
		if (earths.remove(npc) && earths.isEmpty())
		{
			resetShield();
		}
		// Fallback for NPCs that die without a 0-health update (and so never fire ActorDeath).
		if (npc.isDead() && !marked.contains(npc))
		{
			markDeath(npc, false);
		}
		else if (marked.contains(npc))
		{
			TrackedNpc t = tracked.get(npc);
			if (npc.isDead() || (t != null && t.hp <= 0))
			{
				startCountdown(npc);
			}
			else
			{
				// Left the scene alive while a prediction was waiting to land: drop that prediction.
				zones.removeIf(zone -> zone.getNpc() == npc && zone.awaitingHit);
			}
		}
		marked.remove(npc);
		tracked.remove(npc);
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		// StatChanged events for this tick arrive before GameTick, so all of this tick's XP is in.
		if (config.larvaWarnings() && config.predictDeaths())
		{
			attributeOwnDamage();
			checkPredictions();
		}
		if (config.killCounter())
		{
			predictKill();
		}
		myHits = 0;
		xpThisTick.clear();

		if ((config.shieldPath() || config.suggestEarths()) && !earths.isEmpty())
		{
			for (Projectile projectile : client.getProjectiles())
			{
				attackedEarth(projectile.getTargetActor());
			}
		}

		if (meleeCharge && doom.getId() != NpcID.DOM_BOSS)
		{
			meleeCharge = false;
		}
		if (doom != null)
		{
			shielded |= doom.getId() == NpcID.DOM_BOSS_SHIELDED;
			logOverhead();
		}
		earthPick = config.suggestEarths() ? pickEarths() : null;

		if (thrower != null && --throwTicks <= 0)
		{
			thrower = null;
		}
		groundMarks.removeIf(mark -> --mark.ticks <= 0);
		if (attackTicks > 0)
		{
			attackTicks--;
		}
		if (!lane.isEmpty() && (--laneTicks <= 0 || doom != null && doom.getWorldLocation().dx(2).dy(2).equals(laneEnd)))
		{
			lane.clear();
		}
		projectiles.removeIf(projectile -> projectile.getRemainingCycles() <= 0);

		if (!zones.isEmpty())
		{
			zones.removeIf(zone -> zone.counting && --zone.ticksRemaining <= 0);
			updateSafe();
		}
		if (earthTicks > 0)
		{
			earthTicks--;
		}
	}

	/**
	 * Turns this tick's combat XP into a damage amount and adds it to your current target's pending damage.
	 * The XP drop arrives when the hit is decided, before the hitsplat shows (a tick or more later for
	 * ranged and magic), which is what makes the early prediction possible.
	 */
	private void attributeOwnDamage()
	{
		int hitpointsXp = xpThisTick.getOrDefault(Skill.HITPOINTS, 0);
		if (hitpointsXp <= 0)
		{
			// No Hitpoints XP means no damage from you this tick (a cannon gives Ranged XP only, for example).
			return;
		}

		Player local = client.getLocalPlayer();
		Actor target = local != null ? local.getInteracting() : null;
		if (!(target instanceof NPC))
		{
			return;
		}

		NPC npc = (NPC) target;
		if (!isLarva(npc) || marked.contains(npc))
		{
			return;
		}

		TrackedNpc t = tracked.get(npc);
		if (t == null)
		{
			// Not followed since it spawned (e.g. the plugin was turned on mid-fight). Start from the
			// health bar, which may already include this tick's hit, so don't add this tick's damage.
			track(npc);
			return;
		}

		int damage = damageFromXp(hitpointsXp) - t.landedBeforeXp;
		if (damage > 0)
		{
			t.pendingDamage += damage;
		}
	}

	/**
	 * Melee and ranged give 4 XP per damage across Attack/Strength/Defence/Ranged, which pins the damage down
	 * exactly. Magic adds a spell's base XP, so for magic fall back to Hitpoints XP (4/3 per damage). The client
	 * only sees whole XP, so a Hitpoints XP amount can fit two damage values; take the nearest, as the Demonic
	 * Larva Tracker does. A wrong guess is withdrawn after a few ticks.
	 */
	private int damageFromXp(int hitpointsXp)
	{
		int combatXp = xpThisTick.getOrDefault(Skill.ATTACK, 0)
			+ xpThisTick.getOrDefault(Skill.STRENGTH, 0)
			+ xpThisTick.getOrDefault(Skill.DEFENCE, 0)
			+ xpThisTick.getOrDefault(Skill.RANGED, 0);
		int magicXp = xpThisTick.getOrDefault(Skill.MAGIC, 0);

		if (combatXp > 0 && magicXp == 0)
		{
			return minDamageForXp(combatXp, COMBAT_XP_PER_DAMAGE);
		}
		return (int) Math.round(hitpointsXp / HITPOINTS_XP_PER_DAMAGE);
	}

	/** Smallest damage d whose XP (d * xpPerDamage, rounded either way) could produce this whole-XP gain. */
	private static int minDamageForXp(int xp, double xpPerDamage)
	{
		return (int) Math.floor((xp - 1) / xpPerDamage) + 1;
	}

	private void predictKill()
	{
		killTicks = 0;
		if (doom == null || doom.isDead())
		{
			return;
		}
		// While he's shielded his health bar is the shield's, and hits don't reach him
		if (doom.getId() == NpcID.DOM_BOSS_SHIELDED)
		{
			killPredictor.clearShots();
			return;
		}

		int tick = client.getTickCount();
		int maxHp = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
		if (myHits > 0)
		{
			killPredictor.onHit(myHits, maxHp, tick);
		}

		int hitpointsXp = xpThisTick.getOrDefault(Skill.HITPOINTS, 0);
		int travel = hitpointsXp > 0 ? shotTicks() : 0;
		if (travel > 0)
		{
			boolean magic = xpThisTick.containsKey(Skill.MAGIC);
			int melee = xpThisTick.getOrDefault(Skill.ATTACK, 0) + xpThisTick.getOrDefault(Skill.STRENGTH, 0);
			int combat = melee + xpThisTick.getOrDefault(Skill.DEFENCE, 0) + xpThisTick.getOrDefault(Skill.RANGED, 0);
			killPredictor.onShot(magic ? 0 : combat, hitpointsXp, tick + travel, magic || xpThisTick.containsKey(Skill.RANGED));
		}
		killTicks = killPredictor.ticksToKill(client.getVarbitValue(VarbitID.HPBAR_HUD_HP), maxHp, tick);
	}

	/** Ticks until the attack you made at Doom this tick lands, or 0 if it wasn't at him. */
	private int shotTicks()
	{
		Actor target = client.getLocalPlayer() == null ? null : client.getLocalPlayer().getInteracting();
		if (target != doom && target instanceof NPC && isLarva((NPC) target))
		{
			return 0;
		}
		for (Projectile projectile : client.getProjectiles())
		{
			// One that hasn't left yet was fired this tick
			if (projectile.getTargetActor() == doom && projectile.getStartCycle() > client.getGameCycle())
			{
				return (projectile.getRemainingCycles() + CYCLES_PER_TICK - 1) / CYCLES_PER_TICK;
			}
		}
		// Melee lands on the next tick
		return target == doom ? 1 : 0;
	}

	/** Temporary, to see if his prayers show before he starts to charge: [DOOM t<tick>] lines in client.log. */
	private void logOverhead()
	{
		String overhead = Arrays.toString(doom.getOverheadArchiveIds()) + " " + Arrays.toString(doom.getOverheadSpriteIds());
		if (!overhead.equals(lastOverhead))
		{
			lastOverhead = overhead;
			log.info("[DOOM t{}] overhead {}, form {}, {} after a throw, melee charge {}", client.getTickCount(), overhead,
				doom.getId(), client.getTickCount() - lastThrow, meleeCharge);
		}
	}

	private void track(NPC npc)
	{
		Integer maxHp = LARVA_HP.get(npc.getId());
		if (maxHp == null)
		{
			// A larva with an unknown id: can't be predicted, but its real death is still marked.
			return;
		}

		int ratio = npc.getHealthRatio();
		int scale = npc.getHealthScale();
		int hp = maxHp;
		if (ratio >= 0 && scale > 0 && ratio < scale)
		{
			// Already damaged before we started following it: start from the health bar's upper bound.
			hp = (int) Math.ceil((double) maxHp * ratio / scale);
		}
		tracked.put(npc, new TrackedNpc(hp, maxHp));
	}

	private void checkPredictions()
	{
		if (tracked.isEmpty())
		{
			return;
		}

		int tick = client.getTickCount();
		for (Map.Entry<NPC, TrackedNpc> entry : tracked.entrySet())
		{
			NPC npc = entry.getKey();
			TrackedNpc t = entry.getValue();
			t.landedBeforeXp = 0;

			syncWithHealthBar(npc, t);

			if (t.predictedTick < 0)
			{
				if (t.hp - t.pendingDamage <= 0)
				{
					t.predictedTick = tick;
					// If the hit has already landed (melee), count down straight away; otherwise wait for it.
					markDeath(npc, t.hp > 0);
				}
			}
			else if (tick - t.predictedTick > PREDICTION_GRACE_TICKS && !npc.isDead() && t.hp > 0)
			{
				// It survived: withdraw the area and keep tracking with the pending damage cleared.
				zones.removeIf(zone -> zone.getNpc() == npc);
				marked.remove(npc);
				t.pendingDamage = 0;
				t.predictedTick = -1;
			}
		}
	}

	/**
	 * Keeps the estimate honest if something was missed (e.g. healing without a hitsplat): the real HP
	 * can't be above what the health bar allows.
	 */
	private static void syncWithHealthBar(NPC npc, TrackedNpc t)
	{
		int ratio = npc.getHealthRatio();
		int scale = npc.getHealthScale();
		if (ratio < 0 || scale <= 0)
		{
			return;
		}
		int upperBound = ratio == 0 ? 0 : (int) Math.ceil((double) t.maxHp * ratio / scale);
		t.hp = Math.min(t.hp, upperBound);
	}

	/** By name rather than id, so a larva with a new id still counts. */
	private static boolean isLarva(NPC npc)
	{
		String name = npc.getName() == null ? "" : Text.standardize(npc.getName());
		int demonic = name.indexOf("demonic");
		return demonic >= 0 && name.indexOf("larva", demonic) >= 0;
	}

	/**
	 * Called when the NPC's lethal hit lands or it dies. A predicted area is re-synced to its full duration
	 * here, so any error in the travel-time estimate is corrected the moment the hit actually lands.
	 */
	private void startCountdown(NPC npc)
	{
		for (LarvaZone zone : zones)
		{
			if (zone.getNpc() != npc)
			{
				continue;
			}
			if (zone.awaitingHit)
			{
				zone.awaitingHit = false;
				zone.ticksRemaining = zone.getTotalTicks();
			}
			zone.counting = true;
		}
	}

	/**
	 * Ticks until your projectile(s) heading for this NPC land, or 0 if none are in the air (melee, or
	 * an attack without a projectile).
	 */
	private int projectileTravelTicks(NPC npc)
	{
		Player local = client.getLocalPlayer();
		int maxCycles = 0;
		for (Projectile projectile : client.getProjectiles())
		{
			Actor source = projectile.getSourceActor();
			if (projectile.getTargetActor() == npc && (source == local || source == null))
			{
				maxCycles = Math.max(maxCycles, projectile.getRemainingCycles());
			}
		}
		return (maxCycles + CYCLES_PER_TICK - 1) / CYCLES_PER_TICK;
	}

	/**
	 * @param predicted true when marking from an XP-drop prediction whose hit hasn't landed yet; the
	 *                  area's countdown then waits for the hit.
	 */
	private void markDeath(NPC npc, boolean predicted)
	{
		if (!config.larvaWarnings() || !isLarva(npc))
		{
			return;
		}

		if (!marked.add(npc))
		{
			// Already marked by a prediction: move the area to where it actually died, in case it
			// stepped after the prediction, and make sure its countdown is running.
			for (LarvaZone zone : zones)
			{
				if (zone.getNpc() == npc)
				{
					zone.southWestTile = npc.getWorldLocation();
				}
			}
			startCountdown(npc);
			return;
		}

		// getWorldLocation() is the NPC's true (server-side) tile, not where its model is drawn mid-walk.
		NPCComposition composition = npc.getTransformedComposition();
		int size = composition != null ? composition.getSize() : 1;
		LarvaZone zone = new LarvaZone(npc, npc.getWorldLocation(), size, config.larvaTicks());
		if (predicted)
		{
			// Count down through the projectile's flight plus the full duration, so the number shown is
			// how long the area really has left. Without a projectile to time, pause until the hit lands.
			zone.awaitingHit = true;
			int travelTicks = projectileTravelTicks(npc);
			zone.ticksRemaining += travelTicks;
			zone.counting = travelTicks > 0;
		}
		zones.add(zone);
		updateSafe();
	}

	/** Doom can still move before a larva dies, so this is checked every tick an area is up. */
	private void updateSafe()
	{
		NPC doom = null;
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			// Not while he's burrowed: nothing says the blast still counts as hitting him then
			if (npc != null && (npc.getId() == NpcID.DOM_BOSS || npc.getId() == NpcID.DOM_BOSS_SHIELDED) && !npc.isDead())
			{
				doom = npc;
				break;
			}
		}
		for (LarvaZone zone : zones)
		{
			zone.safe = doom != null && overlaps(zone, doom);
		}
	}

	private static boolean overlaps(LarvaZone zone, NPC doom)
	{
		NPCComposition composition = doom.getTransformedComposition();
		WorldPoint tile = doom.getWorldLocation();
		if (composition == null || tile == null)
		{
			return false;
		}
		int size = composition.getSize();
		int x = zone.southWestTile.getX() - LarvaZone.RADIUS;
		int y = zone.southWestTile.getY() - LarvaZone.RADIUS;
		return x < tile.getX() + size && x + zone.getAreaSize() > tile.getX()
			&& y < tile.getY() + size && y + zone.getAreaSize() > tile.getY();
	}

	private void reset()
	{
		acid.clear();
		doom = null;
		thrower = null;
		meleeCharge = false;
		attackTicks = 0;
		lane.clear();
		lastThrow = -100;
		groundMarks.clear();
		projectiles.clear();
		killTicks = 0;
		myHits = 0;
		killPredictor.clearShots();
		earths.clear();
		resetShield();
		zones.clear();
		marked.clear();
		tracked.clear();
		xpThisTick.clear();
		earthTicks = 0;
	}

	private static final class TrackedNpc
	{
		final int maxHp;
		/** Current HP from hitsplats (exact if followed from full health). */
		int hp;
		/** Your damage known from XP drops whose hitsplats haven't landed yet. */
		int pendingDamage;
		/** Your hitsplat damage that landed this tick before its XP was processed (melee). */
		int landedBeforeXp;
		/** Tick the death was predicted on, or -1. */
		int predictedTick = -1;

		TrackedNpc(int hp, int maxHp)
		{
			this.hp = hp;
			this.maxHp = maxHp;
		}
	}
}
