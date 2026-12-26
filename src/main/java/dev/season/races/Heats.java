package dev.season.races;

import dev.season.Season;
import dev.season.api.Away;
import dev.season.api.Fights;
import dev.season.api.Money;
import dev.season.api.MoneyBags;
import dev.season.api.Net;
import dev.season.api.Players;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;

/** All races that are going on in the real world, how they begin, and what racers may do meanwhile. */
public final class Heats {
	/** How far from the start one can begin a race. */
	static final double AT_START = 8;
	/** From farther away nobody is carried back to the start, or tracks would be a free way to travel. */
	static final double CARRIED = 256;
	/** On boats that are lent to racers. They vanish with the race and never drop anything. */
	static final String LENT = "season_races_boat";

	private static final List<Heat> ON = new ArrayList<>();
	private static final List<Entity> STRAY = new ArrayList<>();
	/** Who has just finished a run against the clock, on which track and where. Only they are carried back to the start for another one. */
	private static final Map<UUID, Again> AGAIN = new HashMap<>();
	private record Again(UUID track, GlobalPos at) {}
	/** Set by the client: whether the player at this PC is racing. Then their game does not show for a moment what the server refuses. */
	public static BooleanSupplier here = () -> false;

	/** Would carry somebody past the way. Refused rather than punished, so nobody loses a pearl or a run by a wrong click. */
	private static final Set<Item> SHORTCUTS = Set.of(Items.ENDER_PEARL, Items.WIND_CHARGE, Items.CHORUS_FRUIT, Items.TRIDENT, Items.FIREWORK_ROCKET);
	/** The way itself hurts: that is a mistake like a fall, no reason to lose one's things. */
	private static final Set<ResourceKey<DamageType>> THE_WAY = Set.of(DamageTypes.CACTUS, DamageTypes.IN_WALL, DamageTypes.CRAMMING, DamageTypes.SWEET_BERRY_BUSH, DamageTypes.STALAGMITE, DamageTypes.FALLING_BLOCK, DamageTypes.FALLING_ANVIL,
		DamageTypes.FALLING_STALACTITE, DamageTypes.FELL_OUT_OF_WORLD);

	private Heats() {}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(Heats::tick);
		ServerLifecycleEvents.SERVER_STARTED.register(Purse::everything);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> { for (Heat h : List.copyOf(ON)) h.cancel("The server is closing."); Purse.everything(server); });
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { ON.clear(); STRAY.clear(); AGAIN.clear(); });
		// Before they are saved for the last time, so that no lent boat is saved with them.
		ServerPlayerEvents.LEAVE.register(p -> { AGAIN.remove(p.getUUID()); for (Heat h : List.copyOf(ON)) h.left(p); });
		ServerEntityEvents.ENTITY_LOAD.register((e, level) -> { if (e.getTags().contains(LENT) && ON.stream().noneMatch(h -> h.lent(e))) STRAY.add(e); });
		rules();
	}

	private static void rules() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, by, amount) -> {
			Heat h = e instanceof ServerPlayer p ? of(p.getUUID()) : null;
			return h == null || h.mayHurt((ServerPlayer) e, by, theWay(by));
		});
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack s = player.getItemInHand(hand);
			return racing(player) && shortcut(s) && !(s.getItem() instanceof BlockItem && s.has(DataComponents.FOOD)) ? no(player) : InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!racing(player) || !shortcut(player.getItemInHand(hand))) return InteractionResult.PASS;
			BlockState s = level.getBlockState(hit.getBlockPos());
			// Only what surely opens by hand: next to an iron door the block in the hand would be placed after all.
			boolean handle = s.getBlock() instanceof ButtonBlock || s.getBlock() instanceof LeverBlock || s.getBlock() instanceof FenceGateBlock || s.is(BlockTags.WOODEN_DOORS) || s.is(BlockTags.WOODEN_TRAPDOORS);
			return handle && !player.isSecondaryUseActive() ? InteractionResult.PASS : no(player);
		});
		AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> racing(player) ? InteractionResult.FAIL : InteractionResult.PASS);
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, extra) -> !racing(player));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer p) || !entity.getTags().contains(LENT)) return InteractionResult.PASS;
			Heat h = of(p.getUUID());
			return h != null && h.boatOf(p.getUUID()) == entity ? InteractionResult.PASS : InteractionResult.FAIL;
		});
	}

	private static boolean racing(Player p) {
		if (p instanceof ServerPlayer s) { Heat h = of(s.getUUID()); return h != null && h.runs(s.getUUID()); }
		return p.level().isClientSide() && here.getAsBoolean();
	}

	private static InteractionResult no(Player p) {
		// Said by their own game, because it does not even ask the server then.
		p.displayClientMessage(Component.literal("You cannot use this during a race."), true);
		// Their own game may have taken it out of the hand already.
		if (p instanceof ServerPlayer s) s.containerMenu.sendAllDataToRemote();
		return InteractionResult.FAIL;
	}

	private static boolean shortcut(ItemStack s) { return SHORTCUTS.contains(s.getItem()) || s.getItem() instanceof BlockItem || s.getItem() instanceof BucketItem || s.getItem() instanceof BoatItem || s.getItem() instanceof MinecartItem; }

	private static boolean theWay(DamageSource by) {
		return by.getEntity() == null && (by.is(DamageTypeTags.IS_FALL) || by.is(DamageTypeTags.IS_FIRE) || by.is(DamageTypeTags.IS_DROWNING) || by.is(DamageTypeTags.IS_FREEZING) || by.typeHolder().unwrapKey().filter(THE_WAY::contains).isPresent());
	}

	// ---- which ones there are ----

	/** The race somebody is in or waits for, or null. */
	static Heat of(UUID player) { for (Heat h : ON) if (!h.over() && h.has(player)) return h; return null; }
	/** Whether the track must not change now. */
	static boolean busy(UUID track) { return ON.stream().anyMatch(h -> !h.over() && h.track.equals(track)); }
	private static Heat gathering(UUID track) { return ON.stream().filter(h -> h.track.equals(track) && h.gathers()).findFirst().orElse(null); }

	private static void tick(MinecraftServer server) {
		STRAY.forEach(Entity::discard);
		STRAY.clear();
		for (Heat h : List.copyOf(ON)) try { h.tick(); } catch (RuntimeException e) { stopped(h, e); }
		ON.removeIf(Heat::over);
		Tracks.tick(server);
	}

	private static void stopped(Heat h, RuntimeException e) {
		Season.LOG.error("A race on {} had to be stopped", h.name, e);
		// The same thing can go wrong again on the way out, and that must not stop the server.
		try { h.cancel("Something went wrong with this race."); } catch (RuntimeException again) { Season.LOG.error("And it did not even stop properly", again); ON.remove(h); }
	}

	// ---- beginning ----

	/** After a run against the clock: they may be carried back to the start, as long as they are still where it has ended. */
	static void mayGoAgain(ServerPlayer p, UUID track) { AGAIN.put(p.getUUID(), new Again(track, GlobalPos.of(p.level().dimension(), p.blockPosition()))); }
	private static boolean mayGoAgain(ServerPlayer p, Track t) {
		Again a = AGAIN.get(p.getUUID());
		return a != null && a.track.equals(t.id()) && a.at.dimension().equals(p.level().dimension()) && a.at.pos().closerThan(p.blockPosition(), 16);
	}

	/** What a run costs. While the track is closed only its builder is on it, trying it out. */
	static long fee(Track t) { return t.open() ? t.fee() : 0; }

	/** Effects that make every time worthless. Those of a beacon are fine, because the builder has put it there for everybody. */
	static String helped(ServerPlayer p) {
		for (MobEffectInstance e : p.getActiveEffects()) if (!e.isAmbient() && (e.is(MobEffects.SPEED) || e.is(MobEffects.JUMP_BOOST) || e.is(MobEffects.SLOW_FALLING) || e.is(MobEffects.LEVITATION))) return "With a potion no time counts. Drink some milk first.";
		return "";
	}

	/** Why a race must not carry this player anywhere now, or nothing: it is no way out of a fight and brings no money bag away. */
	static String held(ServerPlayer p) { return Fights.in(p) ? "Not in the middle of a fight. Wait 10 seconds." : MoneyBags.carries(p) ? "Not with a money bag in your pockets." : ""; }

	/** Why this player cannot race here now, or nothing. */
	static String why(ServerPlayer p, Track t) {
		MinecraftServer server = p.level().getServer();
		if (!p.isAlive() || p.isSpectator() || Away.is(p)) return "You cannot race right now.";
		String held = held(p);
		if (!held.isEmpty()) return held;
		if (!p.level().dimension().equals(t.route().dim()) || p.position().distanceTo(t.route().start().spot()) > AT_START) return "Stand next to the start plate.";
		if (!t.open() && !t.owner().equals(p.getUUID())) return Players.name(server, t.owner()) + " has closed this track for now.";
		if (!t.route().problem().isEmpty()) return t.route().problem();
		String gap = gap(p.level(), t.route());
		if (!gap.isEmpty()) return gap;
		if (p.getAbilities().flying) return "Stop flying first.";
		if (p.isFallFlying() || p.getEnderPearls().stream().anyMatch(e -> e.level() == p.level() && e.getDeltaMovement().horizontalDistanceSqr() > 1e-4)) return "Wait until you and your pearls have landed.";
		return helped(p);
	}

	/** Whether a plate is missing. Only looks where the land is loaded; the rest shows on the way. */
	private static String gap(ServerLevel level, Route r) {
		for (int i = Course.START; i <= r.checkpoints().size(); i++) {
			BlockPos pos = r.plate(i).pos();
			if (level.isLoaded(pos) && !(level.getBlockState(pos).getBlock() instanceof PlateBlock)) return Tracks.word(i == Course.START ? 0 : i == r.checkpoints().size() ? -1 : i + 1) + " is missing. The builder must put it back.";
		}
		return "";
	}

	static void act(ServerPlayer p, RacesNet.Act m) {
		MinecraftServer server = p.level().getServer();
		Heat mine = of(p.getUUID());
		switch (m.what()) {
			case BACK -> { if (mine != null) mine.wantsBack(p.getUUID()); return; }
			case GIVE_UP -> { if (mine != null) mine.givesUp(p); return; }
			case LEAVE -> { if (mine != null && mine.gathers()) mine.steps(p, false); return; }
			case NOW -> { if (mine != null) mine.now(); return; }
			default -> {}
		}
		Track t = Tracks.get(server, m.track());
		if (t == null) { Tracks.tell(p, "This track is gone."); Net.send(p, RacesNet.Settings.GONE); return; }
		boolean own = t.owner().equals(p.getUUID());
		if (m.what() == RacesNet.Do.LOOK) { if (t.open() || own) openView(p, t, true, ""); return; }
		// Against the clock while others gather: then it goes on without them.
		if (m.what() == RacesNet.Do.ALONE && mine != null && mine.gathers()) { mine.steps(p, false); mine = null; }
		// Whoever is done and only waits for the slower ones does not have to.
		String why = mine != null && !mine.waits(p.getUUID()) ? "You are in a race already." : "";
		if (why.isEmpty() && m.what() == RacesNet.Do.AGAIN) {
			if (!mayGoAgain(p, t) || !Tracks.there(p, t.route()) || p.position().distanceTo(t.route().start().spot()) > CARRIED) return;
			// Asked before they are carried anywhere, so that a wrong moment changes nothing.
			if (!Money.has(server, p.getUUID(), fee(t)) || fee(t) > m.fee()) why = "It costs " + Money.text(fee(t)) + " now."; else if ((why = held(p)).isEmpty() && (t.open() || own)) Heat.carry(p, t.route());
		}
		if (why.isEmpty()) why = why(p, t);
		if (why.isEmpty() && fee(t) > m.fee()) why = "It costs " + Money.text(fee(t)) + " now. Press again if that is fine.";
		if (why.isEmpty() && !Money.has(server, p.getUUID(), fee(t))) why = "You need " + Money.text(fee(t)) + " for this.";
		if (!why.isEmpty()) { if (m.what() == RacesNet.Do.AGAIN) Tracks.tell(p, why); else openView(p, t, false, why); return; }
		Heat waiting = gathering(t.id());
		if (waiting == null && m.what() == RacesNet.Do.JOIN) { openView(p, t, false, "Too late, they are gone."); return; }
		if (mine != null) mine.release(p.getUUID());
		AGAIN.remove(p.getUUID());
		switch (m.what()) {
			case ALONE, AGAIN -> {
				Heat h = new Heat(server, t, true);
				ON.add(h);
				try { h.go(List.of(p)); } catch (RuntimeException e) { stopped(h, e); }
			}
			case RACE, JOIN -> {
				if (waiting == null) ON.add(waiting = new Heat(server, t, false));
				waiting.steps(p, true);
			}
			default -> {}
		}
	}

	/** For the tests: begins a run without the menu. */
	public static void act(ServerPlayer p, String what, UUID track, long fee) { act(p, new RacesNet.Act(RacesNet.Do.valueOf(what), track, fee)); }
	/** For the tests: stops the races on one track the way a closing server stops all of them. */
	public static void stop(UUID track) { for (Heat h : List.copyOf(ON)) if (h.track.equals(track)) h.cancel("The server is closing."); }
	/** For the tests: how many plates somebody has passed, or -1 if they are in no race. */
	public static int passed(UUID who) { Heat h = of(who); return h == null ? -1 : h.passed(who); }

	// ---- the menu at the start ----

	static void openStart(ServerPlayer p, Track t, boolean open) {
		Heat h = of(p.getUUID());
		if (h != null && !h.gathers() && !h.waits(p.getUUID())) return;
		if (!t.open() && !t.owner().equals(p.getUUID())) { Tracks.tell(p, Players.name(p.level().getServer(), t.owner()) + " is still building this track."); return; }
		openView(p, t, open, "");
	}

	static void openView(ServerPlayer p, Track t, boolean open, String say) {
		MinecraftServer server = p.level().getServer();
		Route r = t.route();
		boolean here = p.level().dimension().equals(r.dim()) && p.position().distanceTo(r.start().spot()) <= AT_START;
		List<RacesNet.Line> best = new ArrayList<>();
		for (Time run : t.best()) { if (best.size() >= 30) break; best.add(line(server, run.who(), run.ticks(), "", p)); }
		Time my = Time.of(t.best(), p.getUUID());
		List<BlockPos> way = new ArrayList<>();
		if (r.problem().isEmpty()) for (int i = Course.START; i <= r.checkpoints().size(); i++) way.add(r.plate(i).pos()); else way.add(r.start().pos());
		Net.send(p, new RacesNet.View(open, here, t.id(), t.name(), Players.name(server, t.owner()), t.owner().equals(p.getUUID()), t.open(), r.boats(), r.laps(), r.length(), fee(t), t.pot(), t.runs(), t.problem(), Money.balance(server, p.getUUID()), way, r.finish().isEmpty(), best,
			my == null ? 0 : my.ticks(), say));
	}

	static RacesNet.Line line(MinecraftServer server, UUID who, int ticks, String note, ServerPlayer reader) { return new RacesNet.Line(who, Players.name(server, who), ticks, note, who.equals(reader.getUUID())); }
}
