package dev.season.bank;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Apps;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import dev.season.bank.BankNet.Person;
import dev.season.bank.BankNet.Rate;
import dev.season.bank.BankNet.Say;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The server's side of the app "Bank". */
public final class PhoneBank {
	public static final String APP = "bank";
	private record Sent(UUID to, long amount, int tick) {}
	/** What everybody had when the game day began. */
	private record Morning(long day, Map<UUID, Long> wealth) {
		static final Codec<Morning> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Morning::day), Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).fieldOf("wealth").forGetter(Morning::wealth)).apply(i, Morning::new));
	}
	private static final Store<Morning> MORNING = new Store<>("bank_morning", Morning.CODEC, () -> new Morning(-1, Map.of()));
	private static final Map<UUID, Sent> LAST = new HashMap<>();
	private static int shown = -1;

	private PhoneBank() {}

	static void init() {
		Apps.onOpen(APP, p -> { Net.send(p, account(p)); Net.send(p, board(p.level().getServer())); });
		// Only to the one whose money it is: when somebody else's changes is a secret, too.
		Money.onChange(PhoneBank::push);
	}

	static void closed() { LAST.clear(); }

	private static void push(MinecraftServer server, UUID player) { for (ServerPlayer p : Apps.viewers(server, APP)) if (p.getUUID().equals(player)) Net.send(p, account(p)); }

	/**
	 * Counts everybody's money for the list of the richest, once per game day. With the sums of right now everybody could see who has just paid for a bounty without a name.
	 * Not when somebody looks, or they could choose the moment.
	 */
	public static void morning(MinecraftServer server, long day) {
		if (MORNING.get(server).day == day) return;
		Map<UUID, Long> all = new HashMap<>();
		// What is borrowed does not make anybody rich.
		for (UUID who : Players.all(server).keySet()) all.put(who, Money.wealth(server, who));
		MORNING.set(server, new Morning(day, Map.copyOf(all)));
	}

	/** Prices move slowly by themselves, and at once when somebody sells. */
	static void tick(MinecraftServer server) {
		morning(server, Clock.now(server) / Clock.DAY);
		if (shown == Rates.version && server.getTickCount() % 200 != 0) return;
		shown = Rates.version;
		List<ServerPlayer> viewers = Apps.viewers(server, APP);
		if (viewers.isEmpty()) return;
		BankNet.Board board = board(server);
		for (ServerPlayer p : viewers) { Net.send(p, board); Net.send(p, account(p)); }
	}

	public static BankNet.Account account(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		UUID id = p.getUUID();
		Money.Account a = Money.account(server, id);
		Loan loan = Loans.of(server, id);
		Map<UUID, Long> morning = MORNING.get(server).wealth;
		List<Person> people = new ArrayList<>();
		Players.all(server).forEach((who, name) -> people.add(new Person(who, name, Riches.step(morning.getOrDefault(who, Money.START)), Players.online(server, who) != null)));
		people.sort(Comparator.comparingLong((Person x) -> morning.getOrDefault(x.id(), Money.START)).reversed().thenComparing(Person::name));
		Wish wish = Rates.wish(server);
		long now = Clock.now(server);
		return new BankNet.Account(now, a.balance(), a.earned(), a.history(), loan == null ? 0 : loan.borrowed(), loan == null ? 0 : loan.owes(), Loans.limit(server, id), people,
			wish == null ? "" : wish.thing(), wish == null ? 0 : wish.until() - now);
	}

	static BankNet.Board board(MinecraftServer server) {
		List<Rate> rates = new ArrayList<>();
		for (Thing t : Rates.TABLE.things()) {
			byte[] curve = Rates.curve(server, t);
			boolean usual = true;
			for (byte b : curve) usual &= b == 100;
			if (!usual) rates.add(new Rate(t.id(), Rates.sold(server, t), Rates.depth(server, t), Rates.wanted(server, t), Lot.gone(Rates.lots(server, t), Clock.now(server)), curve));
		}
		return new BankNet.Board(Rates.crowd(server), rates);
	}

	private static void say(ServerPlayer p, String text, boolean bad) { Net.send(p, new Say(text, bad, 0)); }

	public static void send(ServerPlayer p, UUID to, long amount) {
		MinecraftServer server = p.level().getServer();
		UUID me = p.getUUID();
		if (!Teller.may(p)) { say(p, "Not right now", true); return; }
		if (to.equals(me) || !Players.all(server).containsKey(to)) { say(p, "Pick a friend first", true); return; }
		if (amount <= 0) { say(p, "Type how much to send", true); return; }
		if (!Money.has(server, me, amount)) { say(p, "You only have " + Money.text(Money.balance(server, me)), true); return; }
		// A double click is one payment.
		Sent last = LAST.get(me);
		int tick = server.getTickCount();
		if (last != null && last.to.equals(to) && last.amount == amount && tick - last.tick >= 0 && tick - last.tick < 20) return;
		String from = Players.name(server, me), name = Players.name(server, to);
		if (!Money.pay(server, me, to, amount, Money.Source.GIFT, "To " + name, "From " + from)) { say(p, "That did not work", true); return; }
		LAST.put(me, new Sent(to, amount, tick));
		say(p, Money.text(amount) + " sent to " + name, false);
		Notify.send(server, to, APP, from + " sent you " + Money.text(amount), "It is on your account.");
	}

	/** @param amount what to borrow, or 0 = pay back */
	public static void loan(ServerPlayer p, long amount) {
		MinecraftServer server = p.level().getServer();
		if (!Teller.may(p)) { say(p, "Not right now", true); return; }
		if (amount == 0) {
			long paid = Loans.payBack(server, p.getUUID());
			if (paid == 0) say(p, "There is nothing to pay with", true); else say(p, "Paid back " + Money.text(paid), false);
		} else {
			String no = Loans.borrow(server, p.getUUID(), amount);
			if (no != null) say(p, no, true); else say(p, Money.text(amount) + " is on your account", false);
		}
		push(server, p.getUUID());
	}
}
