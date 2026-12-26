package dev.season.market;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** The server's side of {@link Licences}: saves them, moves the money that belongs to a step and tells everybody who has to know. */
public final class LicenceDesk {
	static final Codec<Group> GROUP = Codec.STRING.comapFlatMap(s -> {
		for (Group g : Group.values()) if (g.name().equals(s)) return DataResult.success(g);
		return DataResult.error(() -> "No such licence: " + s);
	}, Group::name);
	private static final Codec<Set<UUID>> PEOPLE = UUIDUtil.STRING_CODEC.listOf().xmap(Set::copyOf, List::copyOf);
	private static final Codec<Licences.Licence> LICENCE = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Licences.Licence::owner), Codec.LONG.optionalFieldOf("used_at", 0L).forGetter(Licences.Licence::usedAt),
		Codec.BOOL.optionalFieldOf("warned", false).forGetter(Licences.Licence::warned), UUIDUtil.STRING_CODEC.optionalFieldOf("lent").forGetter(Licences.Licence::lent)).apply(i, Licences.Licence::new));
	private static final Codec<Licences.Auction> AUCTION = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("leader").forGetter(Licences.Auction::leader), Codec.LONG.fieldOf("bid").forGetter(Licences.Auction::bid),
		Codec.LONG.fieldOf("ends").forGetter(Licences.Auction::ends), PEOPLE.optionalFieldOf("bidders", Set.of()).forGetter(Licences.Auction::bidders)).apply(i, Licences.Auction::new));
	private static final Codec<Licences.Offer> OFFER = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("to").forGetter(Licences.Offer::to), Codec.LONG.fieldOf("price").forGetter(Licences.Offer::price)).apply(i, Licences.Offer::new));
	public static final Codec<Licences> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.unboundedMap(GROUP, LICENCE).optionalFieldOf("owned", java.util.Map.of()).forGetter(Licences::owned),
		Codec.unboundedMap(GROUP, AUCTION).optionalFieldOf("auctions", java.util.Map.of()).forGetter(Licences::auctions), Codec.unboundedMap(GROUP, OFFER).optionalFieldOf("offers", java.util.Map.of()).forGetter(Licences::offers),
		PEOPLE.optionalFieldOf("free_used", Set.of()).forGetter(Licences::freeUsed), Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("played", java.util.Map.of()).forGetter(Licences::played),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("taken", java.util.Map.of()).forGetter(Licences::taken)).apply(i, Licences::new));

	private static final Store<Licences> STORE = new Store<>("market_licences", CODEC, () -> Licences.NONE);
	/** Something in the app is different; everybody who looks at it gets it at the end of the tick. */
	private static boolean changed;

	private LicenceDesk() {}

	public static Licences state(MinecraftServer server) { return STORE.get(server); }
	static void changed() { changed = true; }
	static String title(Group g) { return "\"" + g.title + "\""; }
	private static ItemStack picture(Group g) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(g.icon))); }

	/** What a player does with a licence in the app. Returns why it did not work, or null. */
	public static String act(ServerPlayer player, MarketNet.Paper m) {
		if (Away.is(player)) return "Not during a tournament.";
		if (!player.isAlive() || player.isSpectator()) return "Not right now.";
		MinecraftServer server = player.level().getServer();
		Licences now = state(server);
		UUID me = player.getUUID(), friend = m.friend().orElse(null);
		if ((m.act() == MarketNet.Act.OFFER || m.act() == MarketNet.Act.LEND) && (friend == null || !Players.all(server).containsKey(friend))) return "Pick a friend.";
		Group g = m.group();
		long time = Clock.now(server);
		return switch (m.act()) {
			case TAKE -> settle(server, me, now.take(me, g, m.amount(), time), "Licence " + title(g) + ", first bid", null);
			case BID -> settle(server, me, now.bid(me, g, m.amount(), time), "Bid for the licence " + title(g), null);
			case OFFER -> settle(server, me, now.offer(me, g, friend, m.amount()), null, null);
			case DROP_OFFER -> settle(server, me, now.dropOffer(me, g), null, null);
			case ACCEPT -> settle(server, me, now.accept(me, g, m.amount()), "Licence " + title(g) + " bought", "Licence " + title(g) + " sold to " + player.getGameProfile().name());
			case LEND -> settle(server, me, now.lend(me, g, friend), null, null);
			case END_LENDING -> settle(server, me, now.endLending(me, g), null, null);
			case GIVE_UP -> settle(server, me, now.giveUp(me, g), null, null);
		};
	}

	/** Money and licence change in one go: first everything is checked, then all of it happens. */
	private static String settle(MinecraftServer server, UUID who, Licences.Step step, String why, String whyTo) {
		if (!step.ok()) return step.problem();
		if (step.cost() > 0 && !(step.payTo() == null ? Money.spend(server, who, step.cost(), why) : Money.pay(server, who, step.payTo(), step.cost(), Money.Source.GIFT, why, whyTo)))
			return "You need " + Money.text(step.cost()) + ".";
		STORE.set(server, step.after());
		for (Licences.Money m : step.back()) Money.earn(server, m.who(), m.amount(), Money.Source.REFUND, "Your bid came back");
		happened(server, step.events());
		return null;
	}

	/** Something was sold with these licences, or a stall was filled. */
	static void used(MinecraftServer server, UUID who, List<Group> groups) {
		Licences l = state(server);
		for (Group g : groups) l = l.used(who, g);
		if (l == state(server)) return;
		STORE.set(server, l);
		changed();
	}

	static void tick(MinecraftServer server) {
		List<ServerPlayer> here = server.getPlayerList().getPlayers();
		if (server.getTickCount() % 20 == 0 && !here.isEmpty()) {
			Licences.Step step = state(server).play(here.stream().filter(p -> !Away.is(p)).map(ServerPlayer::getUUID).toList(), 20).tick(Clock.now(server));
			STORE.set(server, step.after());
			happened(server, step.events());
		}
		if (changed && server.getTickCount() % 5 == 0) {
			changed = false;
			for (ServerPlayer p : Apps.viewers(server, MarketNet.APP)) send(p);
		}
	}

	static void send(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Net.send(p, new MarketNet.State(Clock.now(server), Money.balance(server, p.getUUID()), Players.all(server), state(server).seenBy(p.getUUID()), Stalls.all(server)));
	}

	static void sendMine(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Net.send(p, new MarketNet.Mine((int) state(server).offers().values().stream().filter(o -> o.to().equals(p.getUUID())).count(), Money.balance(server, p.getUUID())));
	}
	static void balance(MinecraftServer server, UUID who) {
		changed();
		ServerPlayer p = Players.online(server, who);
		if (p != null) sendMine(p);
	}

	private static void happened(MinecraftServer server, List<Licences.Event> events) {
		if (events.isEmpty()) return;
		events.forEach(e -> tell(server, e));
		changed();
		server.getPlayerList().getPlayers().forEach(LicenceDesk::sendMine);
		// Stalls open or close with the licence of their owner. The far ones find out when somebody comes near.
		for (Stalls.Entry s : Stalls.all(server)) { StallEntity be = Stalls.loaded(server, s.at()); if (be != null) be.show(); }
	}

	/** Notices show about 30 letters in a line, so what matters comes first. */
	private static void tell(MinecraftServer server, Licences.Event e) {
		String g = e.group().title, q = title(e.group()), who = Players.name(server, e.who()), other = e.other() == null ? "" : Players.name(server, e.other()), sum = Money.text(e.amount());
		switch (e.what()) {
			case TAKEN -> News.publish(server, who + " opens for business", "From today " + who + " holds the licence " + q + ".", picture(e.group()));
			case BIDDING -> others(server, e.who(), "Bidding: " + g, sum + " by " + who + ". " + Clock.text(Licences.BIDDING) + " left.");
			case OUTBID -> note(server, e.who(), "Outbid! Your money is back", g + ": " + sum);
			case WON -> {
				note(server, e.who(), "The licence is yours", g + ", " + sum);
				News.publish(server, who + " wins the bidding", "The licence " + q + " went to " + who + " for " + sum + ".", picture(e.group()));
			}
			case LOST -> note(server, e.who(), "The bidding is over", other + " got " + g + ".");
			case OFFERED -> note(server, e.other(), "An offer from " + who, g + ", " + (e.amount() == 0 ? "a present" : sum));
			case WITHDRAWN -> note(server, e.other(), "Offer taken back", g + ", from " + who);
			case DECLINED -> note(server, e.other(), who + " says no, thanks", g + " stays yours.");
			case SOLD -> {
				note(server, e.who(), e.amount() == 0 ? "Licence given away" : "Licence sold for " + sum, other + " has " + g + " now.");
				News.publish(server, "A licence changes hands", q + " now belongs to " + other + ", it was " + who + "'s before.", picture(e.group()));
			}
			case LENT -> note(server, e.other(), "You may borrow a licence", g + ", from " + who);
			case TAKEN_BACK -> { if (state(server).owned().get(e.group()).owner().equals(e.who())) note(server, e.other(), "Lending is over", g + " is back with " + who + "."); else note(server, e.other(), "Licence returned", g + ", by " + who); }
			case LENDING_OVER -> note(server, e.other(), "Lending is over", g + ": " + who + " let it go.");
			case GIVEN_UP -> others(server, e.who(), "A licence is free", g + ". Who wants it?");
			case WARNED -> note(server, e.who(), "Use your licence soon", g + ": " + Clock.text(e.amount()) + " left");
			case EXPIRED -> {
				note(server, e.who(), "Unused licence is gone", g + " went back.");
				others(server, e.who(), "A licence is free", g + ". Who wants it?");
			}
		}
	}

	private static void note(MinecraftServer server, UUID who, String title, String text) { Notify.send(server, who, MarketNet.APP, title, text); }
	private static void others(MinecraftServer server, UUID but, String title, String text) { for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) if (!p.getUUID().equals(but)) note(server, p.getUUID(), title, text); }
}
