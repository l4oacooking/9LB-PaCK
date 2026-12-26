package dev.season.market;

import dev.season.api.Net;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** All messages of the market. Everything that comes from a player is checked in {@link Stalls} and {@link LicenceDesk}. */
public final class MarketNet {
	public static final String APP = "market";

	private MarketNet() {}

	// ---- from the players ----

	/** For the stall whose stock is open. */
	public record Price(int amount, long price) implements CustomPacketPayload {
		public static final Type<Price> TYPE = Net.type("market_price");
		static final StreamCodec<RegistryFriendlyByteBuf, Price> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Price::amount, ByteBufCodecs.VAR_LONG, Price::price, Price::new);
		@Override public Type<Price> type() { return TYPE; }
	}

	public record Buy(BlockPos at, int revision, int packs) implements CustomPacketPayload {
		public static final Type<Buy> TYPE = Net.type("market_buy");
		static final StreamCodec<RegistryFriendlyByteBuf, Buy> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Buy::at, ByteBufCodecs.INT, Buy::revision, ByteBufCodecs.VAR_INT, Buy::packs, Buy::new);
		@Override public Type<Buy> type() { return TYPE; }
	}

	public enum Act { TAKE, BID, OFFER, DROP_OFFER, ACCEPT, LEND, END_LENDING, GIVE_UP }

	/** @param amount the bid, the asked price, or the price the player was shown */
	public record Paper(Act act, Group group, long amount, Optional<UUID> friend) implements CustomPacketPayload {
		public static final Type<Paper> TYPE = Net.type("market_licence");
		static final StreamCodec<RegistryFriendlyByteBuf, Paper> CODEC = StreamCodec.composite(one(Act.values()), Paper::act, one(Group.values()), Paper::group, ByteBufCodecs.VAR_LONG, Paper::amount, ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), Paper::friend, Paper::new);
		@Override public Type<Paper> type() { return TYPE; }
	}

	/** A number that is none of them throws the player out instead of doing something odd. */
	static <E extends Enum<E>> StreamCodec<io.netty.buffer.ByteBuf, E> one(E[] all) { return ByteBufCodecs.VAR_INT.map(i -> all[i], Enum::ordinal); }

	// ---- to the players ----

	/** What came of a click, shown in the menu that is open. */
	public record Answer(String text, boolean bad) implements CustomPacketPayload {
		public static final Type<Answer> TYPE = Net.type("market_answer");
		static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Answer::text, ByteBufCodecs.BOOL, Answer::bad, Answer::new);
		@Override public Type<Answer> type() { return TYPE; }
	}

	/** Dollars for one piece; 0 = nobody. */
	public record Compare(ItemStack kind, double bank, double other) implements CustomPacketPayload {
		public static final Type<Compare> TYPE = Net.type("market_compare");
		static final StreamCodec<RegistryFriendlyByteBuf, Compare> CODEC = StreamCodec.composite(ItemStack.OPTIONAL_STREAM_CODEC, Compare::kind, ByteBufCodecs.DOUBLE, Compare::bank, ByteBufCodecs.DOUBLE, Compare::other, Compare::new);
		@Override public Type<Compare> type() { return TYPE; }
	}

	/** Everything the app shows. The licences come as they are, only without the offers between others, so both sides work out prices with the same code. */
	public record State(long now, long balance, Map<UUID, String> names, Licences licences, List<Stalls.Entry> stalls) implements CustomPacketPayload {
		public static final Type<State> TYPE = Net.type("market_state");
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, State::now, ByteBufCodecs.VAR_LONG, State::balance,
			ByteBufCodecs.map(HashMap::new, UUIDUtil.STREAM_CODEC, ByteBufCodecs.STRING_UTF8), s -> new HashMap<>(s.names), ByteBufCodecs.fromCodec(LicenceDesk.CODEC), State::licences, Stalls.Entry.STREAM.apply(ByteBufCodecs.list()), State::stalls, State::new);
		@Override public Type<State> type() { return TYPE; }
		public String name(UUID who) { return names.getOrDefault(who, "Somebody"); }
	}

	/** What one player always has to know: offers from friends that wait for an answer (the number on the app's icon), and their money for the menu at a stall. */
	public record Mine(int offers, long balance) implements CustomPacketPayload {
		public static final Type<Mine> TYPE = Net.type("market_mine");
		static final StreamCodec<RegistryFriendlyByteBuf, Mine> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Mine::offers, ByteBufCodecs.VAR_LONG, Mine::balance, Mine::new);
		@Override public Type<Mine> type() { return TYPE; }
	}

	/** The chest that was just opened is the stock of the stall at {@code at}. */
	public record Stock(int menu, BlockPos at) implements CustomPacketPayload {
		public static final Type<Stock> TYPE = Net.type("market_stock");
		static final StreamCodec<RegistryFriendlyByteBuf, Stock> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Stock::menu, BlockPos.STREAM_CODEC, Stock::at, Stock::new);
		@Override public Type<Stock> type() { return TYPE; }
	}

	static void init() {
		Net.toServer(Price.TYPE, Price.CODEC, (m, p) -> {
			String problem = Stalls.price(p, m.amount, m.price);
			Net.send(p, problem == null ? new Answer("Price saved.", false) : new Answer(problem, true));
		});
		Net.toServer(Buy.TYPE, Buy.CODEC, (m, p) -> {
			String problem = Stalls.buy(p, m.at, m.revision, m.packs);
			Net.send(p, problem == null ? new Answer("Here you are!", false) : new Answer(problem, true));
		});
		Net.toServer(Paper.TYPE, Paper.CODEC, (m, p) -> {
			String problem = LicenceDesk.act(p, m);
			if (problem != null) Net.send(p, new Answer(problem, true));
		});
		Net.toClient(Answer.TYPE, Answer.CODEC);
		Net.toClient(Compare.TYPE, Compare.CODEC);
		Net.toClient(State.TYPE, State.CODEC);
		Net.toClient(Mine.TYPE, Mine.CODEC);
		Net.toClient(Stock.TYPE, Stock.CODEC);
	}
}
