package dev.season.bank;

import com.mojang.serialization.Codec;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Store;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

/** Who owes the bank. Nobody comes to collect: money from the bank counter and from shops goes to the loan first. */
public final class Loans {
	private static final Store<Map<UUID, Loan>> LOANS = new Store<>("bank_loans", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Loan.CODEC), Map::of);

	private Loans() {}

	static void init() {
		Money.addKeeper((server, player, amount, source) -> source == Money.Source.BANK || source == Money.Source.SHOP ? keep(server, player, amount) : 0);
		Money.addDebt(Loans::owes);
	}

	/** Or null. */
	static Loan of(MinecraftServer server, UUID player) { return LOANS.get(server).get(player); }
	public static long owes(MinecraftServer server, UUID player) { Loan l = of(server, player); return l == null ? 0 : l.owes(); }
	static long limit(MinecraftServer server, UUID player) { return Loan.limit(Money.account(server, player).made()); }

	private static void set(MinecraftServer server, UUID player, Loan loan) {
		Map<UUID, Loan> all = new HashMap<>(LOANS.get(server));
		if (loan == null || loan.done()) all.remove(player); else all.put(player, loan);
		LOANS.set(server, Map.copyOf(all));
		if (loan != null && loan.done()) Notify.send(server, player, "bank", "Loan paid back", "You owe the bank nothing any more.");
	}

	private static long keep(MinecraftServer server, UUID player, long amount) {
		Loan l = of(server, player);
		if (l == null) return 0;
		long takes = l.takes(amount);
		if (takes > 0) set(server, player, l.paid(takes));
		return takes;
	}

	/** Returns why not, or null if the money is on the account. */
	public static String borrow(MinecraftServer server, UUID player, long amount) {
		if (of(server, player) != null) return "Pay back the loan you have first";
		if (amount <= 0) return "Type how much you need";
		long most = limit(server, player);
		if (amount > most) return "You can borrow up to " + Money.text(most) + ", half of what the bank, jobs and missions paid you";
		set(server, player, Loan.of(Clock.now(server), amount));
		// A gift, so that it neither counts as earned nor goes straight back to the loan.
		Money.earn(server, player, amount, Money.Source.GIFT, "Loan from the bank");
		return null;
	}

	/** Pays back as much as there is. Returns how much that was. */
	public static long payBack(MinecraftServer server, UUID player) {
		Loan l = of(server, player);
		if (l == null) return 0;
		long pay = l.takes(Money.balance(server, player));
		if (pay == 0 || !Money.spend(server, player, pay, "Paid back to the bank")) return 0;
		set(server, player, l.paid(pay));
		return pay;
	}
}
