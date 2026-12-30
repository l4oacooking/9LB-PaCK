package dev.season.arena;

import com.mojang.serialization.Lifecycle;
import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Furniture;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.Notify;
import dev.season.api.Players;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Tournaments. Whoever joins leaves the real world completely: everything they are and have is put into the {@link Vault}, they play in a world of their own with copies, and get it all back afterwards.
 * There is one tournament at a time, because a small group of friends should end up in the same one. The big ones cost whoever starts them something, and now and then one starts by itself: see {@link Surprise}.
 */
public final class Arena implements ModInitializer {
	public static final String APP = "tournaments";

	private static Vault<CompoundTag> vault;
	private static Lobby lobby;
	private static Land place;
	private static Tournament now;
	/** Whose pockets are being emptied right now. What does not fit must wait until they are back. */
	private static final Set<UUID> entering = new HashSet<>();
	/** Who got their things back while joining, until the end of that tick; see {@link Body#settle}. */
	private static final Map<UUID, Body.Spot> arrived = new HashMap<>();
	/** When somebody last came to watch. */
	private static final Map<UUID, Integer> looked = new HashMap<>();
	/** The whole world is saved for everybody who comes to watch, so nobody can do that all the time. */
	private static final int LOOK_AGAIN = 10 * 20;
	private static boolean changed;
	private static final int SAVE_AHEAD = 8 * 20;
	/** For a game right where everybody is: who knows that it comes, and where those stood who were told that they will be hunted. */
	private static final Set<UUID> told = new HashSet<>();
	private static final Map<UUID, Body.Spot> homes = new HashMap<>();

	@Override public void onInitialize() {
		Body.init();
		Fields.init();
		Wings.init();
		Talk.init();
		Games.add(new LastAlive());
		Games.add(new HungerGames());
		Away.when(p -> holds(p) || entering.contains(p.getUUID()));
		Apps.onOpen(APP, Arena::show);
		// The app says at once which fee somebody can pay.
		Money.onChange((server, who) -> { if (Apps.viewers(server, APP).stream().anyMatch(p -> p.getUUID().equals(who))) changed = true; });

		ServerLifecycleEvents.SERVER_STARTING.register(Fields::clear);
		ServerLifecycleEvents.SERVER_STARTED.register(Arena::open);
		ServerLifecycleEvents.SERVER_STOPPING.register(Arena::stop);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { Herald.hide(); vault = null; lobby = null; place = null; now = null; arrived.clear(); looked.clear(); told.clear(); homes.clear(); CopyGenerator.PIECES.clear(); Mirror.forget(); Hop.clear(); Wings.clear(); });
		ServerChunkEvents.CHUNK_LOAD.register(Mirror::loaded);
		ServerTickEvents.END_SERVER_TICK.register(Arena::tick);
		ServerPlayerEvents.JOIN.register(Arena::joined);
		// Everything is given back before the player is saved for the last time, so their file never holds the copies.
		ServerPlayerEvents.LEAVE.register(Arena::left);
		rules();
	}

	/** Looks what is still kept from before. Runs when the server starts; the tests on a real server call it to play a crash. */
	public static void open(MinecraftServer server) {
		vault = new Vault<>(new Safe(server), () -> ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE), (what, e) -> Season.LOG.error(what, e));
		vault.open();
		if (vault.size() > 0) Season.LOG.info("The server stopped during a tournament. {} players get their things back when they join.", vault.size());
		Records.refundAll(server);
	}

	/** Everybody goes home before the server closes, so nobody has to rely on what is kept. Public for the tests, too. */
	public static void stop(MinecraftServer server) {
		if (lobby != null) forget(server);
		Herald.hide();
		if (now != null) { now.cancel("The server is closing."); now = null; }
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) bringHome(p);
	}

	private static void joined(ServerPlayer p) {
		// How many could play is part of the app.
		changed = true;
		if (holds(p)) {
			bringHome(p);
			// Also when only saving them went wrong: they are at home, and what they sat on inside must not be.
			if (!isInside(p)) arrived.put(p.getUUID(), Body.Spot.of(p));
		} else if (Fields.isArena(p.level())) {
			// Their kept file and its copy are both broken, or somebody went in with a command. The land here is thrown away, so nobody can stay; they keep what they carry.
			Season.LOG.error("{} joined in the world for tournaments, but nothing is kept for them", p.getPlainTextName());
			p.teleport(p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
		}
		Net.send(p, call(p));
	}

	private static void left(ServerPlayer p) {
		arrived.remove(p.getUUID());
		looked.remove(p.getUUID());
		Wings.left(p);
		if (now != null) now.leave(p);
		bringHome(p);
		Hop.left(p.getUUID());
		if (lobby != null) lobby.gone(p.getUUID());
		changed = true;
	}

	// ---- the vault

	public static Vault<CompoundTag> vault() { return vault; }
	/** True while somebody's real things are kept, so everything on them is a copy. */
	public static boolean holds(ServerPlayer p) { return vault != null && vault.holds(p.getUUID()); }

	/** True if everything Minecraft calls experimental about a world comes from this mod. */
	public static boolean onlyOurs(RegistryAccess all) { return all.registries().allMatch(r -> onlyOurs(r.value())); }
	private static <T> boolean onlyOurs(Registry<T> r) {
		return r.registryLifecycle() == Lifecycle.stable() || r.registryKeySet().stream().allMatch(k -> k.identifier().getNamespace().equals(Season.ID)
			|| r.registrationInfo(k).map(i -> i.lifecycle() == Lifecycle.stable()).orElse(false));
	}

	/** In one of the worlds for tournaments. */
	public static boolean isInside(net.minecraft.world.entity.Entity e) { return Fields.isArena(e.level()); }

	/** Everything half-held goes into the pockets; until {@link #take} is over they count as away. */
	static void pocket(ServerPlayer p) {
		entering.add(p.getUUID());
		try { new Body(p).pocket(); } finally { entering.remove(p.getUUID()); }
	}

	/** Everything onto the disk at once. For tests. */
	public static void saveNow(MinecraftServer server) { server.saveEverything(true, true, false); }
	static void saveWorld(MinecraftServer server) {
		server.saveEverything(true, false, false);
		server.overworld().getDataStorage().saveAndJoin();
	}

	/** Where this player comes back to, or null if they are at home. */
	static Body.Spot homeOf(MinecraftServer server, UUID who) { return Body.Spot.of(server, vault.all(who)); }

	/** The way in. False, and nothing has changed, if their things could not be kept. @param home where they come back to, or null for where they are now */
	static boolean take(ServerPlayer p, Body.Spot home, UnaryOperator<CompoundTag> dress) {
		Body body = new Body(p, home);
		try {
			Body.lookAway(p);
			vault.take(body, dress);
			body.freshen();
			return true;
		} catch (IOException | RuntimeException e) {
			Season.LOG.error("{} could not go into the tournament", p.getPlainTextName(), e);
			if (vault.holds(p.getUUID())) bringHome(p);
			return false;
		}
	}

	/** The only way out, whatever the reason. Does nothing for somebody who is at home. */
	static boolean bringHome(ServerPlayer p) {
		if (!holds(p)) return true;
		try {
			Body.lookAway(p);
			vault.giveBack(new Body(p));
			Net.send(p, Talk.Inside.NONE);
			Net.send(p, Talk.Point.NONE);
			return true;
		} catch (IOException e) {
			// They have everything, but it is not on the disk yet. The tick tries again.
			Season.LOG.error("{} is back but could not be saved", p.getPlainTextName(), e);
		} catch (RuntimeException e) {
			Season.LOG.error("{} could not be brought back. Everything is still kept in the folder season_arena of the world.", p.getPlainTextName(), e);
			if (!p.hasDisconnected()) p.connection.disconnect(Component.literal("Your things are safe. Join again to get them back."));
		}
		return false;
	}

	// ---- starting and joining

	private static void tick(MinecraftServer server) {
		if (vault == null) return;
		if (!arrived.isEmpty()) {
			arrived.forEach((who, home) -> { ServerPlayer p = Players.online(server, who); if (p != null) new Body(p).settle(home); });
			arrived.clear();
		}
		if (server.getTickCount() % 100 == 0) {
			vault.tidy();
			if (vault.size() > 0) for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) if (now == null || !now.has(p.getUUID())) bringHome(p);
		}
		if (server.getTickCount() % Surprise.STEP == 0) {
			Game next = Herald.next(server, lobby == null && now == null);
			if (next != null) announce(server, next);
		}
		if (lobby != null) decide(server);
		else if (now != null) {
			Tournament.Phase before = now.phase();
			now.tick();
			if (now.phase() != before) changed = true;
			if (now.phase() == Tournament.Phase.OVER) now = null;
		}
		Mirror.tick(server);
		Wings.tick(server);
		if (lobby != null && lobby.announced()) Herald.show(server, lobby.game.title(), lobby.left()); else Herald.hide();
		boolean waiting = now != null && !now.started();
		// During five minutes the clocks of the players would run away from this one.
		if (changed || waiting && server.getTickCount() % 20 == 0 || lobby != null && lobby.announced() && server.getTickCount() % 200 == 0) {
			changed = false;
			for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) Net.send(p, call(p));
			for (ServerPlayer p : Apps.viewers(server, APP)) show(p);
		}
	}

	private static List<UUID> online(MinecraftServer server) { return server.getPlayerList().getPlayers().stream().map(ServerPlayer::getUUID).toList(); }

	private static void decide(MinecraftServer server) {
		Game game = lobby.game;
		try {
			// A game that starts by itself is announced long before; its land is only made in the last minute.
			if (place == null && lobby.left() <= Surprise.LAST_CALL) {
				// The copy of the match before is being thrown away. Until then the clock stands still.
				if (lobby.here() && Mirror.busy()) return;
				place = lobby.here() ? new Here(server, game, Arena::playing, Arena::hunted) : land(server, game, lobby.field);
				if (lobby.here()) for (UUID who : lobby.in()) remind(Players.online(server, who));
				Herald.say(server, Surprise.lastCall(game.title(), lobby.in().size(), game.minPlayers()));
				changed = true;
			}
			if (place != null) place.ready();
		} catch (RuntimeException e) {
			Season.LOG.error("There is no land for the tournament", e);
			call_off(server, "The land for it could not be made.");
			return;
		}
		int left = lobby.left();
		// Everything is written down at the start. What can be written before does not hold anybody up then.
		if (lobby.here() && left == SAVE_AHEAD) server.saveEverything(true, false, false);
		Lobby.Now next = lobby.tick(online(server));
		if (lobby.here()) {
			if (lobby.left() > left) {
				// Somebody else is hunted now, and they have five minutes, too.
				Herald.say(server, Surprise.again(game.title()));
				if (place != null) { place.close(); place = null; }
			}
			tell(server);
		}
		switch (next) {
			case WAIT -> {}
			case GO -> {
				if (place instanceof Here h) h.hurry = true;
				now = new Tournament(server, lobby, place, homes);
				lobby = null;
				place = null;
				told.clear();
				homes.clear();
				changed = true;
			}
			case NOBODY -> call_off(server, lobby.byItself() ? "Too few wanted to play. See you at the next one!" : "Not enough players this time.");
			case WITHDRAWN -> call_off(server, Players.name(server, lobby.starter) + ", who started it, is not coming.");
		}
	}

	/** Who plays the game that is announced or getting ready, and whom the others are after. */
	private static Collection<UUID> playing() { return lobby != null ? lobby.in() : now != null ? now.planned() : List.of(); }
	private static Collection<UUID> hunted() { return lobby != null ? lobby.drawn() : now != null ? now.hunted() : List.of(); }

	/** This player must not fly now. */
	static boolean staysDown(ServerPlayer p) {
		if (now != null) return now.game.noFlying() && (now.has(p.getUUID()) || !now.started() && now.hunted().contains(p.getUUID()));
		return lobby != null && lobby.game.noFlying() && lobby.drawn().contains(p.getUUID());
	}

	/** A game right where everybody is has been announced: everybody who plays is told once, also who comes later, and whoever is hunted at once. */
	private static void tell(MinecraftServer server) {
		homes.keySet().retainAll(lobby.drawn());
		// Whoever was gone or did not want to hears it again.
		told.retainAll(lobby.in());
		for (UUID who : lobby.in()) {
			boolean drawn = lobby.drawn().contains(who);
			ServerPlayer p = Players.online(server, who);
			if (p == null || (drawn ? homes.containsKey(who) : !told.add(who))) continue;
			if (drawn) { Body.Spot ground = Here.landing(p); homes.put(who, ground == null ? Body.Spot.of(p) : ground); told.add(who); }
			Game.Warning w = lobby.game.warning(drawn, Surprise.in(lobby.left()));
			Net.send(p, new Talk.Title(w.title(), w.below()));
			String note = note(p);
			Notify.send(p, APP, lobby.game.title(), w.title() + (w.title().endsWith("!") ? " " : ". ") + w.below() + "." + (note.isEmpty() ? "" : " " + note));
			changed = true;
		}
	}
	/** What only this player has to know before a game right where everybody is, or nothing. */
	private static String note(ServerPlayer p) {
		Game game = lobby != null ? lobby.game : now.game;
		return (p.level() == p.level().getServer().overworld() ? "" : "You are not in the Overworld, so you start near the spawn point. ") + (game.noFlying() && Wings.wears(p) ? Wings.CHESTPLATE : "");
	}
	/** Once more in the last minute, for those who still have to do something. */
	private static void remind(ServerPlayer p) {
		if (p == null) return;
		String note = note(p);
		if (!note.isEmpty()) Notify.send(p, APP, lobby.game.title(), note.strip());
	}

	private static Place land(MinecraftServer server, Game game, Game.Field field) { return new Place(server, field, Math.clamp(game.radius(server.getPlayerList().getPlayerCount()), 8, 400)); }

	private static void call_off(MinecraftServer server, String why) {
		Lobby was = lobby;
		forget(server);
		if (was.announced()) Herald.say(server, was.game.title() + " is off this time. " + why);
		else for (UUID who : was.in()) if (was.cost == 0 || !who.equals(was.starter)) Notify.send(server, who, APP, was.game.title(), why + (was.fee > 0 ? " Nobody has paid anything." : ""));
		// Also if they have left: they want to know where their money is.
		if (was.cost > 0) Notify.send(server, was.starter, APP, was.game.title(), why + " You have your " + Money.text(was.cost) + " back.");
	}

	/** Nobody decides any more, and whoever has paid for it has the money again. */
	private static void forget(MinecraftServer server) {
		if (place != null) place.close();
		lobby = null;
		place = null;
		told.clear();
		homes.clear();
		Records.refundAll(server);
		changed = true;
	}

	/** In five minutes this game starts by itself. */
	private static void announce(MinecraftServer server, Game game) {
		lobby = Lobby.byItself(game);
		changed = true;
		Herald.say(server, Surprise.first(game.title()));
		if (lobby.here()) { lobby.begin(online(server)); tell(server); }
		else Notify.all(server, APP, game.title(), "It starts by itself in 5 minutes and costs nothing. Say here whether you play.");
	}

	/** Somebody pressed "Start". Returns why it does not work, or nothing. */
	public static String start(ServerPlayer p, String id, boolean own, long fee) { return start(p, id, own, 0, fee); }
	/** @param chosen see {@link Game#with} */
	public static String start(ServerPlayer p, String id, boolean own, int chosen, long fee) {
		MinecraftServer server = p.level().getServer();
		Game kind = Games.get(id);
		if (vault == null || kind == null) return "There is no such game.";
		Game game = kind.with(chosen & (1 << kind.choices().size()) - 1);
		if (now != null || lobby != null && !lobby.byItself()) return "There is a tournament already. Wait until it is over.";
		if (lobby != null) {
			String why = Surprise.whyNot(lobby.game.title(), lobby.left(), lobby.in().size(), lobby.game.minPlayers(), game.cost() > 0);
			if (!why.isEmpty()) return why;
		}
		if (Away.is(p)) return "You are still in a tournament.";
		if (!Body.ready(p)) return "You cannot start one right now.";
		int online = server.getPlayerList().getPlayerCount();
		if (online < game.minPlayers()) return "This needs " + game.minPlayers() + " players. " + (online == 1 ? "Only you are" : "Only " + online + " are") + " here.";
		long cost = game.cost();
		if (!Money.has(server, p.getUUID(), cost)) return "It costs " + Money.text(cost) + " to start this, and you have " + Money.text(Money.balance(server, p.getUUID())) + ".";
		boolean here = game.field() == Game.Field.HERE;
		// Everybody is in it without a word, so nobody pays for it either.
		if (here && fee != 0) return "There is no fee in this game, because everybody is in it.";
		if (fee < 0 || !Money.has(server, p.getUUID(), fee)) return "The fee cannot be more than you have yourself.";
		if (!Money.has(server, p.getUUID(), cost + fee)) return "You need " + Money.text(cost + fee) + ": " + Money.text(cost) + " to start it and the fee.";
		boolean items = game.items() == Game.Items.CHOICE ? own : game.items() == Game.Items.OWN;
		Place land = null;
		// The copy of the world is only made in the last minute.
		if (!here) try { land = land(server, game, game.field()); }
		catch (RuntimeException e) { Season.LOG.error("There is no land for the tournament", e); return "The world for tournaments is missing on this server."; }
		// The last thing that can go wrong. From here on the money is in the pot, and every way out of it is in Records.
		if (!Records.payCost(server, p.getUUID(), cost, game.title())) { if (land != null) land.close(); return "You do not have the " + Money.text(cost) + " any more."; }
		String name = p.getGameProfile().name();
		if (lobby != null) {
			Herald.putOff(server, lobby.game);
			Herald.say(server, Surprise.putOffFor(lobby.game.title(), name, game.title()));
		}
		place = land;
		lobby = new Lobby(game, p.getUUID(), game.field(), items, fee);
		changed = true;
		if (here) {
			Herald.say(server, Surprise.first(game.title(), name));
			lobby.begin(online(server));
			tell(server);
			return "";
		}
		for (ServerPlayer o : List.copyOf(server.getPlayerList().getPlayers())) if (o != p) Notify.send(o, APP, game.title(), name + " starts a tournament" + (cost == 0 ? "" : " and puts " + Money.text(cost) + " into the pot") + ". " + (fee == 0 ? "It costs you nothing." : "The fee is " + Money.text(fee) + "."));
		return "";
	}

	public static void press(ServerPlayer p, Talk.Click what, UUID who) {
		UUID id = p.getUUID();
		switch (what) {
			case JOIN -> {
				if (lobby == null) return;
				if (!Money.has(p.level().getServer(), id, lobby.fee)) { Notify.send(p, APP, lobby.game.title(), "You need " + Money.text(lobby.fee) + " to join."); return; }
				if (lobby.answer(id, true)) changed = true;
			}
			case NOT_NOW -> { if (lobby != null && lobby.answer(id, false)) changed = true; }
			case LEAVE -> {
				if (lobby != null) { if (lobby.answer(id, false)) changed = true; }
				else if (now != null && (now.has(id) || now.planned().contains(id))) { now.leave(p); changed = true; }
			}
			case WATCH -> {
				if (now == null) return;
				if (now.has(id)) { now.look(p, who); return; }
				String why = now.noWatching(p);
				if (!why.isEmpty()) { Notify.send(p, APP, now.game.title(), why); return; }
				int tick = p.level().getServer().getTickCount();
				if (tick < looked.getOrDefault(id, -LOOK_AGAIN) + LOOK_AGAIN) { Notify.send(p, APP, now.game.title(), "You were just there. Try again in a few seconds."); return; }
				looked.put(id, tick);
				if (now.watch(p)) changed = true; else Notify.send(p, APP, now.game.title(), "Your things could not be kept safe, so you stay here. Nothing was touched.");
			}
		}
	}

	private static Talk.Call call(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		UUID id = p.getUUID();
		if (lobby != null) {
			List<UUID> in = lobby.in();
			return new Talk.Call(Talk.Stage.ASK, lobby.game.title(), lobby.game.rules(), lobby.game.icon(), lobby.byItself() ? "" : Players.name(server, lobby.starter), lobby.own, lobby.field.ordinal(), lobby.fee, lobby.cost,
				lobby.cost + lobby.fee * in.size() + Records.bank(server, lobby.game.id(), in.size()), lobby.left(), lobby.whole, place == null ? 0 : place.percent(), lobby.game.minPlayers(), in, !lobby.answered(id) ? 0 : lobby.in(id) ? 1 : 2,
				lobby.drawn().contains(id), lobby.here() && lobby.in(id) ? note(p) : "");
		}
		if (now == null) return Talk.Call.NONE;
		boolean on = now.started();
		// Whoever only watches does not make the prize bigger.
		List<UUID> in = List.copyOf(on ? now.players() : now.planned());
		return new Talk.Call(on ? Talk.Stage.PLAY : Talk.Stage.LAND, now.game.title(), now.game.rules(), now.game.icon(), "", now.ownItems(), now.place().field().ordinal(), now.fee, now.cost,
			on ? now.prize() : now.cost + now.fee * in.size() + Records.bank(server, now.game.id(), in.size()), 0, 0, now.place().percent(), now.game.minPlayers(), in, on ? now.has(id) ? 1 : 2 : in.contains(id) ? 1 : 2,
			!on && now.hunted().contains(id), !on && now.here() && in.contains(id) ? note(p) : "");
	}

	/** The rules for everything that can be chosen. */
	private static List<String> ways(Game g) { return g.choices().isEmpty() ? List.of() : IntStream.range(0, 1 << g.choices().size()).mapToObj(n -> g.with(n).rules()).toList(); }

	private static void show(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		List<Talk.Kind> kinds = new ArrayList<>();
		for (Game g : Games.all()) kinds.add(new Talk.Kind(g.id(), g.title(), g.rules(), g.icon(), g.minPlayers(), g.minutes(), g.items().ordinal(), g.field().ordinal(), Prizes.pause(Records.bankPaid(server, g.id()), Clock.now(server)), g.cost(), g.choices(), ways(g)));
		Net.send(p, call(p));
		Net.send(p, new Talk.State(kinds, Records.past(server), Records.best(server), server.getPlayerList().getPlayerCount(), Money.balance(server, p.getUUID())));
	}

	// ---- the rules inside

	/** The running tournament if this player is in it. */
	private static Tournament in(Player player) { return now != null && player instanceof ServerPlayer p && now.has(p.getUUID()) ? now : null; }

	private static void rules() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, by, amount) -> {
			if (!(entity instanceof ServerPlayer p) || in(p) == null) return true;
			// Falling out of the world and the like always counts, or nobody could ever be out.
			return in(p).mayHurt(by, p) || by.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && in(p).mayAct(p);
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, by, amount) -> {
			if (!(entity instanceof ServerPlayer p) || !holds(p)) return true;
			if (savedByTotem(p, by)) return true;
			Tournament t = in(p);
			// Nobody may die while they only carry copies, not even in the moment before they are brought home.
			if (t == null) p.setHealth(p.getMaxHealth()); else t.died(p, by);
			return false;
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, extra) -> in(player) == null || in(player).mayBreak((ServerPlayer) player, pos, state));
		AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> in(player) == null || player.isSpectator() || in(player).mayAct((ServerPlayer) player) ? InteractionResult.PASS : InteractionResult.FAIL);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> in(player) == null || player.isSpectator() || in(player).mayAct((ServerPlayer) player) ? InteractionResult.PASS : InteractionResult.FAIL);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> in(player) == null || in(player).mayAct((ServerPlayer) player) && ours(in(player), BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())) ? InteractionResult.PASS : InteractionResult.FAIL);
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> in(player) == null ? InteractionResult.PASS : useBlock(in(player), (ServerPlayer) player, hand, hit));
		UseItemCallback.EVENT.register((player, level, hand) -> in(player) == null ? InteractionResult.PASS : useItem(in(player), (ServerPlayer) player, hand));
	}

	private static boolean savedByTotem(ServerPlayer p, DamageSource by) {
		if (by.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
		for (InteractionHand h : InteractionHand.values()) if (p.getItemInHand(h).has(DataComponents.DEATH_PROTECTION)) return true;
		return false;
	}

	/**
	 * Blocks and things of other mods and other parts of this one may be connected with the real world: a shop, a storage, a contract. In here they are only decoration.
	 * Right where everybody is, people are in their own houses, and what stands there works: drawers, and also Groovebox's players, cabinets, seats and screens, because everything they know is in the block itself, which is a copy.
	 */
	private static boolean ours(Tournament t, Identifier id) {
		if (id.getNamespace().equals(Season.ID)) return id.getPath().startsWith("arena_") || id.getPath().startsWith("games_") || id.getPath().startsWith("races_") || id.getPath().equals("phone");
		return t.here() || id.getNamespace().equals("minecraft") || Furniture.is(id.getNamespace());
	}
	/** The same for something in the hand. A camera keeps its photos outside of the world, and a carried boombox and a microphone belong to the player and not to the copy. */
	private static boolean oursInHand(Tournament t, ItemStack held) {
		Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
		return ours(t, id) && (!id.getNamespace().equals("groovebox") || id.getPath().equals("vinyl"));
	}

	private static InteractionResult useBlock(Tournament t, ServerPlayer p, InteractionHand hand, BlockHitResult hit) {
		if (!t.mayAct(p)) return no(p);
		BlockPos pos = hit.getBlockPos();
		BlockState state = p.level().getBlockState(pos);
		if (hand == InteractionHand.MAIN_HAND && t.use(p, pos)) return InteractionResult.SUCCESS;
		ItemStack held = p.getItemInHand(hand);
		if (state.getBlock() instanceof EnderChestBlock && !t.here()) { t.title(p, "", "Ender chests stay closed in here"); return no(p); }
		if (!ours(t, BuiltInRegistries.BLOCK.getKey(state.getBlock()))) return no(p);
		// Sleeping would skip the night for everybody and move somebody's home.
		if (t.here() && state.getBlock() instanceof BedBlock) { t.title(p, "", "No time to sleep now"); return no(p); }
		// A door still opens for somebody who holds a block they may not place.
		if (!p.isSecondaryUseActive() && opens(p, pos, state)) return InteractionResult.PASS;
		if (!oursInHand(t, held)) return no(p);
		if (held.getItem() instanceof BlockItem) return t.mayPlace(p, new BlockPlaceContext(p, hand, held, hit).getClickedPos()) ? InteractionResult.PASS : no(p);
		if (held.getItem() instanceof FlintAndSteelItem || held.getItem() instanceof FireChargeItem) return t.mayPlace(p, pos.relative(hit.getDirection())) ? InteractionResult.PASS : no(p);
		// Axe, shovel, hoe, bone meal and brushes change the block itself.
		if (!held.isEmpty() && held.has(DataComponents.TOOL)) return t.mayBreak(p, pos, state) ? InteractionResult.PASS : no(p);
		return InteractionResult.PASS;
	}

	private static boolean opens(ServerPlayer p, BlockPos pos, BlockState state) {
		return state.getMenuProvider(p.level(), pos) != null || state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock
			|| state.getBlock() instanceof ButtonBlock || state.getBlock() instanceof LeverBlock;
	}

	private static InteractionResult useItem(Tournament t, ServerPlayer p, InteractionHand hand) {
		ItemStack held = p.getItemInHand(hand);
		if (!t.mayAct(p) || !oursInHand(t, held)) return no(p);
		if (held.getItem() instanceof BucketItem && p.pick(p.blockInteractionRange(), 1, true) instanceof BlockHitResult hit && hit.getType() != HitResult.Type.MISS
			&& !(t.mayPlace(p, hit.getBlockPos()) && t.mayPlace(p, hit.getBlockPos().relative(hit.getDirection())))) return no(p);
		return InteractionResult.PASS;
	}

	/** Their own game has already shown it as done. */
	private static InteractionResult no(ServerPlayer p) {
		p.containerMenu.sendAllDataToRemote();
		return InteractionResult.FAIL;
	}

	/** What is going on, or null. For the tests on a real server. */
	public static Tournament running() { return now; }
	public static boolean deciding() { return lobby != null; }
	/** True until the land everybody waits for is there. */
	public static boolean waitsForLand() { return place != null && place.center() == null || now != null && now.phase() == Tournament.Phase.LAND || lobby != null && lobby.here() && Mirror.busy() && place == null; }
	/** The game that starts by itself in some minutes, or null. */
	public static Game announced() { return lobby != null && lobby.byItself() ? lobby.game : null; }
	/** The bar that says so, or null. */
	public static net.minecraft.server.level.ServerBossEvent bar() { return Herald.bar(); }
	/** As if the waiting for the next big game was over and it was this one's turn, or as if it had just begun. */
	public static void soon(MinecraftServer server, String game) { Herald.soon(server, Games.get(game)); }
	public static void notSoon(MinecraftServer server) { Herald.notSoon(server); }
}
