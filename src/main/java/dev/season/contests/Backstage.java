package dev.season.contests;

import com.mojang.serialization.Codec;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import dev.season.contests.Contest.Category;
import dev.season.contests.Contest.Entry;
import dev.season.contests.Contest.Kind;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Contest.Past;
import dev.season.contests.Contest.Show;
import dev.season.contests.Contest.Singer;
import dev.season.contests.Contest.Win;
import dev.season.contests.Msg.Said;
import dev.season.contests.Script.Beat;
import dev.season.contests.Script.Step;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/** Runs the contests: who takes part, what comes next, who has won. Money and trophies only move here. */
public final class Backstage {
	public static final int MOST_CATEGORIES = 12, FEWEST_SINGERS = 2, RICHEST_SHOWN = 3;
	/** How long the drum rolls, how long the envelope takes to open, and how long the last picture stays. */
	private static final long DRUM = 5 * Clock.SECOND, OPEN = 2 * Clock.SECOND, CURTAIN = Clock.MINUTE;
	/** So long the host of a karaoke contest has to leave a vote open for those who have not voted yet. */
	private static final long LET_VOTE = 15 * Clock.SECOND;
	/** With money in the pot so many must be in the hall: of two singers alone each has only the other one's points, and whoever gives fewer wins. */
	private static final int FEWEST_FOR_MONEY = 3;
	/** Contests nobody looks after any more are called off, so that nobody's money stays in them. */
	private static final long FORGOTTEN = 10 * Clock.DAY, PAUSED = 2 * Clock.DAY;
	private static final int KEPT = 200, SENT = 60;

	static final Store<List<Contest>> ALL = new Store<>("contests", Contest.CODEC.listOf(), List::of);
	private static final Store<List<Past>> PAST = new Store<>("contests_past", Past.CODEC.listOf(), List::of);
	private static final Store<Integer> COUNT = new Store<>("contests_count", Codec.INT, () -> 0);
	private static final Random RANDOM = new Random();
	/** Who could vote when the players' games last heard of it, for each contest that has a vote running. */
	private static final Map<Integer, List<UUID>> VOTERS = new HashMap<>();
	/** When a host called contests off. Every new one rings all phones, so nobody opens and calls off again and again until all older notices are gone. */
	private static final Map<UUID, List<Long>> CALLED_OFF = new HashMap<>();
	private static final long REST = 10 * Clock.MINUTE;
	/** Something has changed that everybody should hear about in the next tick. */
	private static boolean soon;

	private static final Said FINE = new Said("", false, 0), NOT_NOW = no("Not now. Come back when you are alive and in the real world.");

	private Backstage() {}

	private static Said no(String why) { return new Said(why, true, 0); }
	private static Said yes(String what) { return new Said(what, false, 0); }

	/** Alive, playing, and not in a tournament. */
	static boolean free(ServerPlayer p) { return p.isAlive() && !p.isSpectator() && !Away.is(p); }

	public static List<Contest> all(MinecraftServer server) { return ALL.get(server); }
	public static Contest get(MinecraftServer server, int id) { return all(server).stream().filter(c -> c.id() == id).findFirst().orElse(null); }
	public static List<Past> past(MinecraftServer server) { return PAST.get(server); }
	private static Contest on(MinecraftServer server, GlobalPos stage) { return all(server).stream().filter(c -> c.stage().equals(stage)).findFirst().orElse(null); }

	private static void save(MinecraftServer server, Contest c) { ALL.set(server, Contest.each(all(server), o -> o.id() == c.id() ? c : o)); }
	private static void remove(MinecraftServer server, Contest c) { ALL.set(server, Contest.without(all(server), o -> o.id() == c.id())); VOTERS.remove(c.id()); }

	static void soon() { soon = true; }
	/** The world is closed; another one may be opened in the same game. */
	static void forget() { VOTERS.clear(); soon = false; }
	/** Online and in the real world, so the contest does not have to wait for them. */
	private static boolean here(MinecraftServer server, UUID who) { ServerPlayer p = Players.online(server, who); return p != null && !Away.is(p); }

	/** Everybody who sits in the hall and can take part. */
	private static List<ServerPlayer> hall(MinecraftServer server, Contest c) { return server.getPlayerList().getPlayers().stream().filter(p -> free(p) && inHall(p, c)).toList(); }
	private static boolean inHall(ServerPlayer p, Contest c) { return p.level().dimension() == c.stage().dimension() && p.blockPosition().distSqr(c.stage().pos()) <= Stages.HALL * Stages.HALL; }
	private static List<UUID> voters(MinecraftServer server, Contest c) { return hall(server, c).stream().map(ServerPlayer::getUUID).filter(c::mayVote).toList(); }

	private static long full(Contest c) { return c.karaoke() ? Script.SONG_VOTE : Script.AWARD_VOTE; }

	/** Where to go, for messages. */
	private static String place(Contest c) { return c.stage().pos().getX() + ", " + c.stage().pos().getZ(); }
	private static String stageName(MinecraftServer server, Contest c) { Stages.Stage s = Stages.at(server, c.stage()); return s == null ? "a stage that is gone" : s.name(); }

	// ---- before the show ----

	public static Said open(ServerPlayer p, Kind kind, String title, GlobalPos stage, long fee, List<Msg.Wish> wishes) {
		MinecraftServer server = p.level().getServer();
		if (!free(p)) return NOT_NOW;
		if (Stages.at(server, stage) == null) return no("A contest needs a stage. Put a stage plate on yours.");
		long now = Clock.now(server);
		List<Long> off = CALLED_OFF.getOrDefault(p.getUUID(), List.of()).stream().filter(at -> at <= now && at > now - REST).toList();
		if (off.size() >= 2) return no("You have just called off two contests. Wait " + Clock.text(off.get(off.size() - 2) + REST - now) + ".");
		Contest there = on(server, stage);
		if (there != null) return no("\"" + there.title() + "\" is on this stage. One after the other!");
		title = Words.clean(title, Words.TITLE);
		if (title.isEmpty()) title = kind.title;
		List<Category> categories = new ArrayList<>();
		if (kind == Kind.KARAOKE) {
			if (!Money.has(server, p.getUUID(), fee)) return no("Not more than the " + Money.text(Money.balance(server, p.getUUID())) + " you have yourself, or nobody can pay it.");
		} else {
			fee = 0;
			for (Msg.Wish w : wishes) {
				String name = Words.clean(w.name(), Words.CATEGORY);
				if (!name.isEmpty() && categories.stream().noneMatch(c -> c.name().equalsIgnoreCase(name))) categories.add(new Category(categories.size() + 1, name, w.mode()));
			}
			if (categories.isEmpty()) return no("Choose at least one category.");
			if (categories.size() > MOST_CATEGORIES) return no("With more than " + MOST_CATEGORIES + " categories the hall falls asleep.");
		}
		int id = COUNT.get(server) + 1;
		COUNT.set(server, id);
		Contest c = new Contest(id, kind, title, p.getUUID(), stage, fee, Clock.now(server), List.copyOf(categories), List.of(), List.of(), Show.NONE, List.of());
		List<Contest> all = new ArrayList<>(all(server));
		all.add(c);
		ALL.set(server, List.copyOf(all));
		String host = p.getGameProfile().name();
		for (ServerPlayer o : List.copyOf(server.getPlayerList().getPlayers())) if (o != p) Notify.send(o, Contests.APP, title, kind == Kind.KARAOKE ? host + " looks for singers" + (fee > 0 ? ", " + Money.text(fee) + " to enter" : "") : host + " collects photos and names for the awards");
		changed(server);
		return new Said("", false, id);
	}

	public static Said handIn(ServerPlayer p, int contest, int category, UUID who, String text, int slot) {
		MinecraftServer server = p.level().getServer();
		Contest c = get(server, contest);
		if (c == null) return no("This contest is over.");
		if (!free(p)) return NOT_NOW;
		if (c.on()) return no("The show has begun, the envelopes are closed.");
		Category cat = c.category(category);
		if (cat == null) return no("The host has taken this category out.");
		if (cat.mode() == Mode.RICHEST) return no("The bank knows who that is.");
		if (!Players.all(server).containsKey(who)) return no("Choose a player.");
		Entry old = c.entry(category, p.getUUID());
		ItemStack thing = ItemStack.EMPTY;
		if (slot == Msg.HandIn.KEEP) { if (old != null) thing = old.thing(); }
		else if (slot >= 0 && slot < p.getInventory().getContainerSize()) thing = Slide.copy(p.getInventory().getItem(slot));
		if (cat.mode() == Mode.THING && thing.isEmpty()) return no("Choose a photo or a thing to show.");
		List<Entry> entries = new ArrayList<>(Contest.without(c.entries(), e -> e == old));
		entries.add(new Entry(category, p.getUUID(), who, Words.clean(text, Words.LINE), thing, 0));
		save(server, c.entries(c.categories(), entries).touched(Clock.now(server)));
		changed(server);
		return yes("Handed in for \"" + cat.name() + "\"");
	}

	public static Said act(ServerPlayer p, Msg.Do m) {
		MinecraftServer server = p.level().getServer();
		Contest c = get(server, m.contest());
		if (c == null) return no("This contest is over.");
		if (!free(p)) return NOT_NOW;
		boolean host = c.host().equals(p.getUUID());
		Step s = c.step();
		switch (m.act()) {
			case START, NEXT, BACK, LATER, OUT, CALL_OFF, ADD_CATEGORY, REMOVE_CATEGORY, MOVE -> { if (!host) return no("Only the host can do that."); }
			default -> {}
		}
		return switch (m.act()) {
			case START -> start(server, p, c);
			case NEXT -> {
				// The number is the round and the beat the host was looking at: a click that comes late must not skip anything.
				if (!c.on() || m.number() != stamp(s)) yield FINE;
				// A host who sings too could end the vote for every rival before anybody has given points, and take the pot.
				if (c.karaoke() && s.beat() == Beat.VOTE && Clock.now(server) - c.show().since() < LET_VOTE) {
					List<UUID> may = voters(server, c);
					if (may.isEmpty() || !c.show().votes().keySet().containsAll(may)) yield no("Let them vote first.");
				}
				advance(server, c);
				yield FINE;
			}
			case BACK -> {
				Step to = Script.back(s);
				if (!to.equals(s)) { stage(server, c, to, 0, Map.of()); cue(server, get(server, c.id())); }
				yield FINE;
			}
			case LATER -> {
				if (s.beat() != Beat.SING) yield no("Nobody is singing.");
				if (!c.singers().get(s.round()).who().equals(m.who())) yield FINE;
				if (s.round() >= c.singers().size() - 1) yield no("Nobody else is left before them.");
				List<Singer> all = new ArrayList<>(c.singers());
				all.add(all.remove(s.round()));
				stage(server, c.singers(all), s, 0, Map.of());
				onNow(server, get(server, c.id()));
				yield FINE;
			}
			case OUT -> {
				Singer out = c.singer(m.who());
				if (out == null) yield FINE;
				int at = c.at(out.who());
				if (!waiting(c, at)) yield no("They have sung already.");
				takeOut(server, c, at);
				Notify.send(server, out.who(), Contests.APP, c.title(), "The host has taken you off the list" + (out.paid() > 0 ? ". Your " + Money.text(out.paid()) + " are back" : ""));
				yield FINE;
			}
			case CALL_OFF -> { CALLED_OFF.computeIfAbsent(c.host(), who -> new ArrayList<>()).add(Clock.now(server)); callOff(server, c, Players.name(server, c.host()) + " has called it off"); yield yes("Called off" + (c.pot() > 0 ? ", everybody has their money back" : "")); }
			case ADD_CATEGORY -> {
				if (c.karaoke() || c.on()) yield no("The show has begun.");
				String name = Words.clean(m.text(), Words.CATEGORY);
				if (name.isEmpty()) yield no("A category needs a name.");
				if (c.categories().stream().anyMatch(o -> o.name().equalsIgnoreCase(name))) yield no("There is one with this name.");
				if (c.categories().size() >= MOST_CATEGORIES) yield no("With more than " + MOST_CATEGORIES + " categories the hall falls asleep.");
				List<Category> all = new ArrayList<>(c.categories());
				all.add(new Category(1 + c.categories().stream().mapToInt(Category::id).max().orElse(0), name, Mode.values()[Math.clamp(m.number(), 0, Mode.values().length - 1)]));
				keep(server, c.entries(all, c.entries()));
				yield FINE;
			}
			case REMOVE_CATEGORY -> {
				if (c.on()) yield no("The show has begun.");
				if (c.categories().size() < 2) yield no("At least one category must stay.");
				keep(server, c.entries(Contest.without(c.categories(), o -> o.id() == m.number()), Contest.without(c.entries(), e -> e.category() == m.number())));
				yield FINE;
			}
			case MOVE -> {
				Stages.Stage to = Stages.at(server, m.at());
				if (to == null) yield no("There is no stage plate any more.");
				Contest there = on(server, m.at());
				if (there == c) yield FINE;
				if (s.beat() == Beat.VOTE) yield no("Not during a vote. The hall would be empty.");
				if (there != null) yield no("\"" + there.title() + "\" is on this stage.");
				if (c.on()) Stages.show(server, c.stage(), null);
				Contest moved = c.stage(m.at());
				keep(server, moved);
				if (c.on()) Stages.show(server, m.at(), slide(server, moved));
				for (UUID who : people(c)) if (!who.equals(c.host())) Notify.send(server, who, Contests.APP, c.title(), "It takes place at " + to.name() + " now");
				yield yes("It takes place at " + to.name() + " now");
			}
			case TAKE_OVER -> {
				if (host) yield FINE;
				if (here(server, c.host())) yield no(Players.name(server, c.host()) + " is here and is the host.");
				keep(server, c.host(p.getUUID()));
				Notify.send(server, c.host(), Contests.APP, c.title(), p.getGameProfile().name() + " is the host now");
				yield yes("You are the host now");
			}
			case VOTE -> {
				if (s.beat() != Beat.VOTE) yield no("The vote is over.");
				if (!inHall(p, c)) yield no("Come to the stage at " + place(c) + ". Only who is in the hall can vote.");
				if (!c.fits(p.getUUID(), m.number())) yield no("You cannot vote for yourself.");
				Map<UUID, Integer> votes = new HashMap<>(c.show().votes());
				votes.put(p.getUUID(), m.number());
				save(server, c.show(new Show(s, c.show().since(), c.show().until(), Map.copyOf(votes))));
				Stages.show(server, c.stage(), slide(server, get(server, c.id())));
				changed(server);
				yield FINE;
			}
			case SIGN_UP -> {
				if (!c.karaoke()) yield no("Nobody sings here.");
				String song = Words.clean(m.text(), Words.LINE);
				int at = c.at(p.getUUID());
				if (at >= 0) {
					if (c.on() && !waiting(c, at)) yield no("You have sung already.");
					keep(server, c.singer(at, o -> new Singer(o.who(), song, o.paid(), o.points())));
					yield yes("Your song is changed");
				}
				if (c.on()) yield no("The show has begun and the order is drawn.");
				if (!Money.spend(server, p.getUUID(), c.fee(), "Entry: " + c.title())) yield no("You need " + Money.text(c.fee()) + " to enter.");
				List<Singer> all = new ArrayList<>(c.singers());
				all.add(new Singer(p.getUUID(), song, c.fee(), List.of()));
				keep(server, c.singers(all));
				yield yes("You are on the list");
			}
			case SIGN_OFF -> {
				int at = c.at(p.getUUID());
				if (at < 0) yield FINE;
				if (!waiting(c, at)) yield no("You have sung already.");
				takeOut(server, c, at);
				yield yes(c.fee() > 0 ? "You are off the list, your " + Money.text(c.fee()) + " are back" : "You are off the list");
			}
			case TAKE_BACK -> {
				if (c.on()) yield no("The show has begun.");
				keep(server, c.entries(c.categories(), Contest.without(c.entries(), e -> e.category() == m.number() && e.by().equals(p.getUUID()))));
				yield yes("Taken back");
			}
		};
	}

	/** Saves a change that somebody has made. */
	private static void keep(MinecraftServer server, Contest c) { save(server, c.touched(Clock.now(server))); changed(server); }

	/** Everybody who takes part in some way. */
	private static List<UUID> people(Contest c) {
		List<UUID> all = new ArrayList<>(List.of(c.host()));
		c.entries().forEach(e -> all.add(e.by()));
		c.singers().forEach(s -> all.add(s.who()));
		return all.stream().distinct().toList();
	}

	private static Said start(MinecraftServer server, ServerPlayer p, Contest c) {
		if (c.on()) return FINE;
		if (Stages.at(server, c.stage()) == null) return no("The stage is gone. Choose another one.");
		if (!inHall(p, c)) return no("Go to the stage first. The host opens the show there.");
		if (c.karaoke()) {
			if (c.singers().size() < FEWEST_SINGERS) return no("One singer alone wins anyway. Wait for a second one.");
			if (c.pot() > 0 && hall(server, c).size() < FEWEST_FOR_MONEY) return no("With money in it you need one more in the hall to listen and vote.");
			List<Singer> order = new ArrayList<>(c.singers());
			Collections.shuffle(order, RANDOM);
			c = c.singers(order);
		} else {
			List<Entry> entries = new ArrayList<>(c.entries());
			for (Category cat : c.categories()) if (cat.mode() == Mode.RICHEST) {
				// Like in the bank's own list: what is borrowed makes nobody rich.
				Players.all(server).keySet().stream().filter(who -> Money.wealth(server, who) > 0).sorted((a, b) -> Long.compare(Money.wealth(server, b), Money.wealth(server, a))).limit(RICHEST_SHOWN)
					// By name, so that the order gives nothing away.
					.sorted((a, b) -> Players.name(server, a).compareToIgnoreCase(Players.name(server, b)))
					.forEach(who -> entries.add(new Entry(cat.id(), who, who, "", ItemStack.EMPTY, Money.wealth(server, who))));
			}
			List<Category> filled = c.categories().stream().filter(cat -> entries.stream().anyMatch(e -> e.category() == cat.id())).toList();
			if (filled.isEmpty()) return no("Nobody has handed anything in yet.");
			c = c.entries(filled, entries);
		}
		for (ServerPlayer o : List.copyOf(server.getPlayerList().getPlayers())) if (o != p) Notify.send(o, Contests.APP, c.title() + " begins", "Come to " + stageName(server, c) + " at " + place(c) + " and take a seat");
		advance(server, c);
		return FINE;
	}

	// ---- the show ----

	/** A number for the moment in the show. */
	public static int stamp(Step s) { return s.beat().ordinal() + 100 * s.item() + 10_000 * s.round(); }

	/** Goes on to this step, saves it and shows it. */
	private static void stage(MinecraftServer server, Contest c, Step to, long lasts, Map<UUID, Integer> votes) {
		long now = Clock.now(server);
		Contest next = c.show(new Show(to, now, lasts == 0 ? 0 : now + lasts, votes));
		save(server, next);
		Stages.show(server, next.stage(), slide(server, next));
		changed(server);
	}

	private static void advance(MinecraftServer server, Contest c) {
		Step now = c.step(), next = Script.next(c.karaoke(), c.rounds(), now);
		Map<UUID, Integer> votes = c.show().votes();
		if (now.beat() == Beat.END) { close(server, c); return; }
		// Sorted, so that nobody can tell whose points are whose.
		if (now.beat() == Beat.VOTE && c.karaoke()) c = c.singer(now.round(), s -> new Singer(s.who(), s.song(), s.paid(), votes.values().stream().sorted().toList()));
		if (next.beat() == Beat.WINNER) c = c.karaoke() ? bestSinger(server, c) : award(server, c, now.round(), votes.values());
		stage(server, c, next, switch (next.beat()) { case VOTE -> full(c); case DRUM -> DRUM; case OPEN -> OPEN; default -> 0; },
			// The votes for an award are counted when the card is out of the envelope.
			!c.karaoke() && (next.beat() == Beat.DRUM || next.beat() == Beat.OPEN) ? votes : Map.of());
		cue(server, c = get(server, c.id()));
		if (next.beat() == Beat.SING) onNow(server, c);
		if (next.beat() == Beat.END) headline(server, c);
	}

	/** Tells the singer that it is their turn, and the one after them to get ready. */
	private static void onNow(MinecraftServer server, Contest c) {
		int r = c.step().round();
		if (c.step().beat() != Beat.SING) return;
		Notify.send(server, c.singers().get(r).who(), Contests.APP, "You are on!", c.singers().get(r).song().isEmpty() ? "Go to the microphone and sing" : "Sing \"" + c.singers().get(r).song() + "\"");
		if (r + 1 < c.singers().size()) Notify.send(server, c.singers().get(r + 1).who(), Contests.APP, "You are next", "After " + Players.name(server, c.singers().get(r).who()));
	}

	private static Contest award(MinecraftServer server, Contest c, int round, Collection<Integer> votes) {
		Category cat = c.categories().get(round);
		List<Entry> all = c.candidates(round);
		List<Integer> best = new ArrayList<>();
		if (all.size() == 1) best.add(0);
		else if (cat.mode() == Mode.RICHEST) {
			long most = all.stream().mapToLong(Entry::worth).max().orElse(0);
			for (int i = 0; i < all.size(); i++) if (all.get(i).worth() == most) best.add(i);
		} else best = Tally.winners(all.size(), votes);
		Entry first = best.isEmpty() ? null : all.get(best.getFirst());
		List<UUID> who = best.stream().map(i -> all.get(i).who()).distinct().toList();
		Win win = new Win(cat.name(), who, first == null ? "" : cat.mode() == Mode.RICHEST ? Money.text(first.worth()) : best.size() == 1 ? first.text() : "", first == null ? ItemStack.EMPTY : first.thing());
		return won(server, c, win, who.stream().map(w -> 0L).toList());
	}

	private static Contest bestSinger(MinecraftServer server, Contest c) {
		List<Integer> best = Tally.best(Contest.each(c.singers(), Singer::score));
		if (best.isEmpty()) {
			// Nobody has voted at all, so nobody has won the pot.
			c.singers().forEach(s -> refund(server, c, s));
			return paidOut(c).won(new Win("Best singer", List.of(), "", ItemStack.EMPTY));
		}
		List<UUID> who = best.stream().map(i -> c.singers().get(i).who()).toList();
		Singer first = c.singers().get(best.getFirst());
		return won(server, paidOut(c), new Win("Best singer", who, best.size() == 1 ? first.song() : "", ItemStack.EMPTY), Tally.split(c.pot(), who.size()));
	}

	private static Contest paidOut(Contest c) { return c.singers(Contest.each(c.singers(), s -> new Singer(s.who(), s.song(), 0, s.points()))); }

	/** Hands over trophies and money and writes it into the book. */
	private static Contest won(MinecraftServer server, Contest c, Win win, List<Long> money) {
		long now = Clock.now(server);
		for (int i = 0; i < win.who().size(); i++) {
			UUID who = win.who().get(i);
			String name = Players.name(server, who);
			Give.to(server, who, Contests.trophy(c.kind(), new Engraving(win.category(), name, c.title(), now / Clock.DAY + 1)));
			long got = Money.earn(server, who, money.get(i), Money.Source.PRIZE, c.title());
			Notify.send(server, who, Contests.APP, "You have won \"" + win.category() + "\"!", got > 0 ? "A trophy and " + Money.text(got) + " for you" : "The trophy is yours");
		}
		if (!win.who().isEmpty()) {
			List<Past> past = new ArrayList<>(PAST.get(server));
			past.addFirst(new Past(now, c.kind(), c.title(), win));
			while (past.size() > KEPT) past.removeLast();
			PAST.set(server, List.copyOf(past));
		}
		return c.won(win);
	}

	private static void refund(MinecraftServer server, Contest c, Singer s) { Money.earn(server, s.who(), s.paid(), Money.Source.REFUND, "Back: " + c.title()); }

	/** Whether this singer is still to come. */
	private static boolean waiting(Contest c, int singer) {
		if (singer < 0 || singer >= c.singers().size()) return false;
		Step s = c.step();
		return s.beat() == Beat.PREPARE || s.beat() == Beat.OPENING || singer > s.round() || singer == s.round() && s.beat() == Beat.SING;
	}

	private static void takeOut(MinecraftServer server, Contest c, int singer) {
		Step s = c.step();
		Contest rest = c.singers(Contest.without(c.singers(), o -> o == c.singers().get(singer)));
		refund(server, c, c.singers().get(singer));
		if (s.beat() != Beat.SING || singer != s.round()) { keep(server, rest); return; }
		int left = rest.singers().size();
		// The next one moves up. If there is none, everybody else has sung.
		Step to = singer < left ? s : left == 0 ? new Step(Beat.END, 0, 0) : new Step(Beat.DRUM, left - 1, 0);
		stage(server, rest, to, to.beat() == Beat.DRUM ? DRUM : 0, Map.of());
		onNow(server, get(server, c.id()));
	}

	private static void callOff(MinecraftServer server, Contest c, String why) {
		c.singers().forEach(s -> refund(server, c, s));
		remove(server, c);
		Stages.show(server, c.stage(), null);
		// Awards that were given stay given, so they are worth a line in the paper.
		if (c.step().beat() != Beat.END) headline(server, c);
		for (UUID who : people(c)) if (!who.equals(c.host()) || Players.online(server, who) == null) Notify.send(server, who, Contests.APP, c.title(), why + (c.pot() > 0 && c.singer(who) != null ? ". Your money is back" : ""));
		changed(server);
	}

	private static void close(MinecraftServer server, Contest c) {
		// Nothing should be left in the pot here, but if it is, it is not ours.
		c.singers().forEach(s -> refund(server, c, s));
		remove(server, c);
		Stages.show(server, c.stage(), null);
		changed(server);
	}

	/** The plate was broken. The contest goes on, but it needs another place. */
	static void stageGone(MinecraftServer server, GlobalPos at) {
		Contest c = on(server, at);
		if (c != null) Notify.send(server, c.host(), Contests.APP, c.title(), "The stage plate is gone. Put it back or choose another stage");
		changed(server);
	}

	private static void headline(MinecraftServer server, Contest c) {
		List<Win> wins = c.wins().stream().filter(w -> !w.who().isEmpty()).toList();
		if (wins.isEmpty()) return;
		Win top = wins.getFirst();
		String names = names(server, top.who()), verb = top.who().size() == 1 ? " wins " : " share ";
		if (c.karaoke()) {
			Tally.Score score = c.singer(top.who().getFirst()).score();
			News.publish(server, names + verb + c.title(), Words.many(c.singers().size(), "singer") + " stood on stage at " + stageName(server, c) + ". The jury gave " + Tally.Score.text(score.tenths()) + " points" + (top.text().isEmpty() ? "." : " for \"" + top.text() + "\"."),
				Contests.trophy(c.kind(), new Engraving(top.category(), names, c.title(), Clock.now(server) / Clock.DAY + 1)));
			return;
		}
		StringBuilder text = new StringBuilder(c.title() + " at " + stageName(server, c) + ". ");
		for (int i = 0; i < wins.size(); i++) text.append(i == 0 ? "" : ", ").append(wins.get(i).category()).append(": ").append(names(server, wins.get(i).who()));
		ItemStack picture = wins.stream().map(Win::thing).filter(t -> !t.isEmpty()).findFirst().orElse(Contests.trophy(c.kind(), new Engraving(top.category(), names, c.title(), Clock.now(server) / Clock.DAY + 1)));
		News.publish(server, wins.size() == 1 ? names + verb + "\"" + top.category() + "\"" : "The golden night: " + names + verb + "\"" + top.category() + "\"", text.append('.').toString(), picture);
	}

	private static String names(MinecraftServer server, List<UUID> who) { return Words.join(who.stream().map(w -> Players.name(server, w)).toList()); }

	// ---- sound and light ----

	private static void sound(MinecraftServer server, Contest c, Holder<SoundEvent> what, float volume, float pitch) { sound(server, c, what.value(), volume, pitch); }
	private static void sound(MinecraftServer server, Contest c, SoundEvent what, float volume, float pitch) {
		ServerLevel level = server.getLevel(c.stage().dimension());
		if (level != null) level.playSound(null, c.stage().pos(), what, SoundSource.RECORDS, volume, pitch);
	}

	private static void cue(MinecraftServer server, Contest c) {
		switch (c.step().beat()) {
			case OPENING -> sound(server, c, SoundEvents.NOTE_BLOCK_BELL, 3, .8f);
			case CATEGORY, SING, TABLE -> sound(server, c, SoundEvents.NOTE_BLOCK_CHIME, 3, 1);
			case CANDIDATE -> sound(server, c, SoundEvents.BOOK_PAGE_TURN, 3, 1);
			case VOTE -> sound(server, c, SoundEvents.NOTE_BLOCK_BELL, 3, 1.4f);
			// The seal breaks, the paper rustles.
			case OPEN -> { sound(server, c, SoundEvents.TURTLE_EGG_CRACK, 3, .8f); sound(server, c, SoundEvents.BOOK_PAGE_TURN, 3, .7f); }
			case SCORE -> sound(server, c, SoundEvents.NOTE_BLOCK_PLING, 3, 1);
			case WINNER -> {
				if (c.wins().isEmpty() || c.wins().getLast().who().isEmpty()) { sound(server, c, SoundEvents.NOTE_BLOCK_BASS, 3, .5f); return; }
				sound(server, c, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 3, 1);
				for (ServerPlayer p : hall(server, c)) Net.send(p, new Msg.Party(c.stage().pos()));
			}
			default -> {}
		}
	}

	/** Beats of a drum that get louder until the envelope opens. */
	private static void roll(MinecraftServer server, Contest c) {
		double full = Math.clamp((Clock.now(server) - c.show().since()) / (double) DRUM, 0, 1);
		sound(server, c, SoundEvents.NOTE_BLOCK_SNARE, (float) (1 + 2.5 * full), (float) (.9 + .25 * full));
	}

	static void tick(MinecraftServer server) {
		int t = server.getTickCount();
		if (t % 20 == 0) Stages.check(server);
		if (soon) { soon = false; changed(server); }
		for (Contest c : all(server)) {
			if (c.step().beat() == Beat.DRUM && t % 2 == 0) roll(server, c);
			if (t % 5 == 0) look(server, c, t % 20 == 0);
		}
	}

	/** What happens by itself. */
	static void look(MinecraftServer server, Contest c, boolean draw) {
		long now = Clock.now(server);
		Show show = c.show();
		if (!c.on()) { if (now - c.touched() > FORGOTTEN) callOff(server, c, "Nobody has looked after it for " + Clock.text(FORGOTTEN)); return; }
		Beat beat = show.step().beat();
		if (beat == Beat.VOTE) {
			List<UUID> may = voters(server, c);
			// Nothing is known about the hall right after a restart. The vote gets its full time again, because not everybody is back at the same moment; what was voted stays.
			boolean again = !VOTERS.containsKey(c.id());
			long since = again ? now : show.since(), until = Script.voteEnds(now, since, again ? now + full(c) : show.until(), full(c), may, show.votes().keySet());
			if (since != show.since() || until != show.until()) {
				save(server, c = c.show(show = new Show(show.step(), since, until, show.votes())));
				draw = true;
				changed(server);
			}
			// Somebody has come into the hall or left it, or is alive again: only the server can tell their game that they may vote now.
			if ((draw || again) && !may.equals(VOTERS.put(c.id(), may))) changed(server);
		}
		if (show.until() > 0 && now >= show.until()) { advance(server, c); return; }
		if (beat == Beat.END && now - show.since() >= CURTAIN) { close(server, c); return; }
		if (now - show.since() > PAUSED) { callOff(server, c, "The show stood still for " + Clock.text(PAUSED)); return; }
		// Again and again, for screens that were built or loaded in the meantime.
		if (draw) Stages.show(server, c.stage(), slide(server, c));
	}

	// ---- what can be seen ----

	/** The photo of somebody's work, or their head if there is none. */
	private static ItemStack picture(MinecraftServer server, Entry e) { return e.thing().isEmpty() ? Heads.of(server, e.who()) : e.thing(); }

	public static Slide slide(MinecraftServer server, Contest c) {
		Step s = c.step();
		ServerLevel level = server.overworld();
		// Shows count on the clock that only runs while somebody plays; pictures move with the time of the world.
		long shift = level.getGameTime() - Clock.now(server), start = c.show().since() + shift, end = c.show().until() == 0 ? 0 : c.show().until() + shift;
		int r = s.round();
		Slide none = new Slide(Slide.Look.TITLE, c.title(), "", "", ItemStack.EMPTY, List.of(), start, end, 0, 0);
		if (s.beat() == Beat.OPENING) return none.words(Slide.Look.TITLE, "Welcome to", c.title(), "with " + Players.name(server, c.host()));
		if (c.karaoke()) {
			Singer now = r < c.singers().size() ? c.singers().get(r) : null;
			String name = now == null ? "" : Players.name(server, now.who());
			return switch (s.beat()) {
				case SING -> none.words(Slide.Look.SING, "Singer " + (r + 1) + " of " + c.singers().size(), name, now.song()).thing(Heads.of(server, now.who())).count(r + 1, c.singers().size());
				case VOTE -> none.words(Slide.Look.RATE, name, "How was it?", now.song()).thing(Heads.of(server, now.who())).count(c.show().votes().size(), Math.max(c.show().votes().size(), voters(server, c).size()));
				case SCORE -> {
					List<Tally.Score> sung = c.singers().subList(0, r + 1).stream().map(Singer::score).toList();
					yield none.words(Slide.Look.SCORE, name, Tally.Score.text(now.score().tenths()), now.points().isEmpty() ? "Nobody voted" : r == 0 ? "The first one on the list" : Words.nth(Tally.place(sung, r)) + " place so far")
						.thing(Heads.of(server, now.who())).rows(now.points().stream().map(p -> new Slide.Row("" + p, "", p == Tally.MOST_POINTS)).toList());
				}
				case TABLE -> none.words(Slide.Look.TABLE, c.title(), "So far", "").rows(ranking(server, c, r + 1, false));
				case DRUM -> none.words(Slide.Look.DRUM, "Best singer", "And the winner is...", "");
				case OPEN -> none.words(Slide.Look.OPEN, "Best singer", "And the winner is...", "");
				case WINNER -> winner(server, none, c, "Best singer");
				case END -> none.words(Slide.Look.TABLE, c.title(), "The result", "Thank you for coming!").rows(ranking(server, c, c.singers().size(), true));
				default -> none;
			};
		}
		Category cat = r < c.categories().size() ? c.categories().get(r) : new Category(0, "", Mode.THING);
		List<Entry> all = c.candidates(r);
		return switch (s.beat()) {
			case CATEGORY -> none.words(Slide.Look.TITLE, "Category " + (r + 1) + " of " + c.categories().size(), cat.name(), all.size() == 1 ? "Only one candidate" : all.size() + " candidates");
			case CANDIDATE -> {
				Entry e = all.get(Math.min(s.item(), all.size() - 1));
				yield none.words(Slide.Look.CANDIDATE, cat.name(), title(server, cat, e), under(server, cat, e)).thing(picture(server, e)).count(s.item() + 1, all.size());
			}
			case VOTE -> none.words(Slide.Look.VOTE, cat.name(), "Vote on your phone", "").rows(all.stream().map(e -> new Slide.Row(title(server, cat, e), under(server, cat, e), false, picture(server, e))).toList())
				.count(c.show().votes().size(), Math.max(c.show().votes().size(), voters(server, c).size()));
			case DRUM -> none.words(Slide.Look.DRUM, cat.name(), "And the winner is...", "");
			case OPEN -> none.words(Slide.Look.OPEN, cat.name(), "And the winner is...", "");
			case WINNER -> winner(server, none, c, cat.name());
			case END -> none.words(Slide.Look.TABLE, c.title(), "The winners", "Thank you for coming!").rows(c.wins().stream().map(w -> new Slide.Row(w.category(), w.who().isEmpty() ? "Nobody" : names(server, w.who()), !w.who().isEmpty(), w.who().isEmpty() ? ItemStack.EMPTY : Heads.of(server, w.who().getFirst()))).toList());
			default -> none;
		};
	}

	/** A photo is announced by its name, a person by theirs. */
	private static String title(MinecraftServer server, Category cat, Entry e) { return cat.mode() == Mode.THING && !e.text().isEmpty() ? e.text() : Players.name(server, e.who()); }
	private static String under(MinecraftServer server, Category cat, Entry e) { return cat.mode() == Mode.THING ? e.text().isEmpty() ? "" : "by " + Players.name(server, e.who()) : e.text(); }

	private static Slide winner(MinecraftServer server, Slide none, Contest c, String category) {
		if (c.wins().isEmpty() || c.wins().getLast().who().isEmpty()) return none.words(Slide.Look.TITLE, category, "Nobody", c.karaoke() ? "There was no vote, everybody gets the entry back" : "There was no vote");
		Win w = c.wins().getLast();
		return none.words(Slide.Look.WINNER, category, names(server, w.who()), w.text()).thing(w.thing().isEmpty() ? Heads.of(server, w.who().getFirst()) : w.thing());
	}

	private static List<Slide.Row> ranking(MinecraftServer server, Contest c, int sung, boolean end) {
		List<Singer> all = c.singers().subList(0, Math.min(sung, c.singers().size()));
		List<Tally.Score> scores = Contest.each(all, Singer::score);
		return Tally.ranking(scores).stream().map(i -> new Slide.Row(Tally.place(scores, i) + ". " + Players.name(server, all.get(i).who()), Tally.Score.text(scores.get(i).tenths()), scores.get(i).votes() > 0 && Tally.place(scores, i) == 1, Heads.of(server, all.get(i).who()))).toList();
	}

	/** What the host's button does next. */
	private static String next(Contest c) {
		Step s = c.step(), n = c.on() ? Script.next(c.karaoke(), c.rounds(), s) : s;
		return switch (s.beat()) {
			case PREPARE -> "Start the show";
			case VOTE -> "End the vote now";
			case DRUM -> "Open it now";
			case OPEN -> "Read the name";
			case END -> "Close the curtain";
			default -> switch (n.beat()) {
				case CATEGORY -> s.beat() == Beat.OPENING ? "First category" : "Next category";
				case CANDIDATE -> s.beat() == Beat.CATEGORY ? "First candidate" : "Next candidate";
				case SING -> s.beat() == Beat.OPENING ? "First singer" : "Next singer";
				case VOTE -> c.karaoke() ? "The song is over: vote!" : "Start the vote";
				case DRUM -> c.karaoke() ? "Who has won?" : "Open the envelope";
				case TABLE -> "Show the table";
				default -> "Good night";
			};
		};
	}

	private static Msg.EntryView view(MinecraftServer server, Category cat, Entry e, UUID me) { return new Msg.EntryView(e.who(), Players.name(server, e.who()), e.text(), e.thing(), Contest.own(e, cat.mode(), me)); }

	private static Msg.View view(ServerPlayer p, Contest c) {
		MinecraftServer server = p.level().getServer();
		UUID me = p.getUUID();
		Step s = c.step();
		List<Msg.CategoryView> categories = c.categories().stream().map(cat -> {
			Entry mine = c.entry(cat.id(), me);
			return new Msg.CategoryView(cat.id(), cat.name(), cat.mode(), (int) c.entries().stream().filter(e -> e.category() == cat.id()).count(), mine == null ? Msg.EntryView.NONE : view(server, cat, mine, me));
		}).toList();
		List<Msg.SingerView> singers = c.singers().stream().map(o -> new Msg.SingerView(o.who(), Players.name(server, o.who()), o.song(), here(server, o.who()), o.score().tenths())).toList();
		boolean vote = s.beat() == Beat.VOTE;
		List<Msg.EntryView> candidates = !vote || c.karaoke() ? List.of() : c.candidates(s.round()).stream().map(e -> view(server, c.categories().get(s.round()), e, me)).toList();
		int voters = vote ? voters(server, c).size() : 0, voted = c.show().votes().size();
		int may = !vote || !free(p) || !inHall(p, c) || !c.mayVote(me) ? 0 : c.show().votes().containsKey(me) ? 2 : 1;
		return new Msg.View(c.id(), c.kind(), c.title(), c.host(), Players.name(server, c.host()), here(server, c.host()), c.stage(), stageName(server, c), c.fee(), c.pot(), categories, singers,
			s.beat(), s.round(), stamp(s), next(c), s.beat() == Beat.CANDIDATE, (int) Math.clamp(c.show().until() - Clock.now(server), 0, 1 << 20), voted, Math.max(voted, voters), may, c.show().votes().getOrDefault(me, -1), candidates, c.on() ? slide(server, c) : null);
	}

	public static Msg.State state(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		long now = Clock.now(server);
		return new Msg.State(Contest.each(all(server), c -> view(p, c)), Contest.each(Stages.all(server), s -> new Msg.StageView(s.at(), s.name())),
			Players.all(server).entrySet().stream().sorted(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER)).map(e -> new Msg.Person(e.getKey(), e.getValue())).toList(),
			past(server).stream().limit(SENT).map(o -> Msg.view(o, o.win().who().stream().map(w -> Players.name(server, w)).toList(), now)).toList(), Money.balance(server, p.getUUID()));
	}

	/** Everybody hears about every change: a vote opens by itself, and the icon on the phone counts. */
	static void changed(MinecraftServer server) { for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) Net.send(p, state(p)); }

	/** Answers a click. The state comes first, so that the menu does not show the old one again. */
	static void reply(ServerPlayer p, Said said) {
		if (said.bad()) Net.send(p, state(p));
		if (!said.text().isEmpty() || said.open() != 0) Net.send(p, said);
	}
}
