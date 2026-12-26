package dev.season.concerts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * A concert tour. Everything here is a value that is replaced, so it can be tested without a world; {@link Tours} moves money, items and players.
 * @param design which poster @param here the place the host has marked for the next stop @param done its host has ended it, no more stops
 */
public record Tour(int id, UUID host, String name, int design, List<Stop> stops, Optional<Place> here, boolean done) {
	public static final int STOPS = 5, DESIGNS = 4, NAME = 28, MOST_PRICE = 1_000_000;
	/** The shortest and longest show. Longer than two hours would be a free way home for a whole evening. */
	public static final long SHORTEST = 5 * Times.MINUTE, LONGEST = 120 * Times.MINUTE;
	/** The host has this long to be at the stage, then everybody gets the money back. */
	public static final long WAIT = 10 * Times.MINUTE;
	/** "Home" still works this long after the show. */
	public static final long HOME = 5 * Times.MINUTE;
	/** A concert that is over stays in the app for a while. A tour whose host has forgotten it ends by itself. */
	public static final long KEPT = 3 * Times.DAY, FORGOTTEN = 20 * Times.DAY;
	/** Somebody who has just called off or ended two concerts waits this long before the next one. */
	public static final long PAUSE = 5 * Times.MINUTE;

	public static final Codec<Tour> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Tour::id), UUIDUtil.STRING_CODEC.fieldOf("host").forGetter(Tour::host),
		Codec.STRING.fieldOf("name").forGetter(Tour::name), Codec.INT.optionalFieldOf("design", 0).forGetter(Tour::design), Stop.CODEC.listOf().optionalFieldOf("stops", List.of()).forGetter(Tour::stops),
		Place.CODEC.optionalFieldOf("here").forGetter(Tour::here), Codec.BOOL.optionalFieldOf("done", false).forGetter(Tour::done)).apply(i, Tour::new));

	/** A new one without stops. */
	public static Tour fresh(int id, UUID host, String name, int design) { return new Tour(id, host, name, design, List.of(), Optional.empty(), false); }

	/** An exact place, for the stage and for where somebody came from. */
	public record Place(ResourceKey<Level> level, double x, double y, double z, float yaw, float pitch) {
		public static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(ResourceKey.codec(Registries.DIMENSION).fieldOf("level").forGetter(Place::level), Codec.DOUBLE.fieldOf("x").forGetter(Place::x),
			Codec.DOUBLE.fieldOf("y").forGetter(Place::y), Codec.DOUBLE.fieldOf("z").forGetter(Place::z), Codec.FLOAT.optionalFieldOf("yaw", 0f).forGetter(Place::yaw),
			Codec.FLOAT.optionalFieldOf("pitch", 0f).forGetter(Place::pitch)).apply(i, Place::new));
	}

	/** One sold ticket. @param payer gets the money back if the concert is off @param holder may go: the buyer, or whoever got the ticket from them */
	public record Sold(int number, UUID payer, UUID holder, long paid, boolean used) {
		static final Codec<Sold> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("number").forGetter(Sold::number), UUIDUtil.STRING_CODEC.fieldOf("payer").forGetter(Sold::payer),
			UUIDUtil.STRING_CODEC.fieldOf("holder").forGetter(Sold::holder), Codec.LONG.fieldOf("paid").forGetter(Sold::paid), Codec.BOOL.optionalFieldOf("used", false).forGetter(Sold::used)).apply(i, Sold::new));
	}

	/** PLANNED: money for tickets is put aside. ON: the host has it. OVER and CANCELLED: nothing moves any more. */
	public enum State { PLANNED, ON, OVER, CANCELLED }

	/**
	 * One concert. All times in ticks of the clock.
	 * @param length how long the show runs @param begun when the host stood on the stage, 0 before @param ended when it was over or cancelled, 0 before
	 * @param told which reminders went out, one bit each
	 */
	public record Stop(int id, String name, Place place, long at, long length, long price, State state, long begun, long ended, int told, List<Sold> sold) {
		static final Codec<Stop> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Stop::id), Codec.STRING.fieldOf("name").forGetter(Stop::name),
			Place.CODEC.fieldOf("place").forGetter(Stop::place), Codec.LONG.fieldOf("at").forGetter(Stop::at), Codec.LONG.fieldOf("length").forGetter(Stop::length), Codec.LONG.fieldOf("price").forGetter(Stop::price),
			Codec.INT.optionalFieldOf("state", 0).xmap(n -> State.values()[Math.floorMod(n, State.values().length)], State::ordinal).forGetter(Stop::state), Codec.LONG.optionalFieldOf("begun", 0L).forGetter(Stop::begun),
			Codec.LONG.optionalFieldOf("ended", 0L).forGetter(Stop::ended), Codec.INT.optionalFieldOf("told", 0).forGetter(Stop::told), Sold.CODEC.listOf().optionalFieldOf("sold", List.of()).forGetter(Stop::sold)).apply(i, Stop::new));

		public static Stop planned(int id, String name, Place place, long at, long length, long price) { return new Stop(id, name, place, at, length, price, State.PLANNED, 0, 0, 0, List.of()); }

		/** Not over and not cancelled. */
		public boolean open() { return state == State.PLANNED || state == State.ON; }
		/** Whether ticket holders may go there now: from the time on the ticket, even if the host is still on the way. */
		public boolean doors(long now) { return state == State.ON || state == State.PLANNED && now >= at; }
		public boolean late(long now) { return state == State.PLANNED && now >= at + WAIT; }
		public boolean finished(long now) { return state == State.ON && now >= begun + length; }
		/** The host has been paid, so the guests get at least a short show for it. */
		public boolean tooShort(long now) { return state == State.ON && income() > 0 && now < begun + Math.min(length, SHORTEST); }
		/** Whether another show at this time would leave the host no time to get from one to the other. */
		public boolean clashes(long from, long lasts) { return open() && from < at + length + WAIT && at < from + lasts + WAIT; }
		/** Whether it was over this long ago. */
		public boolean past(long now, long ago) { return !open() && now > ended + ago; }
		/** What all tickets brought together. */
		public long income() { return sold.stream().mapToLong(Sold::paid).sum(); }

		private Stop with(State state, long begun, long ended, int told, List<Sold> sold) { return new Stop(id, name, place, at, length, price, state, begun, ended, told, List.copyOf(sold)); }
		public Stop tell(int bit) { return with(state, begun, ended, told | bit, sold); }
		public boolean told(int bit) { return (told & bit) != 0; }
		/** The show begins; whoever calls this pays {@link #income()} to the host. */
		public Stop begin(long now) { return with(State.ON, Math.max(1, now), 0, told, sold); }
		public Stop end(long now) { return with(State.OVER, begun, now, told, sold); }
		public Stop cancel(long now) { return with(State.CANCELLED, begun, now, told, sold); }
		public Stop sell(UUID buyer, long paid) {
			List<Sold> all = new ArrayList<>(sold);
			all.add(new Sold(sold.size() + 1, buyer, buyer, paid, false));
			return with(state, begun, ended, told, all);
		}
		/** How many tickets somebody has bought, whoever has them now. */
		public int boughtBy(UUID player) { return (int) sold.stream().filter(t -> t.payer.equals(player)).count(); }

		public Optional<Sold> ticket(int number) { return sold.stream().filter(t -> t.number == number).findFirst(); }
		/** A ticket this player can still use. */
		public Optional<Sold> ticketOf(UUID player) { return sold.stream().filter(t -> !t.used && t.holder.equals(player)).findFirst(); }
		private Stop change(int number, UnaryOperator<Sold> how) { return with(state, begun, ended, told, sold.stream().map(t -> t.number == number ? how.apply(t) : t).toList()); }
		public Stop use(int number, UUID by) { return change(number, t -> new Sold(t.number, t.payer, by, t.paid, true)); }
		/** The ticket belongs to somebody else now. */
		public Stop handOver(int number, UUID to) { return change(number, t -> new Sold(t.number, t.payer, to, t.paid, t.used)); }

		/** What everybody gets back if the concert is off. Empty once the host has the money. */
		public Map<UUID, Long> refunds() {
			Map<UUID, Long> back = new LinkedHashMap<>();
			if (state == State.PLANNED) for (Sold t : sold) if (t.paid > 0) back.merge(t.payer, t.paid, Long::sum);
			return back;
		}
	}

	/**
	 * Somebody who went to a concert and can go home again.
	 * @param until the clock when that ends, {@link Long#MAX_VALUE} while the show is on; below 0 = they are offline and have this many ticks left when they are back
	 */
	public record Trip(int stop, String stage, Place home, long until) {
		static final Codec<Trip> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("stop").forGetter(Trip::stop), Codec.STRING.fieldOf("stage").forGetter(Trip::stage),
			Place.CODEC.fieldOf("home").forGetter(Trip::home), Codec.LONG.fieldOf("until").forGetter(Trip::until)).apply(i, Trip::new));

		private Trip with(long until) { return new Trip(stop, stage, home, until); }
		public boolean showIsOn() { return until == Long.MAX_VALUE; }
		public boolean ended(long now) { return until >= 0 && until < now; }
		/** The show is over: from now on for somebody who is here, otherwise from when they are back. */
		public Trip close(long now, boolean online) { return with(online ? now + HOME : -HOME); }
		/** They leave the game: what is left of the time waits for them. */
		public Trip pause(long now) { return showIsOn() || until < 0 ? this : with(Math.min(-1, now - until)); }
		/** They are back, and the rest of the time runs again. */
		public Trip resume(long now) { return until < 0 ? with(now - until) : this; }
	}

	/** Everything that is saved about concerts, in one piece. */
	public record Book(int next, List<Tour> tours, Map<UUID, Trip> trips) {
		public static final Codec<Book> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.optionalFieldOf("next", 1).forGetter(Book::next), Tour.CODEC.listOf().optionalFieldOf("tours", List.of()).forGetter(Book::tours),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Trip.CODEC).optionalFieldOf("trips", Map.of()).forGetter(Book::trips)).apply(i, Book::new));
		public static final Book EMPTY = new Book(1, List.of(), Map.of());

		public Optional<Tour> tour(int id) { return tours.stream().filter(t -> t.id == id).findFirst(); }
		/** The tour a player is planning or playing. There is one at a time. */
		public Optional<Tour> tourOf(UUID host) { return tours.stream().filter(t -> t.host.equals(host) && t.active()).findFirst(); }
		public Optional<Tour> tourWith(int stop) { return tours.stream().filter(t -> t.stop(stop).isPresent()).findFirst(); }
		public Optional<Stop> stop(int id) { return tourWith(id).flatMap(t -> t.stop(id)); }

		/** How long a host has to wait before the next announcement, 0 = not at all. Every one rings all phones, so nobody plans and calls off again and again until all older notices are gone. */
		public long pause(UUID host, long now) {
			List<Long> ended = tours.stream().filter(t -> t.host.equals(host)).flatMap(t -> t.stops.stream()).filter(s -> !s.open() && s.ended > now - PAUSE).map(Stop::ended).sorted(java.util.Comparator.reverseOrder()).toList();
			return ended.size() < 2 ? 0 : ended.get(1) + PAUSE - now;
		}

		public Book with(Tour tour) {
			List<Tour> all = new ArrayList<>(tours);
			for (int i = 0; i < all.size(); i++) if (all.get(i).id == tour.id) { all.set(i, tour); return new Book(next, List.copyOf(all), trips); }
			all.add(tour);
			return new Book(Math.max(next, tour.id + 1), List.copyOf(all), trips);
		}
		public Book with(Stop stop) { return tourWith(stop.id).map(t -> with(t.with(stop))).orElse(this); }
		public Book without(int tour) { return new Book(next, tours.stream().filter(t -> t.id != tour).toList(), trips); }
		public Book used(int id) { return new Book(Math.max(next, id + 1), tours, trips); }
		/** @param trip null = back home */
		public Book trip(UUID player, Trip trip) {
			Map<UUID, Trip> all = new LinkedHashMap<>(trips);
			if (trip == null) all.remove(player); else all.put(player, trip);
			return new Book(next, tours, Map.copyOf(all));
		}

		/** The concert that comes next or is on, of one tour or, with 0, of all. */
		public Optional<Stop> nextStop(int tour, long now) {
			return tours.stream().filter(t -> tour == 0 || t.id == tour).flatMap(t -> t.stops.stream()).filter(Stop::open).min(java.util.Comparator.comparingLong(Stop::at).thenComparingInt(Stop::id));
		}
	}

	public Optional<Stop> stop(int id) { return stops.stream().filter(s -> s.id == id).findFirst(); }
	/** Stops that can still be added. Cancelled ones do not count. */
	public int free() { return STOPS - (int) stops.stream().filter(s -> s.state != State.CANCELLED).count(); }
	public boolean ahead() { return stops.stream().anyMatch(Stop::open); }
	/** It goes on between two concerts, until its host ends it or all its stops are played. */
	public boolean active() { return ahead() || !done && free() > 0; }
	public Tour finish() { return new Tour(id, host, name, design, stops, Optional.empty(), true); }
	/** Without what nobody wants to see any more. Null = nothing is left of it. */
	public Tour tidied(long now) {
		if (stops.isEmpty()) return done ? null : this;
		if (stops.stream().allMatch(s -> s.past(now, FORGOTTEN))) return null;
		boolean active = active();
		List<Stop> left = stops.stream().filter(s -> !(s.past(now, KEPT) && (!active || s.state == State.CANCELLED))).toList();
		return left.size() == stops.size() ? this : left.isEmpty() && !active ? null : new Tour(id, host, name, design, left, here, done);
	}
	public Tour with(Stop stop) {
		List<Stop> all = new ArrayList<>(stops);
		boolean there = false;
		for (int i = 0; i < all.size(); i++) if (all.get(i).id == stop.id) { all.set(i, stop); there = true; }
		if (!there) all.add(stop);
		all.sort(java.util.Comparator.comparingLong(Stop::at).thenComparingInt(Stop::id));
		return new Tour(id, host, name, design, List.copyOf(all), here, done);
	}
	public Tour here(Place place) { return new Tour(id, host, name, design, stops, Optional.ofNullable(place), done); }
	public Tour named(String name, int design) { return new Tour(id, host, name, design, stops, here, done); }
	/** Text from a player: one line, not too long. */
	public static String tidy(String text) {
		String s = text.replaceAll("[\\p{Cntrl}\u00a7]", " ").strip().replaceAll(" {2,}", " ");
		return s.length() > NAME ? s.substring(0, s.offsetByCodePoints(0, Math.min(NAME, s.codePointCount(0, s.length())))).strip() : s;
	}
}
