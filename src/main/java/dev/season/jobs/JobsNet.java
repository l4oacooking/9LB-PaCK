package dev.season.jobs;

import dev.season.api.Net;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;

/** All messages of this part. */
public final class JobsNet {
	private JobsNet() {}

	private static final StreamCodec<io.netty.buffer.ByteBuf, String> NAME = ByteBufCodecs.stringUtf8(200);
	private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);

	// ---- the server tells ----

	private static final StreamCodec<RegistryFriendlyByteBuf, Board.Job> JOB = StreamCodec.composite(ByteBufCodecs.VAR_INT, Board.Job::id, NAME, Board.Job::kind, ByteBufCodecs.VAR_INT, Board.Job::amount,
		ByteBufCodecs.VAR_LONG, Board.Job::progress, ByteBufCodecs.VAR_LONG, Board.Job::pay, ByteBufCodecs.VAR_LONG, Board.Job::left, Board.Job::new);

	/** @param by whose order it is @param bank what the bank pays for one piece now */
	public record OrderView(long id, String by, boolean mine, Item item, int count, int delivered, long pay, double bank) {
		static final StreamCodec<RegistryFriendlyByteBuf, OrderView> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, OrderView::id, NAME, OrderView::by, ByteBufCodecs.BOOL, OrderView::mine, ITEM, OrderView::item,
			ByteBufCodecs.VAR_INT, OrderView::count, ByteBufCodecs.VAR_INT, OrderView::delivered, ByteBufCodecs.VAR_LONG, OrderView::pay, ByteBufCodecs.DOUBLE, OrderView::bank, OrderView::new);
		/** The same sums as on the server. */
		public Order order() { return new Order(id, new UUID(0, 0), "", count, delivered, pay); }
	}

	/** @param twice the next finished job pays double @param soon ticks until the next new job, 0 = none is missing */
	public record State(List<Board.Job> jobs, boolean twice, int done, long soon, List<OrderView> orders, long money) implements CustomPacketPayload {
		public static final Type<State> TYPE = Net.type("jobs_state");
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(JOB.apply(ByteBufCodecs.list()), State::jobs, ByteBufCodecs.BOOL, State::twice, ByteBufCodecs.VAR_INT, State::done, ByteBufCodecs.VAR_LONG, State::soon,
			OrderView.CODEC.apply(ByteBufCodecs.list()), State::orders, ByteBufCodecs.VAR_LONG, State::money, State::new);
		@Override public Type<State> type() { return TYPE; }
	}

	/** One bounty as the reader may see it. @param by empty = nobody says who @param price what it costs the reader to find out, 0 = nothing to find out */
	public record Line(long id, long amount, String by, boolean mine, long left, long price) {
		static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Line::id, ByteBufCodecs.VAR_LONG, Line::amount, NAME, Line::by, ByteBufCodecs.BOOL, Line::mine,
			ByteBufCodecs.VAR_LONG, Line::left, ByteBufCodecs.VAR_LONG, Line::price, Line::new);
	}

	/** Somebody who is wanted, with everything that is on their head. */
	public record Wanted(UUID who, String name, boolean here, List<Line> lines) {
		static final StreamCodec<RegistryFriendlyByteBuf, Wanted> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Wanted::who, NAME, Wanted::name, ByteBufCodecs.BOOL, Wanted::here, Line.CODEC.apply(ByteBufCodecs.list()), Wanted::lines, Wanted::new);
		public long sum() { return lines.stream().mapToLong(Line::amount).sum(); }
		/** Until the last of them is over. */
		public long left() { return lines.stream().mapToLong(Line::left).max().orElse(0); }
	}

	public record Person(UUID who, String name, boolean here) {
		static final StreamCodec<RegistryFriendlyByteBuf, Person> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Person::who, NAME, Person::name, ByteBufCodecs.BOOL, Person::here, Person::new);
	}

	/** @param wanted highest sum first @param people everybody one can put money on */
	public record Heads(List<Wanted> wanted, List<Person> people, long money) implements CustomPacketPayload {
		public static final Type<Heads> TYPE = Net.type("jobs_heads");
		static final StreamCodec<RegistryFriendlyByteBuf, Heads> CODEC = StreamCodec.composite(Wanted.CODEC.apply(ByteBufCodecs.list()), Heads::wanted, Person.CODEC.apply(ByteBufCodecs.list()), Heads::people, ByteBufCodecs.VAR_LONG, Heads::money, Heads::new);
		@Override public Type<Heads> type() { return TYPE; }
	}

	/** What came of it, for the line at the bottom of the menu. @param done the menu may go back to its first page */
	public record Say(String text, boolean bad, boolean done) implements CustomPacketPayload {
		public static final Type<Say> TYPE = Net.type("jobs_say");
		static final StreamCodec<RegistryFriendlyByteBuf, Say> CODEC = StreamCodec.composite(NAME, Say::text, ByteBufCodecs.BOOL, Say::bad, ByteBufCodecs.BOOL, Say::done, Say::new);
		@Override public Type<Say> type() { return TYPE; }
	}

	/** What the bank pays for one piece, for somebody who writes an order. */
	public record Price(Item item, double bank) implements CustomPacketPayload {
		public static final Type<Price> TYPE = Net.type("jobs_price");
		static final StreamCodec<RegistryFriendlyByteBuf, Price> CODEC = StreamCodec.composite(ITEM, Price::item, ByteBufCodecs.DOUBLE, Price::bank, Price::new);
		@Override public Type<Price> type() { return TYPE; }
	}

	// ---- the players ask ----

	/** @param pay what the menu promised; if it is less by now, the server asks again */
	public record HandIn(int id, long pay) implements CustomPacketPayload {
		public static final Type<HandIn> TYPE = Net.type("jobs_hand_in");
		static final StreamCodec<RegistryFriendlyByteBuf, HandIn> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, HandIn::id, ByteBufCodecs.VAR_LONG, HandIn::pay, HandIn::new);
		@Override public Type<HandIn> type() { return TYPE; }
	}

	public record Post(Item item, int count, long pay) implements CustomPacketPayload {
		public static final Type<Post> TYPE = Net.type("jobs_post");
		static final StreamCodec<RegistryFriendlyByteBuf, Post> CODEC = StreamCodec.composite(ITEM, Post::item, ByteBufCodecs.VAR_INT, Post::count, ByteBufCodecs.VAR_LONG, Post::pay, Post::new);
		@Override public Type<Post> type() { return TYPE; }
	}

	public record Bring(long id, int count, long pay) implements CustomPacketPayload {
		public static final Type<Bring> TYPE = Net.type("jobs_bring");
		static final StreamCodec<RegistryFriendlyByteBuf, Bring> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Bring::id, ByteBufCodecs.VAR_INT, Bring::count, ByteBufCodecs.VAR_LONG, Bring::pay, Bring::new);
		@Override public Type<Bring> type() { return TYPE; }
	}

	public record TakeBack(long id) implements CustomPacketPayload {
		public static final Type<TakeBack> TYPE = Net.type("jobs_take_back");
		static final StreamCodec<RegistryFriendlyByteBuf, TakeBack> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, TakeBack::id, TakeBack::new);
		@Override public Type<TakeBack> type() { return TYPE; }
	}

	public record AskPrice(Item item) implements CustomPacketPayload {
		public static final Type<AskPrice> TYPE = Net.type("jobs_ask_price");
		static final StreamCodec<RegistryFriendlyByteBuf, AskPrice> CODEC = StreamCodec.composite(ITEM, AskPrice::item, AskPrice::new);
		@Override public Type<AskPrice> type() { return TYPE; }
	}

	public record PutBounty(UUID target, long amount, boolean secret) implements CustomPacketPayload {
		public static final Type<PutBounty> TYPE = Net.type("jobs_put_bounty");
		static final StreamCodec<RegistryFriendlyByteBuf, PutBounty> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, PutBounty::target, ByteBufCodecs.VAR_LONG, PutBounty::amount, ByteBufCodecs.BOOL, PutBounty::secret, PutBounty::new);
		@Override public Type<PutBounty> type() { return TYPE; }
	}

	public record FindOut(long id, long price) implements CustomPacketPayload {
		public static final Type<FindOut> TYPE = Net.type("jobs_find_out");
		static final StreamCodec<RegistryFriendlyByteBuf, FindOut> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, FindOut::id, ByteBufCodecs.VAR_LONG, FindOut::price, FindOut::new);
		@Override public Type<FindOut> type() { return TYPE; }
	}

	/** @param who empty = always the one with the most money on their head */
	public record PinPoster(BlockPos pos, Optional<UUID> who) implements CustomPacketPayload {
		public static final Type<PinPoster> TYPE = Net.type("jobs_pin_poster");
		static final StreamCodec<RegistryFriendlyByteBuf, PinPoster> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, PinPoster::pos, UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs::optional), PinPoster::who, PinPoster::new);
		@Override public Type<PinPoster> type() { return TYPE; }
	}
}
