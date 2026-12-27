package dev.season.workers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;

/**
 * Somebody who works. This is who they are; {@link Worker} is only their body, which is made and taken away as needed, so nobody can lose or double them.
 * @param patience how many pushes they take when haggling @param lowest the share of a price they never go below, in thousandths; both are never told @param home where they live @param lostUntil they are gone until this moment of the {@code Clock}
 * @param guest only for those who have left their village with a player
 */
public record Person(UUID id, String name, Trade trade, int patience, int lowest, GlobalPos home, Map<UUID, Customer> customers, Optional<Job> job, long lostUntil, Optional<Guest> guest) {
	public Person(UUID id, String name, Trade trade, int patience, int lowest, GlobalPos home, Map<UUID, Customer> customers, Optional<Job> job, long lostUntil) { this(id, name, trade, patience, lowest, home, customers, job, lostUntil, Optional.empty()); }

	/** What they think of a player. @param doneUntil until then they do not talk to them */
	public record Customer(int deals, Optional<Haggle> haggle, long doneUntil) {
		static final Customer NEW = new Customer(0, Optional.empty(), 0);
		private static final Codec<Mood> MOOD = Codec.STRING.xmap(s -> { try { return Mood.valueOf(s); } catch (IllegalArgumentException e) { return Mood.CALM; } }, Mood::name);
		private static final Codec<Haggle> HAGGLE = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("share").forGetter(Haggle::share), Codec.INT.fieldOf("lowest").forGetter(Haggle::lowest), Codec.INT.fieldOf("patience").forGetter(Haggle::patience),
			Codec.BOOL.fieldOf("last").forGetter(Haggle::last), MOOD.fieldOf("mood").forGetter(Haggle::mood), Codec.LONG.fieldOf("at").forGetter(Haggle::at)).apply(i, Haggle::new));
		static final Codec<Customer> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.optionalFieldOf("deals", 0).forGetter(Customer::deals), HAGGLE.optionalFieldOf("haggle").forGetter(Customer::haggle),
			Codec.LONG.optionalFieldOf("done_until", 0L).forGetter(Customer::doneUntil)).apply(i, Customer::new));
	}

	private static final Codec<Trade> TRADE = Codec.STRING.xmap(s -> { try { return Trade.valueOf(s); } catch (IllegalArgumentException e) { return Trade.MINER; } }, Trade::name);
	public static final Codec<Person> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Person::id), Codec.STRING.fieldOf("name").forGetter(Person::name), TRADE.fieldOf("trade").forGetter(Person::trade),
		Codec.INT.fieldOf("patience").forGetter(Person::patience), Codec.INT.fieldOf("lowest").forGetter(Person::lowest), GlobalPos.CODEC.fieldOf("home").forGetter(Person::home),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Customer.CODEC).optionalFieldOf("customers", Map.of()).forGetter(Person::customers), Job.CODEC.optionalFieldOf("job").forGetter(Person::job),
		Codec.LONG.optionalFieldOf("lost_until", 0L).forGetter(Person::lostUntil), Guest.CODEC.optionalFieldOf("guest").forGetter(Person::guest)).apply(i, Person::new));

	public Customer customer(UUID player) { return customers.getOrDefault(player, Customer.NEW); }

	/** Where the haggling with this player stands. After a day without a word it starts fresh. */
	public Haggle haggle(UUID player, long now) {
		Customer c = customer(player);
		return c.haggle.filter(h -> !h.forgotten(now)).orElseGet(() -> Haggle.fresh(patience, lowest, c.deals, now));
	}

	public boolean refuses(UUID player, long now) { return customer(player).doneUntil > now; }

	public Person with(UUID player, Customer c) {
		Map<UUID, Customer> all = new HashMap<>(customers);
		all.put(player, c);
		return new Person(id, name, trade, patience, lowest, home, Map.copyOf(all), job, lostUntil, guest);
	}

	public Person with(Job job) { return new Person(id, name, trade, patience, lowest, home, customers, Optional.ofNullable(job), lostUntil, guest); }
	public Person lost(long until) { return new Person(id, name, trade, patience, lowest, home, customers, job, until, guest); }
	private Person at(GlobalPos home, Guest guest) { return new Person(id, name, trade, patience, lowest, home, customers, job, lostUntil, Optional.ofNullable(guest)); }
	Person with(Guest guest) { return at(home, guest); }

	/** On the way with a player, and not told to stay yet. */
	public boolean onTheWay() { return guest.filter(g -> !g.lives()).isPresent(); }
	/** Where they are when they have nothing to do: at home, or on the way at the last safe place. */
	public GlobalPos place() { return guest.filter(g -> !g.lives()).map(Guest::last).orElse(home); }
	/** Their place in the village, also when they live with somebody now. */
	public GlobalPos village() { return guest.map(Guest::village).orElse(home); }
	/** Whether the village still counts on them. */
	boolean belongs(long now) { return guest.filter(g -> now - g.left() >= Guest.GONE).isEmpty(); }

	/** They set off with a player. */
	public Person comes(UUID host, GlobalPos here, long now) { return at(home, new Guest(host, village(), false, here, guest.map(Guest::left).orElse(now), 0)); }
	/** From now on they live here. */
	public Person stays(GlobalPos here) { return at(here, guest.map(g -> new Guest(g.host(), g.village(), true, here, g.left(), 0)).orElse(null)); }
	/** Back to the village, for good. */
	public Person goesBack() { return at(village(), null); }
	/** They have waited long enough on the way: back to where they lived before, with the player or in the village. */
	public Person givesUp() { return home.equals(village()) ? goesBack() : stays(home); }
}
