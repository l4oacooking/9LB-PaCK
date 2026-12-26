package dev.season.concerts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Store;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

/**
 * The money of guests who have paid at a ticket gate and are not through yet. It is saved in the same moment as everybody's accounts and not with the gate,
 * so a crash cannot lose or double it. Whoever does not go in gets it back after a while, also if the gate is long gone or in a truck.
 */
public final class Till {
	/** So long a paid ticket waits at the gate. */
	public static final long WAIT = Times.DAY;

	public record Held(UUID gate, UUID player, long amount, long until, String name) {
		static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("gate").forGetter(Held::gate), UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Held::player),
			Codec.LONG.fieldOf("amount").forGetter(Held::amount), Codec.LONG.fieldOf("until").forGetter(Held::until), Codec.STRING.optionalFieldOf("name", "").forGetter(Held::name)).apply(i, Held::new));
	}

	private static final Store<List<Held>> HELD = new Store<>("concerts_till", Held.CODEC.listOf(), List::of);

	private Till() {}

	static void init() { ServerTickEvents.END_SERVER_TICK.register(server -> { if (server.getTickCount() % 20 == 0) giveBackOld(server, Clock.now(server)); }); }

	/** Who has paid at this gate. */
	public static Set<UUID> paid(MinecraftServer server, UUID gate) {
		if (HELD.get(server).isEmpty()) return Set.of();
		Set<UUID> all = new HashSet<>();
		for (Held h : HELD.get(server)) if (h.gate.equals(gate)) all.add(h.player);
		return Set.copyOf(all);
	}

	/** Takes the price from their account and keeps it here. False if they do not have it, or have paid already. */
	static boolean pay(MinecraftServer server, UUID gate, UUID player, long price, String name) {
		if (paid(server, gate).contains(player) || !Money.spend(server, player, price, "Ticket: " + name)) return false;
		List<Held> all = new java.util.ArrayList<>(HELD.get(server));
		all.add(new Held(gate, player, price, Clock.now(server) + WAIT, name));
		HELD.set(server, List.copyOf(all));
		return true;
	}

	/** Takes out everything that fits, so nothing can be handed out twice. */
	private static List<Held> take(MinecraftServer server, Predicate<Held> which) {
		List<Held> all = HELD.get(server), out = all.stream().filter(which).toList();
		if (!out.isEmpty()) HELD.set(server, all.stream().filter(which.negate()).toList());
		return out;
	}

	/** They are through: what they paid leaves the till. 0 if there is nothing for them. */
	static long through(MinecraftServer server, UUID gate, UUID player) { return take(server, h -> h.gate.equals(gate) && h.player.equals(player)).stream().mapToLong(Held::amount).sum(); }

	/** The gate is gone. */
	static void giveBack(MinecraftServer server, UUID gate) {
		for (Held h : take(server, h -> h.gate.equals(gate))) Money.earn(server, h.player, h.amount, Money.Source.REFUND, "Ticket gate is gone: " + h.name);
	}
	public static void giveBackOld(MinecraftServer server, long now) {
		if (HELD.get(server).isEmpty()) return;
		for (Held h : take(server, h -> h.until < now)) {
			Money.earn(server, h.player, h.amount, Money.Source.REFUND, "Did not go in: " + h.name);
			Notify.send(server, h.player, "concerts", Money.text(h.amount) + " back", "You paid at \"" + h.name + "\" but did not go in.");
		}
	}
}
