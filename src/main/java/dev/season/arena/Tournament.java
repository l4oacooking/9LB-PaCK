package dev.season.arena;

import dev.season.Season;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/**
 * One tournament from the moment the minute of deciding is over until everybody is home again. It does everything that is the same for all games; the {@link Round} only knows its own rules.
 * A mistake in a round never hurts anybody: it ends the match, everybody gets back what they have paid and goes home.
 */
public final class Tournament implements Match {
	public enum Phase { /** The land is being made. */ LAND, /** The round builds. */ BUILD, /** Everybody is inside, nobody can move. */ COUNTDOWN, PLAY, /** The winner is celebrated. */ END, OVER }
	private enum Role { ALIVE, HUNTER, OUT, GUEST }

	static final int COUNTDOWN = 10 * 20, CELEBRATION = 9 * 20;
	/** If the land is not there by then, something is wrong with it. */
	private static final int LONGEST_WAIT = 4 * 60 * 20;
	/** So long the others wait for somebody who has just died at home. */
	private static final int LONGEST_DEATH = 20 * 20;

	final Game game;
	final long fee, cost;
	/** Who has paid the cost. Until everybody is inside it only takes place with them; after that the money belongs to the winner. */
	private final UUID host;
	private final MinecraftServer server;
	private final boolean own;
	private final Land place;
	/** The same land, if it is played right where everybody is. */
	private final Here here;
	private final RandomSource random = RandomSource.create();
	/** Who said yes. Empty once they are inside. */
	private final Set<UUID> planned;
	private final Map<UUID, Role> inside = new LinkedHashMap<>();
	/** Everybody who went in to play, also those who have left. */
	private final Set<UUID> played = new LinkedHashSet<>();
	/** How many ticks those who have left were in the match. */
	private final Map<UUID, Integer> stayed = new HashMap<>();
	private final Map<UUID, Vec3> frozen = new HashMap<>();
	/** Whom the others are after. */
	private final Set<UUID> drawn;
	/** Where those who were drawn stood when they were told; they come back to there. */
	private final Map<UUID, Body.Spot> homes;
	/** Borders that only one player sees: where, and how far. */
	private final Map<UUID, Fence> fences = new HashMap<>();
	private record Fence(Vec3 middle, int radius) {}
	/** Where everybody was a tick ago. */
	private final Map<UUID, Vec3> before = new HashMap<>();
	private final Map<UUID, List<String>> boards = new HashMap<>();
	private List<String> board = List.of();
	private final Map<UUID, List<String>> shown = new HashMap<>();
	private final Map<UUID, Talk.Point> points = new HashMap<>();
	private Round round;
	private Phase phase = Phase.LAND;
	/** Ticks in this phase. */
	private int ticks, nobodyLeft, last;
	private boolean dirty;
	/** Set by the round, dealt with at the end of the tick, because the round may still be in the middle of something. */
	private List<UUID> winners;
	private String why;
	/** What was paid out, once it is decided; until then -1. */
	private long paid = -1;

	/** @param homes see {@link #homes} */
	Tournament(MinecraftServer server, Lobby lobby, Land place, Map<UUID, Body.Spot> homes) {
		this.server = server;
		game = lobby.game;
		fee = lobby.fee;
		cost = lobby.cost;
		host = lobby.starter;
		own = lobby.own;
		this.place = place;
		planned = new LinkedHashSet<>(lobby.in());
		drawn = new LinkedHashSet<>(lobby.drawn());
		this.homes = Map.copyOf(homes);
		here = place instanceof Here h ? h : null;
		last = game.minutes() * 60 * 20;
	}

	public Phase phase() { return phase; }
	Land place() { return place; }
	/** Whom the others are after, also before anybody is inside. */
	Set<UUID> hunted() { return drawn; }
	/** Played right where everybody is. */
	boolean here() { return here != null; }
	Collection<UUID> planned() { return planned; }
	/** Everybody who went in to play, also those who are out or have left. */
	Collection<UUID> players() { return played; }
	boolean has(UUID who) { return inside.containsKey(who); }
	boolean plays(UUID who) { Role r = inside.get(who); return r == Role.ALIVE || r == Role.HUNTER; }
	/** What there is to win if nobody else leaves too early, or what the winners have got. */
	public long prize() { return paid >= 0 ? paid : Records.pot(server) + bank(Prizes.FULL); }
	/** What the bank adds if whoever is still inside stays until this tick of the match. */
	private long bank(int until) { return Records.bank(server, game.id(), played.stream().map(u -> stayed.getOrDefault(u, until)).toList()); }
	/** What the side of their screen says. */
	public List<String> boardOf(ServerPlayer p) { return boards.getOrDefault(p.getUUID(), board); }
	boolean started() { return phase.ordinal() >= Phase.COUNTDOWN.ordinal(); }

	// ---- the way through a match

	void tick() {
		ticks++;
		try {
			switch (phase) {
				case LAND -> {
					if (place.ready()) { round = Objects.requireNonNull(game.start(this)); go(Phase.BUILD); }
					else if (ticks > LONGEST_WAIT) {
						Season.LOG.error("The land for the tournament {} is only at {}% after {} seconds", game.id(), place.percent(), ticks / 20);
						cancel("Making the land for it took too long. Try it again in a minute.");
					}
					else stops(planned);
				}
				case BUILD -> {
					if (stops(planned)) return;
					if (here != null && ticks < LONGEST_DEATH && waitsForSomebody()) place.ready();
					else if (round.prepare()) enter();
					else if (ticks > LONGEST_WAIT) throw new IllegalStateException("The round did not get ready");
				}
				case COUNTDOWN -> {
					hold();
					if (ticks >= COUNTDOWN - 60 && (COUNTDOWN - ticks) % 20 == 0 && ticks < COUNTDOWN) sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1);
					if (ticks >= COUNTDOWN) {
						frozen.clear();
						go(Phase.PLAY);
						sound(SoundEvents.PLAYER_LEVELUP, 1.4F);
						round.begin();
					}
				}
				case PLAY -> play();
				case END -> {
					if (ticks % 14 == 1 && ticks < CELEBRATION - 40) firework();
					if (ticks >= CELEBRATION) close();
				}
				case OVER -> {}
			}
		} catch (Exception e) {
			Season.LOG.error("The tournament {} had to be stopped", game.id(), e);
			cancel("Something went wrong with this game.");
		}
		if (phase != Phase.OVER) { guard(); tell(); }
	}

	/** Everybody is in it without having asked for it, so nobody is left behind only because they are just coming back to life. */
	private boolean waitsForSomebody() { return planned.stream().map(u -> Players.online(server, u)).anyMatch(p -> p != null && !p.isAlive()); }

	private void go(Phase next) { phase = next; ticks = 0; dirty = true; }

	private boolean tooFew(int n) {
		if (n >= game.minPlayers()) return false;
		cancel("There were not enough players.");
		return true;
	}

	/** The same as long as nobody plays yet, when the one who pays for it must be there, too. Not where everybody is in it and has waited five minutes for it. */
	private boolean stops(Collection<UUID> who) {
		if (cost == 0 || here != null || who.contains(host)) return tooFew(who.size());
		cancel(Players.name(server, host) + ", who started it, is not coming.");
		return true;
	}

	/** Everybody goes in within one tick: pockets, fees, one save of the whole world, then one after the other. */
	private void enter() {
		List<ServerPlayer> ready = new ArrayList<>();
		for (UUID who : planned) {
			ServerPlayer p = Players.online(server, who);
			if (p == null) continue;
			if (!Body.ready(p)) no(p, "You could not join, because you were dead or only watching.");
			else if (Arena.vault().holds(who)) no(p, "You could not join, because your things from the last tournament are not back yet.");
			else if (!Money.has(server, who, fee)) no(p, "You could not join, because you do not have the fee of " + Money.text(fee) + " any more.");
			else ready.add(p);
		}
		if (stops(ready.stream().map(ServerPlayer::getUUID).toList())) return;
		if (nobodyToHunt(ready.stream().map(ServerPlayer::getUUID).toList())) return;
		long began = System.nanoTime();
		for (ServerPlayer p : ready) Arena.pocket(p);
		for (ServerPlayer p : List.copyOf(ready)) if (!Records.pay(server, p.getUUID(), fee, game.title())) ready.remove(p);
		// What is kept and what the world looks like must be from the same moment. Otherwise a crash could bring back things that are also still lying in a chest.
		Arena.saveWorld(server);
		planned.clear();
		long saved = System.nanoTime();
		Map<UUID, Body.Spot> starts = here == null ? Map.of() : here.begin(ready);
		int n = 0;
		for (ServerPlayer p : ready) {
			UUID who = p.getUUID();
			Body.Spot start = starts.get(who);
			Vec3 at = start == null ? spot(n++, ready.size(), 0.5) : start.at();
			if (Arena.take(p, start == null ? null : homes.getOrDefault(who, Here.landing(p)), home -> start == null ? Body.dress(home, level(), at, Spots.inwards(at.x - middle().x, at.z - middle().z), own) : Body.dress(home, start))) {
				inside.put(who, Role.ALIVE);
				played.add(who);
				frozen.put(who, p.position());
			} else {
				Records.refund(server, who);
				no(p, "You could not join, because your things could not be kept safe. Nothing of yours was touched.");
			}
		}
		if (stops(inside.keySet()) || nobodyToHunt(inside.keySet())) return;
		go(Phase.COUNTDOWN);
		for (ServerPlayer p : alive()) round.enter(p);
		if (here == null) return;
		// They had five minutes to get ready, and their own game has counted down already.
		here.settled(starts.values());
		frozen.clear();
		go(Phase.PLAY);
		sound(SoundEvents.PLAYER_LEVELUP, 1.4F);
		round.begin();
		Season.LOG.info("{} players went over into the copy of the world: {} ms to save the real one, {} ms for the rest", ready.size(), (saved - began) / 1_000_000, (System.nanoTime() - saved) / 1_000_000);
	}

	/** The one they are all after could not come along. */
	private boolean nobodyToHunt(Collection<UUID> who) {
		if (drawn.isEmpty() || drawn.stream().anyMatch(who::contains)) return false;
		cancel("The one you would have hunted could not come.");
		return true;
	}

	private void no(ServerPlayer p, String text) { Notify.send(p, Arena.APP, game.title(), text); }

	private void play() {
		if (inside.values().stream().allMatch(r -> r == Role.GUEST)) nobodyWins("Everybody has left.");
		if (!decided()) round.tick();
		if (!decided() && ticks >= last) { round.timeUp(); if (!decided()) nobodyWins("Time is up."); }
		// A round that forgets to end does not go on without players.
		nobodyLeft = alive().isEmpty() ? nobodyLeft + 1 : 0;
		if (!decided() && nobodyLeft > 100) nobodyWins("Nobody is left.");
		if (decided()) finish();
	}

	private boolean decided() { return winners != null || why != null; }

	private void finish() {
		// The real land around everybody gets ready while the winner is celebrated.
		if (here != null) here.goingHome(inside.keySet().stream().map(u -> Arena.homeOf(server, u)).filter(Objects::nonNull).toList());
		fences.clear();
		if (winners == null || winners.isEmpty()) { cancelled(why == null ? "Nobody has won." : why); paid = 0; go(Phase.END); return; }
		long bank = bank(ticks), pot = Records.pot(server) + bank;
		paid = pot;
		if (bank > 0) Records.bankPays(server, game.id(), ticks);
		Records.emptyPot(server);
		List<Long> shares = Prizes.shares(pot, winners.size());
		Map<UUID, Long> won = new LinkedHashMap<>();
		for (int i = 0; i < winners.size(); i++) {
			won.put(winners.get(i), shares.get(i));
			Money.earn(server, winners.get(i), shares.get(i), Money.Source.PRIZE, "Prize: " + game.title());
		}
		Records.add(server, game, won, List.copyOf(played));
		String names = names(winners), prize = pot == 0 ? "" : winners.size() == 1 ? " and gets " + Money.text(pot) : ". Each of them gets " + Money.text(shares.getLast());
		String line = winners.size() == played.size() ? names + " win together" : names + (winners.size() == 1 ? " wins against " : " win against ") + names(played.stream().filter(u -> !winners.contains(u)).toList());
		News.publish(server, names + (winners.size() == 1 ? " wins " : " win ") + game.title(), line + prize + ".", game.icon());
		for (ServerPlayer p : everyone()) {
			boolean me = winners.contains(p.getUUID());
			title(p, me ? "You win!" : names + (winners.size() == 1 ? " wins" : " win"), pot == 0 ? game.title() : me ? "+" + Money.text(won.get(p.getUUID())) : "The prize was " + Money.text(pot));
			p.playSound(me ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.FIREWORK_ROCKET_LAUNCH, 1, 1);
		}
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) if (!has(p.getUUID())) Notify.send(p, Arena.APP, game.title(), line + ".");
		go(Phase.END);
	}

	private String names(Collection<UUID> who) {
		List<String> names = who.stream().map(w -> Players.name(server, w)).toList();
		return names.size() < 2 ? String.join("", names) : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
	}

	/** Stops it before it is decided. Everybody gets back what they have paid. */
	void cancel(String reason) {
		cancelled(reason);
		close();
	}
	private void cancelled(String reason) {
		Records.refundAll(server);
		// After it was decided there is nothing left to give back.
		boolean back = paid < 0;
		Set<UUID> all = new LinkedHashSet<>(planned);
		all.addAll(inside.keySet());
		all.addAll(played);
		for (UUID who : all) {
			ServerPlayer p = Players.online(server, who);
			if (p != null && !(cost > 0 && who.equals(host))) Notify.send(p, Arena.APP, game.title(), reason + (fee > 0 && back ? " Everybody has their " + Money.text(fee) + " back." : ""));
		}
		// Also if they have left: they want to know where their money is.
		if (cost > 0) Notify.send(server, host, Arena.APP, game.title(), reason + (back ? " You have your " + Money.text(cost) + " back" + (fee > 0 ? ", and everybody the fee." : ".") : ""));
		title(null, "It is over", reason);
	}

	/** Everybody home, the land is let go. */
	void close() {
		for (ServerPlayer p : everyone()) Arena.bringHome(p);
		inside.clear();
		planned.clear();
		place.close();
		phase = Phase.OVER;
	}

	/** By the button, by losing the connection, or because something else has taken them away. */
	void leave(ServerPlayer p) {
		UUID who = p.getUUID();
		if (planned.remove(who)) { dirty = true; return; }
		Role role = inside.remove(who);
		frozen.remove(who);
		before.remove(who);
		boards.remove(who);
		shown.remove(who);
		points.remove(who);
		fences.remove(who);
		Arena.bringHome(p);
		dirty = true;
		// Only the first time: they may come back to watch and leave again.
		if (phase == Phase.PLAY && played.contains(who)) stayed.putIfAbsent(who, ticks);
		if (role != Role.ALIVE && role != Role.HUNTER || phase != Phase.COUNTDOWN && phase != Phase.PLAY) return;
		if (phase == Phase.COUNTDOWN) { Records.refund(server, who); played.remove(who); }
		try { round.left(p); } catch (Exception e) {
			Season.LOG.error("The tournament {} had to be stopped", game.id(), e);
			cancel("Something went wrong with this game.");
			return;
		}
		if (phase == Phase.COUNTDOWN) tooFew(alive().size());
	}

	/** Why somebody from home cannot come to look now, or nothing. */
	String noWatching(ServerPlayer p) {
		if (phase.ordinal() < Phase.PLAY.ordinal()) return "It begins in a few seconds. Then you can watch.";
		if (phase != Phase.PLAY || decided()) return "It has just ended.";
		if (!Body.ready(p) || Arena.vault().holds(p.getUUID())) return "You cannot watch right now.";
		return "";
	}

	/** Somebody from home comes to look. False if their things could not be kept. */
	boolean watch(ServerPlayer p) {
		Arena.pocket(p);
		Arena.saveWorld(server);
		// The whole world is a big place, so they come out where somebody is.
		Vec3 at = (here == null || alive().isEmpty() ? middle() : alive().getFirst().position()).add(0, 6, 0);
		if (!Arena.take(p, null, home -> Body.dress(home, level(), at, 0, false))) return false;
		inside.put(p.getUUID(), Role.GUEST);
		p.setGameMode(GameType.SPECTATOR);
		dirty = true;
		return true;
	}

	/** Somebody who watches wants to look at somebody else. */
	void look(ServerPlayer p, UUID who) {
		Role r = inside.get(p.getUUID());
		ServerPlayer to = Players.online(server, who);
		if (r != Role.OUT && r != Role.GUEST || to == null || !plays(who)) return;
		Vec3 behind = to.position().subtract(to.getLookAngle().multiply(1, 0, 1).normalize().scale(4)).add(0, 2.5, 0);
		move(p, behind, to.getYRot(), 20);
	}

	// ---- what happens to people inside

	private boolean acts(ServerPlayer p) { return phase == Phase.PLAY && plays(p.getUUID()); }
	boolean mayAct(ServerPlayer p) { return acts(p); }
	boolean mayBreak(ServerPlayer p, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) { return acts(p) && ask(() -> round.mayBreak(p, pos, state)); }
	boolean mayPlace(ServerPlayer p, BlockPos pos) { return acts(p) && ask(() -> round.mayPlace(p, pos)); }
	boolean use(ServerPlayer p, BlockPos pos) { return acts(p) && ask(() -> round.use(p, pos)); }
	boolean mayHurt(DamageSource by, ServerPlayer p) {
		if (!acts(p)) return false;
		return !(by.getEntity() instanceof ServerPlayer a) || a == p || acts(a) && ask(() -> round.mayHurt(a, p));
	}

	/** Would have died. Nobody ever really dies in here, so nothing can get lost. */
	void died(ServerPlayer p, DamageSource by) {
		p.setHealth(p.getMaxHealth());
		p.getFoodData().setFoodLevel(20);
		p.getFoodData().setSaturation(5);
		p.removeAllEffects();
		p.clearFire();
		p.setTicksFrozen(0);
		p.setAirSupply(p.getMaxAirSupply());
		p.resetFallDistance();
		if (acts(p) && !decided()) run(() -> round.died(p, by));
		else back(p);
	}

	private interface Question { boolean ask(); }
	/** Asked while Minecraft is in the middle of something, so a mistake in the round only counts as no and stops the match a little later. */
	private boolean ask(Question q) {
		try { return q.ask(); } catch (Exception e) { Season.LOG.error("A mistake in the tournament {}", game.id(), e); if (!decided()) why = "Something went wrong with this game."; return false; }
	}
	private void run(Runnable r) { ask(() -> { r.run(); return true; }); }

	private Vec3 middle() { return Vec3.atBottomCenterOf(place.center()).add(0, 1, 0); }

	/** Nobody walks before it starts. Their own game holds them still too; this is for those whose game does not. */
	private void hold() {
		for (ServerPlayer p : alive()) {
			Vec3 at = frozen.get(p.getUUID());
			if (at != null && p.position().subtract(at).horizontalDistanceSqr() > 0.2) move(p, at, p.getYRot(), p.getXRot());
		}
	}

	private void guard() {
		if (!started()) return;
		for (ServerPlayer p : everyone()) {
			if (p.level() != level()) { leave(p); continue; }
			boolean plays = plays(p.getUUID());
			// Falling out of the world takes long and is no fun to watch.
			if (plays && p.getY() < level().getMinY() - 12) { died(p, level().damageSources().fellOutOfWorld()); continue; }
			WorldBorder b = level().getWorldBorder();
			double far = Math.max(Math.abs(p.getX() - b.getCenterX()), Math.abs(p.getZ() - b.getCenterZ()));
			// Nobody jumps over the border with a pearl or a fruit. Whom it overtakes while they walk is only hurt by it, as at home.
			Vec3 was = before.put(p.getUUID(), p.position());
			if (plays && was != null && Spots.jumped(was.x, was.z, p.getX(), p.getZ(), b.getMinX(), b.getMinZ(), b.getMaxX(), b.getMaxZ())) { back(p); before.put(p.getUUID(), p.position()); continue; }
			fence(p);
			if (plays ? far > radius() + 6 : far > radius() + 40 || p.getY() < level().getMinY() - 12 || p.getY() > level().getMaxY() + 60) back(p);
		}
	}
	/** Whoever has a border of their own sees Minecraft's wall, which stops them. Getting over it in another way hurts, as it does everywhere. */
	private void fence(ServerPlayer p) {
		Fence f = fences.get(p.getUUID());
		if (f == null || phase != Phase.PLAY || ticks % 20 != 0) return;
		double over = Math.max(Math.abs(p.getX() - f.middle.x), Math.abs(p.getZ() - f.middle.z)) - f.radius;
		if (over <= 1) return;
		title(p, "Go back", "You must stay behind the wall");
		if (over > 5) p.hurtServer(level(), level().damageSources().outOfBorder(), (float) Math.max(1, Math.floor((over - 5) * 0.2)));
	}
	@Override public void fence(ServerPlayer p, Vec3 middle, int radius) {
		if (!has(p.getUUID())) return;
		WorldBorder b = level().getWorldBorder();
		if (middle == null) { if (fences.remove(p.getUUID()) == null) return; }
		else {
			fences.put(p.getUUID(), new Fence(middle, radius));
			b = new WorldBorder();
			b.setCenter(middle.x, middle.z);
			b.setSize(radius * 2);
			b.setWarningBlocks(16);
		}
		p.connection.send(new ClientboundInitializeBorderPacket(b));
	}

	/** To a place inside, near where they are. */
	private void back(ServerPlayer p) {
		double r = Math.max(2, level().getWorldBorder().getSize() / 2 - 3);
		double x = Mth.clamp(p.getX(), middle().x - r, middle().x + r), z = Mth.clamp(p.getZ(), middle().z - r, middle().z + r);
		if (plays(p.getUUID())) { place(p, Vec3.atBottomCenterOf(Fields.stand(level(), Mth.floor(x), Mth.floor(z), 6)).add(0, 1, 0), p.getYRot()); return; }
		move(p, new Vec3(x, Mth.clamp(p.getY(), middle().y + 6, middle().y + 60), z), p.getYRot(), p.getXRot());
	}

	private void move(ServerPlayer p, Vec3 at, float yaw, float pitch) {
		p.teleport(new TeleportTransition(level(), at, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
		p.resetFallDistance();
	}

	private void firework() {
		for (ServerPlayer p : winners == null ? List.<ServerPlayer>of() : everyone()) if (winners.contains(p.getUUID())) {
			int[] gold = { 0xE8C35A, 0xFFF1C4 }, other = { new int[] { 0xC8423B, 0x4F8FD0, 0x5FA84A, 0xB56BD0 }[random.nextInt(4)] };
			ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
			rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(random.nextBoolean() ? FireworkExplosion.Shape.LARGE_BALL : FireworkExplosion.Shape.STAR, IntList.of(random.nextBoolean() ? gold : other), IntList.of(gold), true, true))));
			level().addFreshEntity(new FireworkRocketEntity(level(), p.getX() + random.nextGaussian() * 3, p.getY() + 1, p.getZ() + random.nextGaussian() * 3, rocket));
		}
	}

	private void sound(SoundEvent sound, float pitch) { for (ServerPlayer p : everyone()) p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundEntityPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS, p, 0.8F, pitch, random.nextLong())); }

	/** Sends everybody what their screen shows. */
	private void tell() {
		if (!started()) return;
		if (dirty || server.getTickCount() % 20 == 0) {
			dirty = false;
			List<UUID> alive = alive().stream().map(ServerPlayer::getUUID).toList();
			for (ServerPlayer p : everyone()) Net.send(p, new Talk.Inside(switch (inside.get(p.getUUID())) { case ALIVE -> Talk.Role.PLAYS; case HUNTER -> Talk.Role.HUNTS; default -> Talk.Role.WATCHES; },
				game.title(), phase == Phase.COUNTDOWN ? COUNTDOWN - ticks : 0, phase == Phase.PLAY ? timeLeft() : 0, phase == Phase.END, alive));
		}
		for (ServerPlayer p : everyone()) {
			List<String> lines = boardOf(p);
			if (!lines.equals(shown.put(p.getUUID(), lines))) Net.send(p, new Talk.Board(lines));
		}
	}

	// ---- what the round can do

	@Override public MinecraftServer server() { return server; }
	@Override public ServerLevel level() { return place.level(); }
	@Override public BlockPos center() { return place.center(); }
	@Override public int radius() { return place.radius(); }
	@Override public int time() { return phase == Phase.PLAY || phase == Phase.END ? ticks : 0; }
	@Override public int timeLeft() { return phase == Phase.PLAY ? Math.max(0, last - ticks) : started() ? 0 : last; }
	@Override public RandomSource random() { return random; }
	@Override public boolean ownItems() { return own; }
	@Override public Set<UUID> drawn() { return drawn.stream().filter(this::plays).collect(Collectors.toCollection(LinkedHashSet::new)); }
	@Override public void lasts(int ticks) { last = Math.min(ticks, game.minutes() * 60 * 20); dirty = true; }

	private List<ServerPlayer> online(Collection<UUID> who) { return who.stream().map(u -> Players.online(server, u)).filter(Objects::nonNull).collect(Collectors.toCollection(ArrayList::new)); }
	/** Before anybody is inside: those who will be. */
	@Override public List<ServerPlayer> alive() { return started() || !inside.isEmpty() ? online(inside.entrySet().stream().filter(e -> e.getValue() == Role.ALIVE).map(Map.Entry::getKey).toList()) : online(planned); }
	@Override public List<ServerPlayer> everyone() { return started() || !inside.isEmpty() ? online(List.copyOf(inside.keySet())) : online(planned); }

	@Override public void out(ServerPlayer p) {
		Role r = inside.get(p.getUUID());
		if (r != Role.ALIVE && r != Role.HUNTER) return;
		inside.put(p.getUUID(), Role.OUT);
		fence(p, null, 0);
		frozen.remove(p.getUUID());
		p.closeContainer();
		p.getInventory().clearContent();
		p.setGameMode(GameType.SPECTATOR);
		point(p, null, "");
		if (p.getY() < level().getMinY() + 1) back(p);
		dirty = true;
	}

	@Override public void playOn(ServerPlayer p) {
		if (!inside.containsKey(p.getUUID()) || inside.get(p.getUUID()) == Role.GUEST) return;
		inside.put(p.getUUID(), Role.HUNTER);
		if (p.gameMode() != GameType.SURVIVAL) {
			p.setGameMode(GameType.SURVIVAL);
			// They were flying around or inside a wall.
			place(p, Vec3.atBottomCenterOf(Fields.stand(level(), p.getBlockX(), p.getBlockZ(), 6)).add(0, 1, 0), p.getYRot());
		}
		dirty = true;
	}

	@Override public void win(Collection<UUID> who) {
		if (decided()) return;
		List<UUID> real = new HashSet<>(who).stream().filter(played::contains).toList();
		if (real.isEmpty()) why = "Nobody has won."; else winners = real;
	}
	@Override public void nobodyWins(String why) { if (!decided()) this.why = why; }

	@Override public void place(ServerPlayer p, Vec3 at, float yaw) {
		if (!inside.containsKey(p.getUUID()) || p.level() != level()) return;
		// Never inside a wall; a little higher is better than suffocating.
		for (int up = 0; up < 40 && !level().noBlockCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(at).deflate(1e-3)); up++) at = up == 0 ? new Vec3(at.x, Math.floor(at.y) + 1, at.z) : at.add(0, 1, 0);
		move(p, at, yaw, 0);
		if (frozen.containsKey(p.getUUID()) || phase == Phase.BUILD) frozen.put(p.getUUID(), at);
	}

	@Override public BlockPos ground(int x, int z) {
		BlockPos g = Fields.ground(level(), x, z);
		return g.getY() < level().getMinY() ? new BlockPos(x, place.center().getY() - 1, z) : g;
	}
	@Override public Vec3 spot(int n, int of, double share) {
		double[] at = Spots.ring(n, of, radius() * share);
		int x = Mth.floor(place.center().getX() + 0.5 + at[0]), z = Mth.floor(place.center().getZ() + 0.5 + at[1]);
		// In a town the highest ground is often a roof, and nobody wants to start on one.
		BlockPos g = switch (place.field()) { case VOID -> ground(x, z); case WILD -> Fields.stand(level(), x, z, 8); case SPAWN_COPY, HERE -> Fields.near(level(), new BlockPos(x, place.center().getY() + 1, z), 8); };
		if (g.getY() < level().getMinY()) g = ground(x, z);
		return Vec3.atBottomCenterOf(g).add(0, 1, 0);
	}

	@Override public Vec3 near(Vec3 at, int least, int most) {
		for (int i = 0; i < 60; i++) {
			double a = random.nextDouble() * 2 * Math.PI, r = least + random.nextDouble() * (most - least);
			BlockPos g = Here.safe(level(), Mth.floor(at.x + Math.cos(a) * r), Mth.floor(at.z + Math.sin(a) * r), 3);
			if (g != null) return Vec3.atBottomCenterOf(g).add(0, 1, 0);
		}
		return at;
	}

	@Override public void give(ServerPlayer p, ItemStack stack) {
		if (!has(p.getUUID()) || stack.isEmpty()) return;
		ItemStack s = stack.copy();
		if (!p.getInventory().add(s) || !s.isEmpty()) if (!s.isEmpty()) p.drop(s, false);
	}
	@Override public void clearItems(ServerPlayer p) {
		if (!has(p.getUUID())) return;
		p.closeContainer();
		p.getInventory().clearContent();
	}
	@Override public void dropItems(ServerPlayer p) {
		if (!has(p.getUUID())) return;
		p.closeContainer();
		p.getInventory().dropAll();
	}

	@Override public void border(double radius, int ticks) {
		WorldBorder b = level().getWorldBorder();
		double to = Math.max(1, radius * 2);
		if (here != null && ticks <= 0) {
			here.radius((int) Math.ceil(radius));
			b.setCenter(place.center().getX() + 0.5, place.center().getZ() + 0.5);
			b.setDamagePerBlock(0.4);
			b.setSafeZone(1);
			b.setWarningBlocks(6);
		}
		if (ticks <= 0) b.setSize(to); else b.lerpSizeBetween(b.getSize(), to, ticks, level().getGameTime());
	}

	@Override public void title(ServerPlayer p, String title, String below) {
		for (ServerPlayer o : p == null ? everyone() : List.of(p)) if (has(o.getUUID())) Net.send(o, new Talk.Title(title, below == null ? "" : below));
	}
	@Override public void board(List<String> lines) { board = eight(lines); }
	@Override public void board(ServerPlayer p, List<String> lines) { if (lines == null) boards.remove(p.getUUID()); else boards.put(p.getUUID(), eight(lines)); }
	private static List<String> eight(List<String> lines) { return List.copyOf(lines.subList(0, Math.min(8, lines.size()))); }

	@Override public void point(ServerPlayer p, Vec3 at, String label) {
		Talk.Point now = at == null ? Talk.Point.NONE : new Talk.Point(true, at, label == null ? "" : label), old = points.getOrDefault(p.getUUID(), Talk.Point.NONE);
		// Half a block more or less cannot be seen on a needle.
		if (old.on() == now.on() && old.label().equals(now.label()) && old.at().distanceToSqr(now.at()) < 0.25) return;
		points.put(p.getUUID(), now);
		if (has(p.getUUID())) Net.send(p, now);
	}
}
