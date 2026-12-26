package dev.season.bank;

import dev.season.api.Money;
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

/** Every message of the bank. Sums called "worth" are in millionths of a dollar ({@link Curve#DOLLAR}). */
public final class BankNet {
	private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);

	private BankNet() {}

	/** Why the bank does not take something. */
	public enum Why { BUYS, CRAFTED, SPECIAL }

	/** One kind of item in the player's pockets. {@code stackWorth} = what one stack (or all, if less) would bring. */
	public record Line(Item item, int count, Why why, long one, long stackWorth, long allWorth) {
		static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.of((b, l) -> {
			ITEM.encode(b, l.item);
			b.writeVarInt(l.count).writeEnum(l.why).writeVarLong(l.one).writeVarLong(l.stackWorth).writeVarLong(l.allWorth);
		}, b -> new Line(ITEM.decode(b), b.readVarInt(), b.readEnum(Why.class), b.readVarLong(), b.readVarLong(), b.readVarLong()));
	}

	/** Where the price of a thing stands. {@code sold} and {@code depth} are in pieces. {@code curve} is empty at the counter. */
	public record Rate(String thing, double sold, double depth, boolean wanted, long goneIn, byte[] curve) {
		/** One for all, because records compare arrays by identity and the teller only sends what has changed. */
		static final byte[] NONE = {};
		static final StreamCodec<RegistryFriendlyByteBuf, Rate> CODEC = StreamCodec.of((b, r) -> {
			b.writeUtf(r.thing).writeDouble(r.sold).writeDouble(r.depth).writeBoolean(r.wanted);
			b.writeVarLong(r.goneIn).writeByteArray(r.curve);
		}, b -> new Rate(b.readUtf(64), b.readDouble(), b.readDouble(), b.readBoolean(), b.readVarLong(), b.readByteArray(256)));
	}

	/** What a player sees at the counter. {@code open} = show the menu, otherwise only renew it. */
	public record Counter(BlockPos pos, boolean open, List<Line> lines, List<Rate> rates, long everything, long cents, long balance, long owes) implements CustomPacketPayload {
		public static final Type<Counter> TYPE = Net.type("bank_counter");
		static final StreamCodec<RegistryFriendlyByteBuf, Counter> CODEC = StreamCodec.of((b, c) -> {
			b.writeBlockPos(c.pos).writeBoolean(c.open);
			Line.CODEC.apply(ByteBufCodecs.list()).encode(b, c.lines);
			Rate.CODEC.apply(ByteBufCodecs.list()).encode(b, c.rates);
			b.writeVarLong(c.everything).writeVarLong(c.cents).writeVarLong(c.balance).writeVarLong(c.owes);
		}, b -> new Counter(b.readBlockPos(), b.readBoolean(), Line.CODEC.apply(ByteBufCodecs.list(64)).decode(b), Rate.CODEC.apply(ByteBufCodecs.list(64)).decode(b),
			b.readVarLong(), b.readVarLong(), b.readVarLong(), b.readVarLong()));
		@Override public Type<Counter> type() { return TYPE; }
	}

	/** The counter is gone or too far away. */
	public record Shut(BlockPos pos) implements CustomPacketPayload {
		public static final Type<Shut> TYPE = Net.type("bank_shut");
		static final StreamCodec<RegistryFriendlyByteBuf, Shut> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Shut::pos, Shut::new);
		@Override public Type<Shut> type() { return TYPE; }
	}

	/** The player closed the menu. */
	public record Leave(BlockPos pos) implements CustomPacketPayload {
		public static final Type<Leave> TYPE = Net.type("bank_leave");
		static final StreamCodec<RegistryFriendlyByteBuf, Leave> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Leave::pos, Leave::new);
		@Override public Type<Leave> type() { return TYPE; }
	}

	/** Sell a stack ({@code all} = false) or all of an item; no item = everything except rare finds. {@code seen} = the worth the player was shown. */
	public record Sell(BlockPos pos, Optional<Item> item, boolean all, long seen) implements CustomPacketPayload {
		public static final Type<Sell> TYPE = Net.type("bank_sell");
		static final StreamCodec<RegistryFriendlyByteBuf, Sell> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Sell::pos, ITEM.apply(ByteBufCodecs::optional), Sell::item, ByteBufCodecs.BOOL, Sell::all,
			ByteBufCodecs.VAR_LONG, Sell::seen, Sell::new);
		@Override public Type<Sell> type() { return TYPE; }
	}

	/** @param wealth only the step they had reached when the game day began ({@link Riches}); the exact sum is nobody else's business */
	public record Person(UUID id, String name, long wealth, boolean online) {
		static final StreamCodec<RegistryFriendlyByteBuf, Person> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Person::id, ByteBufCodecs.STRING_UTF8, Person::name, ByteBufCodecs.VAR_LONG, Person::wealth,
			ByteBufCodecs.BOOL, Person::online, Person::new);
	}

	/** The player's own account, and everybody they can send money to. {@code borrowed} 0 = no loan. {@code people} are sorted, the richest first. {@code wish} is empty if the bank needs nothing. */
	public record Account(long now, long balance, long earned, List<Money.Entry> history, long borrowed, long owes, long limit, List<Person> people, String wish, long wishLeft) implements CustomPacketPayload {
		public static final Type<Account> TYPE = Net.type("bank_account");
		private static final StreamCodec<RegistryFriendlyByteBuf, Money.Entry> ENTRY = StreamCodec.of((b, e) -> b.writeVarLong(e.at()).writeLong(e.amount()).writeUtf(e.why()), b -> new Money.Entry(b.readVarLong(), b.readLong(), b.readUtf()));
		static final StreamCodec<RegistryFriendlyByteBuf, Account> CODEC = StreamCodec.of((b, a) -> {
			b.writeVarLong(a.now).writeVarLong(a.balance).writeVarLong(a.earned);
			ENTRY.apply(ByteBufCodecs.list()).encode(b, a.history);
			b.writeVarLong(a.borrowed).writeVarLong(a.owes).writeVarLong(a.limit);
			Person.CODEC.apply(ByteBufCodecs.list()).encode(b, a.people);
			b.writeUtf(a.wish).writeVarLong(a.wishLeft);
		}, b -> new Account(b.readVarLong(), b.readVarLong(), b.readVarLong(), ENTRY.apply(ByteBufCodecs.list()).decode(b), b.readVarLong(), b.readVarLong(), b.readVarLong(),
			Person.CODEC.apply(ByteBufCodecs.list()).decode(b), b.readUtf(), b.readVarLong()));
		@Override public Type<Account> type() { return TYPE; }
		/** Whether only time has passed since then. */
		public boolean same(Account then) { return then != null && new Account(then.now, balance, earned, history, borrowed, owes, limit, people, wish, then.wishLeft).equals(then); }
	}

	/** Where all prices stand. A thing that is not in it has its usual price. */
	public record Board(double crowd, List<Rate> rates) implements CustomPacketPayload {
		public static final Type<Board> TYPE = Net.type("bank_board");
		static final StreamCodec<RegistryFriendlyByteBuf, Board> CODEC = StreamCodec.composite(ByteBufCodecs.DOUBLE, Board::crowd, Rate.CODEC.apply(ByteBufCodecs.list()), Board::rates, Board::new);
		@Override public Type<Board> type() { return TYPE; }
	}

	public record Send(UUID to, long amount) implements CustomPacketPayload {
		public static final Type<Send> TYPE = Net.type("bank_send");
		static final StreamCodec<RegistryFriendlyByteBuf, Send> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Send::to, ByteBufCodecs.VAR_LONG, Send::amount, Send::new);
		@Override public Type<Send> type() { return TYPE; }
	}

	/** Borrow so much, or pay back what is owed ({@code amount} 0). */
	public record Borrow(long amount) implements CustomPacketPayload {
		public static final Type<Borrow> TYPE = Net.type("bank_borrow");
		static final StreamCodec<RegistryFriendlyByteBuf, Borrow> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, Borrow::amount, Borrow::new);
		@Override public Type<Borrow> type() { return TYPE; }
	}

	/** The answer to something the player pressed, shown in the open menu. {@code coins} = millionths of a dollar that just came in, 0 = none. */
	public record Say(String text, boolean bad, long coins) implements CustomPacketPayload {
		public static final Type<Say> TYPE = Net.type("bank_say");
		static final StreamCodec<RegistryFriendlyByteBuf, Say> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Say::text, ByteBufCodecs.BOOL, Say::bad, ByteBufCodecs.VAR_LONG, Say::coins, Say::new);
		@Override public Type<Say> type() { return TYPE; }
	}

	static void init() {
		Net.toClient(Counter.TYPE, Counter.CODEC);
		Net.toClient(Shut.TYPE, Shut.CODEC);
		Net.toClient(Account.TYPE, Account.CODEC);
		Net.toClient(Board.TYPE, Board.CODEC);
		Net.toClient(Say.TYPE, Say.CODEC);
		Net.toServer(Leave.TYPE, Leave.CODEC, (m, p) -> Teller.leave(p));
		Net.toServer(Sell.TYPE, Sell.CODEC, (m, p) -> Teller.sell(p, m));
		Net.toServer(Send.TYPE, Send.CODEC, (m, p) -> PhoneBank.send(p, m.to, m.amount));
		Net.toServer(Borrow.TYPE, Borrow.CODEC, (m, p) -> PhoneBank.loan(p, m.amount));
	}
}
