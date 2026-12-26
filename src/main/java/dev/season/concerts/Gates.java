package dev.season.concerts;

import dev.season.api.Away;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.Players;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** What the menus of a ticket gate and of a poster may change. */
final class Gates {
	private Gates() {}

	static void init() {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
			if (!(state.getBlock() instanceof GateBlock)) return true;
			GateBlockEntity g = GateBlock.gate(level, pos, state);
			return g == null || g.ownerless() || g.owns(player.getUUID()) || player.isCreative();
		});
	}

	static GateBlockEntity gate(ServerPlayer p, net.minecraft.core.BlockPos at) { return Net.near(p, at) && p.level().getBlockEntity(at) instanceof GateBlockEntity g ? g : null; }

	static void pay(Msg.GatePay m, ServerPlayer p) {
		GateBlockEntity g = gate(p, m.at());
		if (g == null || p.isSpectator()) return;
		// The owner looks at the menu instead.
		if (g.owns(p.getUUID())) { Net.send(p, new Msg.GateView(m.at(), people(p.level().getServer(), p.getUUID()))); return; }
		String no = g.pay(p, m.seen());
		Tours.say(p, no == null ? "Paid " + Money.text(g.price()) + ". Walk in!" : no, no != null && !no.endsWith("!"));
	}

	private static List<Msg.Person> people(MinecraftServer server, UUID but) {
		return Players.all(server).entrySet().stream().filter(e -> !e.getKey().equals(but)).map(e -> new Msg.Person(e.getKey(), e.getValue())).sorted(Comparator.comparing(Msg.Person::name, String.CASE_INSENSITIVE_ORDER)).limit(200).toList();
	}

	static void set(Msg.GateSet m, ServerPlayer p) {
		GateBlockEntity g = gate(p, m.at());
		if (g == null || !g.owns(p.getUUID()) || Away.is(p)) return;
		if (m.price() < 0 || m.price() > GateBlockEntity.MOST_PRICE) { Tours.say(p, "At most " + Money.text(GateBlockEntity.MOST_PRICE) + ", in case of a typing error.", true); return; }
		String name = Tour.tidy(m.name());
		var known = Players.all(p.level().getServer()).keySet();
		g.set(name.length() > GateBlockEntity.NAME ? name.substring(0, GateBlockEntity.NAME) : name, m.price(), m.guests().stream().distinct().filter(known::contains).toList());
		Tours.say(p, "Saved", false);
	}

	static void poster(Msg.PosterSet m, ServerPlayer p) {
		if (!Net.near(p, m.at()) || !(p.level().getBlockEntity(m.at()) instanceof PosterBlockEntity b) || !b.owns(p.getUUID())) return;
		if (m.tour() == 0 || Tours.BOOK.get(p.level().getServer()).tour(m.tour()).isPresent()) b.tour(m.tour());
	}
}
