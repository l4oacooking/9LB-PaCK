package dev.season.games;

import dev.season.api.Net;
import dev.season.arena.Game;
import dev.season.arena.Match;
import dev.season.arena.Round;
import dev.season.games.GamesNet.Sheet;
import dev.season.games.RaceThings.Thing;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/** The same card with 25 things for everybody. The first full line wins, or in lockout, where a square belongs to whoever is first, most squares. Alone or in two teams. */
public final class Bingo implements Game {
	/** The two {@link #choices}. */
	public static final int LOCKOUT = 1, TEAMS = 2;
	/** Good play fills a line in 26 to 40 minutes, see {@link BingoCard}. */
	private static final int MINUTES = 45;
	/** Far apart from each other, for as many people as there will ever be; after that they begin again. The first two are the teams. */
	private static final int[] COLOURS = { 0xc8423b, 0x3f7fc4, 0x5a9a3c, 0xdba31f, 0x9354b8, 0x2fa3a0, 0xe0762c, 0xd86fa0, 0x7d5530, 0x6f7a80, 0x9cc23a, 0x2f3f7a };
	/** The card is always at hand: whoever has lost it gets a new one. */
	private static final int NEW_CARD = 100;

	private final int way;
	/** What was on the last card. All four ways to play share it. */
	private final Set<String> lastTime;
	private final List<Bingo> ways;

	public Bingo() {
		way = 0;
		lastTime = new HashSet<>();
		ways = List.of(this, new Bingo(LOCKOUT, lastTime), new Bingo(TEAMS, lastTime), new Bingo(LOCKOUT | TEAMS, lastTime));
	}
	private Bingo(int way, Set<String> lastTime) { this.way = way; this.lastTime = lastTime; ways = List.of(); }

	private boolean lockout() { return (way & LOCKOUT) != 0; }
	private boolean teams() { return (way & TEAMS) != 0; }

	@Override public String id() { return "bingo"; }
	@Override public String title() { return lockout() ? "Lockout bingo" : "Bingo"; }
	/** Short, or there is no room on the phone for the picture above it: the two choices take some. */
	@Override public String rules() {
		return switch (way) {
			case LOCKOUT -> "One card with 25 things to find or craft. Whoever has one first gets its square, and it is closed for the others. Most squares win.";
			case TEAMS -> "Two teams, one card with 25 things to find or craft. What one of you has ticks the square for all of you. The first five in a row win.";
			case LOCKOUT | TEAMS -> "Two teams, one card with 25 things to find or craft. Whoever has one first gets its square for the team, and it is closed for the others. Most squares win.";
			default -> "Everybody gets the same card with 25 things to find or craft. Having one for a moment is enough. The first five in a row win, or most squares after " + MINUTES + " minutes.";
		};
	}
	@Override public ItemStack icon() { return new ItemStack(Games.BINGO); }
	@Override public Field field() { return Field.WILD; }
	@Override public Items items() { return Items.EQUAL; }
	@Override public int minPlayers() { return teams() ? 4 : 2; }
	@Override public int minutes() { return MINUTES; }
	/** Much land, also for two: the card asks for what only grows here and there. More would take too long to make. */
	@Override public int radius(int players) { return 176; }
	@Override public List<Choice> choices() {
		return List.of(new Choice("Bingo", "The first with five in a row wins. Everybody can still get every square.", "Lockout", "A square belongs to whoever is first and is closed for the others. Most squares win.", 2),
			new Choice("Alone", "Everybody for themselves.", "Two teams", "Teams are drawn. What one of you has counts for the whole team.", 4));
	}
	@Override public Game with(int chosen) { return ways.isEmpty() ? this : ways.get(chosen & LOCKOUT + TEAMS); }
	@Override public Round start(Match match) { return new Run(match); }

	private record Side(String name, int colour) {}

	public final class Run extends Search {
		private final Map<UUID, Integer> sideOf = new HashMap<>();
		/** By their number. They stay on the list when they go home, so that the numbers stay right. */
		private final List<Side> sides = new ArrayList<>();
		private final List<Names> names = new ArrayList<>();
		/** Everybody was told once that these are close. */
		private final Set<Integer> close = new HashSet<>();
		private BingoCard card;
		private Squares<Integer> squares;
		private Random random;

		Run(Match match) { super(match); }

		public BingoCard card() { return card; }
		public Squares<Integer> squares() { return squares; }
		/** The number of their side, or null for whoever only watches. */
		public Integer side(ServerPlayer p) { return sideOf.get(p.getUUID()); }

		@Override public boolean prepare() {
			random = new Random(match.random().nextLong());
			land = Land.survey(match.level(), match.center(), match.radius());
			card = BingoCard.draw(land, lastTime, random);
			lastTime.clear();
			for (Thing t : card.things()) lastTime.add(t.title());
			lookFor(card.things());
			return true;
		}

		@Override public void begin() {
			if (tooFew(2)) return;
			opened();
			draw();
			for (ServerPlayer p : List.copyOf(match.alive())) {
				equip(p, Games.CARD, 48);
				String below = lockout() ? "Most squares win. Right-click your card to see it large." : "Five in a row win. Right-click your card to see it large.";
				if (teams()) { int s = sideOf.get(p.getUUID()); match.title(p, sides.get(s).name, "With " + Cues.names(match, members(s, p.getUUID())) + ". " + below); }
				else match.title(p, title(), below);
			}
			show();
		}

		private void draw() {
			List<UUID> all = new ArrayList<>(ids());
			if (teams()) {
				Collections.shuffle(all, random);
				for (int i = 0; i < all.size(); i++) sideOf.put(all.get(i), i % 2);
				sides.add(new Side("Red team", COLOURS[0]));
				sides.add(new Side("Blue team", COLOURS[1]));
				names.add(new Names(match, "red", ChatFormatting.RED, true));
				names.add(new Names(match, "blue", ChatFormatting.BLUE, true));
				for (int s = 0; s < 2; s++) names.get(s).show(members(s, null));
			} else for (UUID id : all) {
				sideOf.put(id, sides.size());
				sides.add(new Side(Cues.name(Cues.find(match, id)), COLOURS[sides.size() % COLOURS.length]));
			}
			squares = new Squares<>(Set.copyOf(sideOf.values()), lockout());
		}

		private List<UUID> members(int side, UUID without) { return ids().stream().filter(id -> Integer.valueOf(side).equals(sideOf.get(id)) && !id.equals(without)).toList(); }

		@Override void step() {
			if (squares == null) return;
			if (match.time() % NEW_CARD == 0) for (ServerPlayer p : List.copyOf(match.alive())) if (!has(p, s -> s.is(Games.CARD)) && p.getInventory().getFreeSlot() >= 0) match.give(p, new ItemStack(Games.CARD));
			if (match.time() % 5 != 0) return;
			boolean news = false;
			for (int i = 0; i < BingoCard.SIZE; i++) {
				Map<Integer, ServerPlayer> have = new LinkedHashMap<>();
				for (ServerPlayer p : match.alive()) { Integer s = side(p); if (s != null && squares.open(s, i) && has(p, i)) have.putIfAbsent(s, p); }
				for (int s : squares.take(i, have.keySet(), match.time(), random)) { news = true; got(s, i, have.get(s)); }
			}
			if (news) { warn(); show(); }
			List<Integer> won = squares.winners();
			if (!won.isEmpty()) finish(people(won), ""); else if (match.time() % 20 == 0) board();
		}

		private List<UUID> people(Collection<Integer> won) { return ids().stream().filter(id -> won.contains(sideOf.get(id))).toList(); }

		private void got(int side, int square, ServerPlayer by) {
			String thing = card.things().get(square).title(), now = squares.oneAway(side) ? lockout() ? "one more and you win!" : "one more for a line!" : squares.count(side) + (squares.count(side) == 1 ? " square" : " squares");
			for (ServerPlayer p : match.everyone()) {
				// What the others get stands beside the small card, not in the middle of the screen.
				if (!Integer.valueOf(side).equals(side(p))) { Cues.sound(p, SoundEvents.NOTE_BLOCK_HAT, .5f, 1.4f); continue; }
				match.title(p, "", "\u2714 " + (p == by ? "" : Cues.name(by) + ": ") + thing + " \u2014 " + now);
				Cues.sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 1, .8f + squares.longest(side) * .15f);
			}
		}

		/** Once for each side: the others have to hear it before it is too late. */
		private void warn() {
			for (int s : squares.standings()) if (squares.oneAway(s) && close.add(s)) for (ServerPlayer p : match.everyone()) if (!Integer.valueOf(s).equals(side(p))) {
				match.title(p, "", sides.get(s).name + (lockout() ? " needs only one more square!" : " needs only one more for a line!"));
				Cues.sound(p, SoundEvents.NOTE_BLOCK_BELL, 1, .7f);
			}
		}

		private void board() {
			// Whoever is closest to winning is on top.
			List<Integer> order = new ArrayList<>(squares.standings());
			if (!lockout()) order.sort((a, b) -> squares.longest(b) - squares.longest(a));
			match.board(lines(order, null));
			for (ServerPlayer p : List.copyOf(match.alive())) match.board(p, lines(order, side(p)));
		}
		private List<String> lines(List<Integer> order, Integer mine) {
			List<String> lines = new ArrayList<>();
			lines.add(lockout() ? "Squares" : "Best lines");
			if (mine != null) lines.add((teams() ? "Your team: " : "You: ") + score(mine));
			order.stream().filter(s -> !s.equals(mine)).limit(lockout() ? 7 - lines.size() : 8 - lines.size()).forEach(s -> lines.add(sides.get(s).name + ": " + score(s)));
			if (lockout()) lines.add("Still open: " + squares.free());
			return lines;
		}
		private String score(int side) { return lockout() ? Integer.toString(squares.count(side)) : squares.longest(side) + " of " + BingoCard.SIDE; }

		private void show() {
			board();
			List<GamesNet.Square> all = new ArrayList<>();
			for (int i = 0; i < BingoCard.SIZE; i++) {
				Thing t = card.things().get(i);
				long had = 0;
				for (int s = 0; s < sides.size(); s++) if (squares.has(s, i)) had |= 1L << s;
				all.add(new GamesNet.Square(new ItemStack(Kits.item(t.picture())), t.title(), t.hint(), had));
			}
			List<GamesNet.Side> who = new ArrayList<>();
			for (int s = 0; s < sides.size(); s++) who.add(new GamesNet.Side(sides.get(s).name, sides.get(s).colour, members(s, null), squares.count(s), squares.longest(s)));
			for (ServerPlayer p : List.copyOf(match.everyone())) Net.send(p, new Sheet(lockout(), teams(), all, who, Objects.requireNonNullElse(side(p), -1)));
		}

		@Override void came(ServerPlayer p) {
			if (squares == null) return;
			for (Names n : names) n.tell(p);
			show();
		}

		@Override void gone(ServerPlayer p) {
			Integer s = sideOf.remove(p.getUUID());
			if (squares == null || s == null) return;
			if (members(s, null).isEmpty()) squares.left(s);
			if (squares.standings().size() < 2) finish(ids(), "Nobody is left."); else show();
		}

		@Override public void timeUp() { finish(squares == null ? List.of() : people(squares.best()), "Nobody found a single thing."); }
		@Override void clean(ServerPlayer p) {
			Net.send(p, Sheet.NONE);
			for (Names n : names) n.clear(p);
		}
	}
}
