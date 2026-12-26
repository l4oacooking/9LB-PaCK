package dev.season.concerts;

import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.MoneyBags;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import dev.season.concerts.Tour.Book;
import dev.season.concerts.Tour.Place;
import dev.season.concerts.Tour.Sold;
import dev.season.concerts.Tour.State;
import dev.season.concerts.Tour.Stop;
import dev.season.concerts.Tour.Trip;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Tours, tickets and the way to the stage and home. The server's side; what counts is decided in {@link Tour}. */
public final class Tours {
	public static final Store<Book> BOOK = new Store<>("concerts", Book.CODEC, () -> Book.EMPTY);
	/** How close the host has to be to the stage for the show to begin. */
	private static final double ON_STAGE = 48;
	/** Nobody can escape from a fight to a concert. */
	private static final int FIGHT = 200;
	private static final int SOON = 1, DOORS = 2;

	private static final Map<UUID, Integer> FOUGHT = new HashMap<>();

	private Tours() {}

	static void init() {
		Apps.onOpen("concerts", Tours::show);
		Players.onJoin(p -> {
			MinecraftServer server = p.level().getServer();
			// Nobody loses the way home because they were offline when it closed.
			trip(server, p.getUUID(), t -> t.resume(Clock.now(server)));
			show(p);
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (!(source.getEntity() instanceof LivingEntity by) || by == victim) return;
			for (LivingEntity e : List.of(victim, by)) if (e instanceof ServerPlayer p) FOUGHT.put(p.getUUID(), p.level().getServer().getTickCount());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> FOUGHT.clear());
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) tick(server);
			// The players' games count for themselves in between.
			if (server.getTickCount() % 600 == 0 && BOOK.get(server).nextStop(0, 0).isPresent()) showAll(server);
		});
	}

	private static void trip(MinecraftServer server, UUID who, UnaryOperator<Trip> how) {
		Trip t = BOOK.get(server).trips().get(who), next = t == null ? null : how.apply(t);
		if (t != next) BOOK.set(server, BOOK.get(server).trip(who, next));
	}

	// ---- what the players see ----

	static void say(ServerPlayer p, String text, boolean bad) { Net.send(p, new Msg.Said(text, bad)); }
	static void showAll(MinecraftServer server) { for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) show(p); }

	static void show(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Book book = BOOK.get(server);
		UUID me = p.getUUID();
		Set<Long> pockets = pockets(p);
		long now = Clock.now(server);
		List<Msg.TourView> tours = new ArrayList<>();
		for (Tour t : book.tours()) {
			boolean host = t.host().equals(me);
			if (t.stops().isEmpty() && !host) continue;
			List<Msg.StopView> stops = new ArrayList<>();
			for (Stop s : t.stops()) if (host || !s.past(now, Tour.KEPT))
				stops.add(new Msg.StopView(s.id(), s.name(), where(s.place()), s.at(), s.begun(), s.length(), s.price(), s.state(), s.sold().size(), mine(s, me, pockets), been(s, me), host ? s.income() : 0));
			if (host || !stops.isEmpty()) tours.add(new Msg.TourView(t.id(), t.host(), Players.name(server, t.host()), t.name(), t.design(), host ? t.here().map(Tours::where).orElse("") : "", t.active(), stops));
		}
		Trip trip = book.trips().get(me);
		Net.send(p, new Msg.State(now, tours, trip == null ? 0 : trip.stop(), trip == null ? "" : trip.stage(), trip == null ? 0 : trip.until(), Trucks.views(p)));
	}
	/** The numbers of all tickets somebody carries. */
	private static Set<Long> pockets(ServerPlayer p) {
		Set<Long> all = new HashSet<>();
		for (ItemStack s : p.getInventory()) if (s.get(Concerts.TICKET_INFO) instanceof TicketItem.Info i && !s.has(Concerts.TORN)) all.add((long) i.stop() << 32 | i.number());
		return all;
	}
	/** Tickets somebody can still use: their own and those in their pockets. */
	private static int mine(Stop s, UUID who, Set<Long> pockets) { return (int) s.sold().stream().filter(k -> !k.used() && (k.holder().equals(who) || pockets.contains((long) s.id() << 32 | k.number()))).count(); }
	private static boolean been(Stop s, UUID who) { return s.sold().stream().anyMatch(k -> k.used() && k.holder().equals(who)); }

	/** "120, -40" and, outside of the overworld, which world. */
	static String where(Place p) {
		String world = p.level() == Level.OVERWORLD ? "" : p.level() == Level.NETHER ? " in the Nether" : p.level() == Level.END ? " in the End" : " in " + p.level().identifier().getPath().replace('_', ' ');
		return (int) Math.floor(p.x()) + ", " + (int) Math.floor(p.z()) + world;
	}

	// ---- what players do ----

	static void act(Msg.Act m, ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		String no = switch (m.what()) {
			case NAME -> name(server, p, m.text(), (int) Math.clamp(m.number(), 0, Tour.DESIGNS - 1));
			case HERE -> here(server, p);
			case DROP -> drop(server, p);
			case CANCEL -> cancel(server, p, m.stop());
			case END -> end(server, p, m.stop());
			case GO -> go(server, p, m.stop());
			case HOME -> home(server, p);
		};
		if (no != null) say(p, no, true);
		show(p);
	}

	public static String name(MinecraftServer server, ServerPlayer p, String text, int design) {
		String name = Tour.tidy(text);
		if (name.isEmpty()) return "Your tour needs a name.";
		Book book = BOOK.get(server);
		Tour mine = book.tourOf(p.getUUID()).orElse(null);
		Tour next = mine == null ? Tour.fresh(book.next(), p.getUUID(), name, design) : mine.named(name, design);
		BOOK.set(server, book.with(next));
		showAll(server);
		return null;
	}

	/** Ends a tour before all its stops are played, or throws an empty one away. */
	public static String drop(MinecraftServer server, ServerPlayer p) {
		Tour t = BOOK.get(server).tourOf(p.getUUID()).orElse(null);
		if (t == null) return "You have no tour.";
		if (t.ahead()) return "People have tickets for it. Play or cancel its concerts first.";
		BOOK.set(server, t.stops().isEmpty() ? BOOK.get(server).without(t.id()) : BOOK.get(server).with(t.finish()));
		showAll(server);
		return null;
	}

	/** Marks where the host stands. Their game does not send the place, so it cannot be one they have never been to. */
	public static String here(MinecraftServer server, ServerPlayer p) {
		Tour t = BOOK.get(server).tourOf(p.getUUID()).orElse(null);
		if (t == null) return "Give your tour a name first.";
		if (!real(p)) return "Only in the real world.";
		if (!p.onGround()) return "Stand on the ground, where your guests should arrive.";
		UUID home = Homes.ownerAt(p.level(), p.blockPosition()).orElse(null);
		if (home != null && !home.equals(p.getUUID())) return "This is " + Players.name(server, home) + "'s home. Guests would come in without knocking.";
		BOOK.set(server, BOOK.get(server).with(t.here(at(p))));
		return null;
	}

	static void announce(Msg.Announce m, ServerPlayer p) {
		String no = announce(p.level().getServer(), p, m.name(), m.in(), m.length(), m.price());
		say(p, no == null ? "Announced. Everybody can buy tickets now." : no, no != null);
		show(p);
	}
	public static String announce(MinecraftServer server, ServerPlayer p, String text, long in, long length, long price) {
		Book book = BOOK.get(server);
		Tour t = book.tourOf(p.getUUID()).orElse(null);
		if (t == null) return "Give your tour a name first.";
		if (t.free() <= 0) return "A tour has up to " + Tour.STOPS + " stops, so others get their turn. Play this one, then plan the next.";
		if (t.here().isEmpty()) return "Go to the stage and press \"Here\" first.";
		if (in < 0 || in > Times.MOST_DAYS * Times.DAY) return "At most " + Times.MOST_DAYS + " days from now, or nobody remembers.";
		if (length < Tour.SHORTEST || length > Tour.LONGEST) return "A show runs 5 to 120 minutes, or \"Home\" would be a free way back all evening.";
		if (price < 0 || price > Tour.MOST_PRICE) return "A ticket costs at most " + Money.text(Tour.MOST_PRICE) + ", in case of a typing error.";
		long pause = book.pause(p.getUUID(), Clock.now(server));
		if (pause > 0) return "You have just called off or ended two concerts. Wait " + Times.until(pause) + ", so not everybody's phone rings all the time.";
		long at = Clock.now(server) + in;
		for (Stop s : t.stops()) if (s.clashes(at, length)) return "You play \"" + s.name() + "\" at that time.";
		String name = Tour.tidy(text);
		Stop stop = Stop.planned(book.next(), name.isEmpty() ? "Stop " + (t.stops().size() + 1) : name, t.here().get(), at, length, price);
		BOOK.set(server, book.used(stop.id()).with(t.with(stop).here(null)));
		String host = Players.name(server, p.getUUID());
		Notify.all(server, "concerts", t.name() + ": " + stop.name(), host + " plays " + (in < Times.SECOND ? "now" : "in " + Times.until(in)) + ". Tickets " + (price == 0 ? "are free." : "cost " + Money.text(price) + "."));
		showAll(server);
		return null;
	}

	static void buy(Msg.Buy m, ServerPlayer p) {
		String no = buy(p.level().getServer(), p, m.stop(), m.seen(), m.had());
		say(p, no == null ? "Here is your ticket. Have fun!" : no, no != null);
		show(p);
	}
	/** @param seen the price they have read @param had how many tickets their game showed, so that a double click buys one */
	public static String buy(MinecraftServer server, ServerPlayer p, int id, long seen, int had) {
		Book book = BOOK.get(server);
		Tour t = book.tourWith(id).orElse(null);
		Stop s = t == null ? null : t.stop(id).orElse(null);
		if (s == null || !s.open()) return "This concert is over.";
		if (!real(p)) return "Not right now.";
		if (t.host().equals(p.getUUID())) return "You are on stage yourself.";
		if (s.price() > seen) return "The price is " + Money.text(s.price()) + ". Click again if that is fine.";
		int have = mine(s, p.getUUID(), pockets(p));
		if (have > had) return "You have " + (have == 1 ? "a ticket" : have + " tickets") + " now. Click again for one more.";
		if (s.price() == 0 && s.boughtBy(p.getUUID()) > 0) return "Free tickets: everybody takes their own.";
		if (s.boughtBy(p.getUUID()) >= Math.max(2, Players.all(server).size())) return "You have bought one for everybody who plays here.";
		if (!Money.spend(server, p.getUUID(), s.price(), "Concert ticket: " + s.name())) return "A ticket costs " + Money.text(s.price()) + ". You have " + Money.text(Money.balance(server, p.getUUID())) + ".";
		s = s.sell(p.getUUID(), s.price());
		BOOK.set(server, book.with(s));
		// Before the show the money waits here, so it can go back.
		if (s.state() == State.ON) Money.earn(server, t.host(), s.price(), Money.Source.SHOP, "Ticket sold: " + s.name());
		ItemStack ticket = new ItemStack(Concerts.TICKET);
		ticket.set(Concerts.TICKET_INFO, new TicketItem.Info(s.id(), s.sold().size(), t.name(), s.name(), Players.name(server, t.host()), t.design(), s.price()));
		Give.to(p, ticket);
		p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.PLAYERS, .7f, 1.3f);
		showAll(server);
		return null;
	}

	public static String cancel(MinecraftServer server, ServerPlayer p, int id) {
		Tour t = BOOK.get(server).tourWith(id).orElse(null);
		if (t == null || !t.host().equals(p.getUUID())) return "That is not your concert.";
		if (t.stop(id).orElseThrow().state() != State.PLANNED) return "The show has begun already.";
		cancel(server, t, id, Players.name(server, t.host()) + " has cancelled it.");
		return null;
	}

	/** Everybody gets back exactly what they paid. The state is changed first, so it can only happen once. */
	private static void cancel(MinecraftServer server, Tour t, int id, String why) {
		Stop s = t.stop(id).orElseThrow();
		Map<UUID, Long> back = s.refunds();
		BOOK.set(server, BOOK.get(server).with(s.cancel(Clock.now(server))));
		Set<UUID> told = new HashSet<>();
		s.sold().forEach(k -> { told.add(k.payer()); told.add(k.holder()); });
		back.forEach((who, amount) -> Money.earn(server, who, amount, Money.Source.REFUND, "Concert cancelled: " + s.name()));
		told.forEach(who -> Notify.send(server, who, "concerts", "Cancelled: " + s.name(), why + (back.containsKey(who) ? " You got " + Money.text(back.get(who)) + " back." : "")));
		closeTrips(server, id);
		showAll(server);
	}

	public static String end(MinecraftServer server, ServerPlayer p, int id) {
		Tour t = BOOK.get(server).tourWith(id).orElse(null);
		if (t == null || !t.host().equals(p.getUUID())) return "That is not your concert.";
		if (t.stop(id).orElseThrow().state() != State.ON) return "It has not begun.";
		if (t.stop(id).orElseThrow().tooShort(Clock.now(server))) return "Your guests have paid, so play for at least " + Times.real(Tour.SHORTEST) + ".";
		finish(server, t, id);
		return null;
	}

	private static void finish(MinecraftServer server, Tour t, int id) {
		Stop s = t.stop(id).orElseThrow();
		BOOK.set(server, BOOK.get(server).with(s.end(Clock.now(server))));
		int guests = (int) s.sold().stream().filter(Sold::used).count();
		Notify.send(server, t.host(), "concerts", "The show is over", guests + (guests == 1 ? " guest" : " guests") + ", " + Money.text(s.income()) + " for tickets.");
		closeTrips(server, id);
		showAll(server);
	}

	/** The show is over: "Home" ends soon, and its guests hear about it. */
	private static void closeTrips(MinecraftServer server, int stop) {
		for (Map.Entry<UUID, Trip> e : BOOK.get(server).trips().entrySet()) {
			Trip t = e.getValue();
			if (t.stop() != stop || !t.showIsOn()) continue;
			BOOK.set(server, BOOK.get(server).trip(e.getKey(), t.close(Clock.now(server), here(Players.online(server, e.getKey())))));
			Notify.send(server, e.getKey(), "concerts", "The concert is over", "\"Home\" works for " + Times.real(Tour.HOME) + " more.");
		}
	}

	// ---- the way there and back ----

	/** Whether the time for "Home" runs: not while they are offline or in a tournament, where it does not work. */
	private static boolean here(ServerPlayer p) { return p != null && !Away.is(p); }
	private static boolean real(ServerPlayer p) { return p.isAlive() && !p.isSpectator() && !Away.is(p) && !p.level().dimension().identifier().getNamespace().equals(Season.ID); }
	static Place at(ServerPlayer p) { return new Place(p.level().dimension(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()); }

	/** Why somebody cannot travel now, or null. */
	private static String stuck(MinecraftServer server, ServerPlayer p) {
		if (!real(p)) return "Only in the real world.";
		Integer fight = FOUGHT.get(p.getUUID());
		if (fight != null && server.getTickCount() - fight < FIGHT) return "Not in the middle of a fight. Wait 10 seconds.";
		if (MoneyBags.carries(p)) return "Not with a money bag. Carry it to a bank counter first.";
		if (!p.onGround() && !p.isInWater() && !p.isPassenger() && !p.onClimbable()) return "Stand on the ground first.";
		return null;
	}

	public static String go(MinecraftServer server, ServerPlayer p, int id) {
		Book book = BOOK.get(server);
		Stop s = book.stop(id).orElse(null);
		if (s == null || !s.open()) return "This concert is over.";
		if (!s.doors(Clock.now(server))) return "The doors open in " + Times.until(s.at() - Clock.now(server)) + ".";
		String stuck = stuck(server, p);
		if (stuck != null) return stuck;
		Trip old = book.trips().get(p.getUUID());
		if (old != null && old.stop() == id) return "You are there already. \"Home\" brings you back.";
		// A ticket in the pocket counts first, then one that was lost, then the one already torn for this concert.
		ItemStack paper = ItemStack.EMPTY;
		int number = 0;
		for (ItemStack i : p.getInventory()) if (number == 0 && i.get(Concerts.TICKET_INFO) instanceof TicketItem.Info t && t.stop() == id && s.ticket(t.number()).filter(k -> !k.used()).isPresent()) { paper = i; number = t.number(); }
		if (been(s, p.getUUID())) { number = 0; paper = ItemStack.EMPTY; }
		else if (number == 0) number = s.ticketOf(p.getUUID()).map(Sold::number).orElse(-1);
		if (number < 0) return "You need a ticket for this concert.";
		ServerLevel level = server.getLevel(s.place().level());
		Place to = level == null ? null : Spots.near(level, s.place(), p);
		if (to == null) return "There is no room to stand at the stage. Tell the host.";
		Place from = old != null ? old.home() : at(p);
		if (!travel(p, level, to)) return "That did not work. Your ticket is still good.";
		Stop now = number > 0 ? s.use(number, p.getUUID()) : s;
		BOOK.set(server, BOOK.get(server).with(now).trip(p.getUUID(), new Trip(id, s.name(), from, Long.MAX_VALUE)));
		if (!paper.isEmpty()) paper.set(Concerts.TORN, TicketItem.USED);
		Notify.send(p, "concerts", "Welcome to " + s.name(), "\"Home\" in this app brings you back to where you were.");
		showAll(server);
		return null;
	}

	public static String home(MinecraftServer server, ServerPlayer p) {
		Trip t = BOOK.get(server).trips().get(p.getUUID());
		if (t == null) return "You are not at a concert.";
		if (t.ended(Clock.now(server))) return "The concert is over for too long.";
		String stuck = stuck(server, p);
		if (stuck != null) return stuck;
		ServerLevel level = server.getLevel(t.home().level());
		Place to = level == null ? null : Spots.near(level, t.home(), p);
		if (to == null) {
			// Their place is walled in or gone: then where they would wake up after dying.
			var respawn = server.overworld().getRespawnData();
			level = server.getLevel(respawn.dimension());
			if (level == null) level = server.overworld();
			BlockPos spawn = respawn.pos();
			to = Spots.near(level, new Place(level.dimension(), spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, 0, 0), p);
			if (to == null) return "There is no room where you came from.";
		}
		if (!travel(p, level, to)) return "That did not work. Try again.";
		BOOK.set(server, BOOK.get(server).trip(p.getUUID(), null));
		return null;
	}

	private static boolean travel(ServerPlayer p, ServerLevel level, Place to) {
		p.level().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + .8, p.getZ(), 14, .3, .6, .3, .02);
		if (p.isSleeping()) p.stopSleepInBed(true, true);
		p.stopRiding();
		p.resetFallDistance();
		if (!p.teleportTo(level, to.x(), to.y(), to.z(), Set.of(), to.yaw(), to.pitch(), true)) return false;
		level.playSound(null, p.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, .8f, .8f);
		return true;
	}

	/** Somebody carries this ticket. Whoever has the paper has the right to go. Returns why it is torn, or 0. */
	public static int carried(MinecraftServer server, ServerPlayer p, TicketItem.Info info) {
		Stop s = BOOK.get(server).stop(info.stop()).orElse(null);
		if (s == null || s.state() == State.OVER) return s != null && s.ticket(info.number()).filter(Sold::used).isPresent() ? TicketItem.USED : TicketItem.OVER;
		if (s.state() == State.CANCELLED) return TicketItem.CANCELLED;
		Sold k = s.ticket(info.number()).orElse(null);
		if (k == null) return TicketItem.OVER;
		if (k.used()) return TicketItem.USED;
		if (!k.holder().equals(p.getUUID())) { BOOK.set(server, BOOK.get(server).with(s.handOver(info.number(), p.getUUID()))); showAll(server); }
		return 0;
	}

	// ---- time ----

	public static void tick(MinecraftServer server) {
		long now = Clock.now(server);
		for (Tour t : BOOK.get(server).tours()) for (Stop s : t.stops()) if (s.open()) step(server, s.id(), now);
		for (UUID who : BOOK.get(server).trips().keySet()) {
			ServerPlayer p = Players.online(server, who);
			// Looked at here and not when they leave, because Fabric tells about that on the network's thread, too.
			trip(server, who, t -> !here(p) ? t.pause(now) : t.resume(now).ended(now) ? null : t.resume(now));
			if (p != null && !BOOK.get(server).trips().containsKey(who)) show(p);
		}
		boolean gone = false;
		for (Tour t : BOOK.get(server).tours()) {
			Tour left = t.tidied(now);
			if (left == t) continue;
			BOOK.set(server, left == null ? BOOK.get(server).without(t.id()) : BOOK.get(server).with(left));
			gone = true;
		}
		if (gone) showAll(server);
	}

	/** What time does to one concert: reminders, doors, the beginning with the money, the end, or a refund for a host who did not come. */
	public static void step(MinecraftServer server, int id, long now) {
		Tour t = BOOK.get(server).tourWith(id).orElseThrow();
		Stop s = t.stop(id).orElseThrow();
		if (s.finished(now)) { finish(server, t, id); return; }
		if (s.state() != State.PLANNED) return;
		if (!s.told(SOON) && now >= s.at() - 5 * Times.MINUTE) {
			BOOK.set(server, BOOK.get(server).with(s.tell(SOON)));
			// Not for a concert that was announced to start right away.
			if (now < s.at() - Times.MINUTE) {
				guests(s).forEach(g -> Notify.send(server, g, "concerts", s.name() + " in " + Times.until(s.at() - now), t.name() + " by " + Players.name(server, t.host())));
				Notify.send(server, t.host(), "concerts", "You are on in " + Times.until(s.at() - now), s.name() + " at " + where(s.place()) + ". " + sold(s) + ".");
			}
			return;
		}
		if (now < s.at()) return;
		if (!s.told(DOORS)) {
			BOOK.set(server, BOOK.get(server).with(s.tell(DOORS)));
			guests(s).forEach(g -> Notify.send(server, g, "concerts", "Doors open: " + s.name(), "Press \"Go\" and you are there."));
			if (!onStage(server, t, s)) Notify.send(server, t.host(), "concerts", "Everybody waits for you!", "Come to " + where(s.place()) + " within 10 minutes, or the tickets are paid back.");
			showAll(server);
			return;
		}
		if (onStage(server, t, s)) {
			BOOK.set(server, BOOK.get(server).with(s.begin(now)));
			long got = Money.earn(server, t.host(), s.income(), Money.Source.SHOP, "Concert: " + s.name());
			Notify.send(server, t.host(), "concerts", "The show is on!", sold(s) + (s.income() > 0 ? ", " + Money.text(got) + " are yours" + (got < s.income() ? ", the rest went to your loan." : ".") : "."));
			News.publish(server, Players.name(server, t.host()) + " is on stage", "\"" + t.name() + "\" plays " + s.name() + " right now. " + (s.price() == 0 ? "Entry is free" : "Tickets for " + Money.text(s.price())) + " in the app Concerts.");
			showAll(server);
		} else if (s.late(now)) {
			cancel(server, t, id, Players.name(server, t.host()) + " did not come.");
			Notify.send(server, t.host(), "concerts", "Cancelled: " + s.name(), "You were not at the stage. The guests have their money back.");
		}
	}
	private static Set<UUID> guests(Stop s) { Set<UUID> all = new HashSet<>(); s.sold().forEach(k -> all.add(k.holder())); return all; }
	private static String sold(Stop s) { return s.sold().size() + (s.sold().size() == 1 ? " ticket sold" : " tickets sold"); }
	private static boolean onStage(MinecraftServer server, Tour t, Stop s) {
		ServerPlayer p = Players.online(server, t.host());
		return p != null && real(p) && p.level().dimension() == s.place().level() && p.distanceToSqr(s.place().x(), s.place().y(), s.place().z()) <= ON_STAGE * ON_STAGE;
	}
}
