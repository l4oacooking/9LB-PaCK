package dev.season.contests;

import dev.season.api.Net;
import dev.season.contests.Contest.Kind;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Contest.Past;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** Everything the players' games and the server tell each other about contests. */
public final class Msg {
	private Msg() {}

	// ---- from the server ----

	/** @param entries how many have handed something in @param mine what this player has handed in; without a name = nothing yet */
	public record CategoryView(int id, String name, Mode mode, int entries, EntryView mine) {
		static final StreamCodec<RegistryFriendlyByteBuf, CategoryView> CODEC = StreamCodec.of((b, c) -> { b.writeVarInt(c.id); b.writeUtf(c.name); b.writeEnum(c.mode); b.writeVarInt(c.entries); EntryView.CODEC.encode(b, c.mine); },
			b -> new CategoryView(b.readVarInt(), b.readUtf(), b.readEnum(Mode.class), b.readVarInt(), EntryView.CODEC.decode(b)));
	}

	/** @param own the player may not vote for it */
	public record EntryView(UUID who, String name, String text, ItemStack thing, boolean own) {
		static final UUID NOBODY = new UUID(0, 0);
		public static final EntryView NONE = new EntryView(NOBODY, "", "", ItemStack.EMPTY, false);
		static final StreamCodec<RegistryFriendlyByteBuf, EntryView> CODEC = StreamCodec.of((b, e) -> { UUIDUtil.STREAM_CODEC.encode(b, e.who); b.writeUtf(e.name); b.writeUtf(e.text); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, e.thing); b.writeBoolean(e.own); },
			b -> new EntryView(UUIDUtil.STREAM_CODEC.decode(b), b.readUtf(), b.readUtf(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readBoolean()));
		public boolean there() { return !name.isEmpty(); }
	}

	/** @param tenths the average so far, -1 = none */
	public record SingerView(UUID who, String name, String song, boolean here, int tenths) {
		static final StreamCodec<RegistryFriendlyByteBuf, SingerView> CODEC = StreamCodec.of((b, s) -> { UUIDUtil.STREAM_CODEC.encode(b, s.who); b.writeUtf(s.name); b.writeUtf(s.song); b.writeBoolean(s.here); b.writeVarInt(s.tenths + 1); },
			b -> new SingerView(UUIDUtil.STREAM_CODEC.decode(b), b.readUtf(), b.readUtf(), b.readBoolean(), b.readVarInt() - 1));
	}

	/**
	 * One contest as this player may see it.
	 * @param stamp the moment of the show, sent back with {@link Act#NEXT} @param next what the host's button does, empty = nothing more @param back whether the host can go one picture back @param left ticks until it goes on by itself, 0 = when the host says so
	 * @param mayVote 0 = not now, 1 = yes, 2 = has voted already @param vote what they voted @param slide what is on the screen; null before the show
	 */
	public record View(int id, Kind kind, String title, UUID host, String hostName, boolean hostHere, GlobalPos stage, String stageName, long fee, long pot, List<CategoryView> categories, List<SingerView> singers,
		Script.Beat beat, int round, int stamp, String next, boolean back, int left, int voted, int voters, int mayVote, int vote, List<EntryView> candidates, Slide slide) {
		static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
			b.writeVarInt(v.id); b.writeEnum(v.kind); b.writeUtf(v.title); UUIDUtil.STREAM_CODEC.encode(b, v.host); b.writeUtf(v.hostName); b.writeBoolean(v.hostHere); GlobalPos.STREAM_CODEC.encode(b, v.stage); b.writeUtf(v.stageName);
			b.writeVarLong(v.fee); b.writeVarLong(v.pot); b.writeCollection(v.categories, (x, c) -> CategoryView.CODEC.encode(b, c)); b.writeCollection(v.singers, (x, s) -> SingerView.CODEC.encode(b, s));
			b.writeEnum(v.beat); b.writeVarInt(v.round); b.writeVarInt(v.stamp); b.writeUtf(v.next); b.writeBoolean(v.back); b.writeVarInt(v.left); b.writeVarInt(v.voted); b.writeVarInt(v.voters); b.writeVarInt(v.mayVote); b.writeVarInt(v.vote + 1);
			b.writeCollection(v.candidates, (x, e) -> EntryView.CODEC.encode(b, e)); b.writeBoolean(v.slide != null); if (v.slide != null) Slide.STREAM.encode(b, v.slide);
		}, b -> new View(b.readVarInt(), b.readEnum(Kind.class), b.readUtf(), UUIDUtil.STREAM_CODEC.decode(b), b.readUtf(), b.readBoolean(), GlobalPos.STREAM_CODEC.decode(b), b.readUtf(),
			b.readVarLong(), b.readVarLong(), b.readList(x -> CategoryView.CODEC.decode(b)), b.readList(x -> SingerView.CODEC.decode(b)),
			b.readEnum(Script.Beat.class), b.readVarInt(), b.readVarInt(), b.readUtf(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt() - 1,
			b.readList(x -> EntryView.CODEC.decode(b)), b.readBoolean() ? Slide.STREAM.decode(b) : null));
		public boolean on() { return beat != Script.Beat.PREPARE; }
		public boolean karaoke() { return kind == Kind.KARAOKE; }
	}

	public record StageView(GlobalPos at, String name) {
		static final StreamCodec<RegistryFriendlyByteBuf, StageView> CODEC = StreamCodec.of((b, s) -> { GlobalPos.STREAM_CODEC.encode(b, s.at); b.writeUtf(s.name); }, b -> new StageView(GlobalPos.STREAM_CODEC.decode(b), b.readUtf()));
	}
	public record Person(UUID who, String name) {
		static final StreamCodec<RegistryFriendlyByteBuf, Person> CODEC = StreamCodec.of((b, p) -> { UUIDUtil.STREAM_CODEC.encode(b, p.who); b.writeUtf(p.name); }, b -> new Person(UUIDUtil.STREAM_CODEC.decode(b), b.readUtf()));
	}
	/** @param ago ticks */
	public record PastView(Kind kind, String contest, String category, List<String> who, String text, ItemStack thing, long ago) {
		static final StreamCodec<RegistryFriendlyByteBuf, PastView> CODEC = StreamCodec.of((b, p) -> { b.writeEnum(p.kind); b.writeUtf(p.contest); b.writeUtf(p.category); b.writeCollection(p.who, (x, s) -> x.writeUtf(s)); b.writeUtf(p.text); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.thing); b.writeVarLong(p.ago); },
			b -> new PastView(b.readEnum(Kind.class), b.readUtf(), b.readUtf(), b.readList(x -> x.readUtf()), b.readUtf(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readVarLong()));
	}

	/** Everything the app shows. @param people everybody who has ever played here @param money what the player has */
	public record State(List<View> contests, List<StageView> stages, List<Person> people, List<PastView> past, long money) implements CustomPacketPayload {
		public static final Type<State> TYPE = Net.type("contests_state");
		public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(View.CODEC.apply(ByteBufCodecs.list()), State::contests, StageView.CODEC.apply(ByteBufCodecs.list()), State::stages,
			Person.CODEC.apply(ByteBufCodecs.list()), State::people, PastView.CODEC.apply(ByteBufCodecs.list()), State::past, ByteBufCodecs.VAR_LONG, State::money, State::new);
		@Override public Type<State> type() { return TYPE; }
	}

	/** One line for the player. @param open the contest whose page should open, 0 = stay */
	public record Said(String text, boolean bad, int open) implements CustomPacketPayload {
		public static final Type<Said> TYPE = Net.type("contests_said");
		static final StreamCodec<RegistryFriendlyByteBuf, Said> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Said::text, ByteBufCodecs.BOOL, Said::bad, ByteBufCodecs.VAR_INT, Said::open, Said::new);
		@Override public Type<Said> type() { return TYPE; }
	}

	/** Fireworks over the stage that hurt nobody: only pictures and sounds. */
	public record Party(BlockPos at) implements CustomPacketPayload {
		public static final Type<Party> TYPE = Net.type("contests_party");
		static final StreamCodec<RegistryFriendlyByteBuf, Party> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Party::at, Party::new);
		@Override public Type<Party> type() { return TYPE; }
	}

	// ---- from the players ----

	/** @param categories names and what they are about, only for an awards day */
	public record Open(Kind kind, String title, GlobalPos stage, long fee, List<Wish> categories) implements CustomPacketPayload {
		public static final Type<Open> TYPE = Net.type("contests_open");
		static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of((b, o) -> { b.writeEnum(o.kind); b.writeUtf(o.title, 200); GlobalPos.STREAM_CODEC.encode(b, o.stage); b.writeVarLong(o.fee); Wish.LIST.encode(b, o.categories); },
			b -> new Open(b.readEnum(Kind.class), b.readUtf(200), GlobalPos.STREAM_CODEC.decode(b), b.readVarLong(), Wish.LIST.decode(b)));
		@Override public Type<Open> type() { return TYPE; }
	}
	/** A category somebody wants to have. */
	public record Wish(String name, Mode mode) {
		static final StreamCodec<RegistryFriendlyByteBuf, List<Wish>> LIST = StreamCodec.<RegistryFriendlyByteBuf, Wish>of((b, w) -> { b.writeUtf(w.name, 200); b.writeEnum(w.mode); }, b -> new Wish(b.readUtf(200), b.readEnum(Mode.class))).apply(ByteBufCodecs.list(64));
	}

	public enum Act {
		/** Only for the host. */ START, NEXT, BACK, LATER, OUT, CALL_OFF, ADD_CATEGORY, REMOVE_CATEGORY, MOVE,
		/** For everybody. */ TAKE_OVER, VOTE, SIGN_UP, SIGN_OFF, TAKE_BACK
	}

	/**
	 * One of the buttons.
	 * @param number a category, a vote or the moment of the show @param text a song or the name of a category @param at a stage, for {@link Act#MOVE}
	 * @param who the singer, for {@link Act#LATER} and {@link Act#OUT}: with their place in the list, a double click would hit the next one as well
	 */
	public record Do(int contest, Act act, int number, String text, GlobalPos at, UUID who) implements CustomPacketPayload {
		public static final Type<Do> TYPE = Net.type("contests_do");
		static final GlobalPos NOWHERE = GlobalPos.of(net.minecraft.world.level.Level.OVERWORLD, BlockPos.ZERO);
		static final StreamCodec<RegistryFriendlyByteBuf, Do> CODEC = StreamCodec.of((b, d) -> { b.writeVarInt(d.contest); b.writeEnum(d.act); b.writeVarInt(d.number); b.writeUtf(d.text, 200); GlobalPos.STREAM_CODEC.encode(b, d.at); UUIDUtil.STREAM_CODEC.encode(b, d.who); },
			b -> new Do(b.readVarInt(), b.readEnum(Act.class), b.readVarInt(), b.readUtf(200), GlobalPos.STREAM_CODEC.decode(b), UUIDUtil.STREAM_CODEC.decode(b)));
		public Do(int contest, Act act, int number, String text) { this(contest, act, number, text, NOWHERE, EntryView.NOBODY); }
		public Do(int contest, Act act, UUID singer) { this(contest, act, 0, "", NOWHERE, singer); }
		public Do(int contest, GlobalPos stage) { this(contest, Act.MOVE, 0, "", stage, EntryView.NOBODY); }
		public Do(int contest, Act act) { this(contest, act, 0, ""); }
		@Override public Type<Do> type() { return TYPE; }
	}

	/** @param slot where the thing is in the inventory, {@link #NONE} = without a thing, {@link #KEEP} = the one from before */
	public record HandIn(int contest, int category, UUID who, String text, int slot) implements CustomPacketPayload {
		public static final int NONE = -1, KEEP = -2;
		public static final Type<HandIn> TYPE = Net.type("contests_hand_in");
		static final StreamCodec<RegistryFriendlyByteBuf, HandIn> CODEC = StreamCodec.of((b, h) -> { b.writeVarInt(h.contest); b.writeVarInt(h.category); UUIDUtil.STREAM_CODEC.encode(b, h.who); b.writeUtf(h.text, 400); b.writeInt(h.slot); },
			b -> new HandIn(b.readVarInt(), b.readVarInt(), UUIDUtil.STREAM_CODEC.decode(b), b.readUtf(400), b.readInt()));
		@Override public Type<HandIn> type() { return TYPE; }
	}

	/** Changes a showcase screen or the name of a stage plate. @param text the line below the thing, or the new name */
	public record Block(BlockPos at, What what, String text) implements CustomPacketPayload {
		public enum What { SHOW_HAND, WRITE, CLEAR, NAME }
		public static final Type<Block> TYPE = Net.type("contests_block");
		static final StreamCodec<RegistryFriendlyByteBuf, Block> CODEC = StreamCodec.of((b, m) -> { b.writeBlockPos(m.at); b.writeEnum(m.what); b.writeUtf(m.text, 400); }, b -> new Block(b.readBlockPos(), b.readEnum(What.class), b.readUtf(400)));
		@Override public Type<Block> type() { return TYPE; }
	}

	static void init() {
		Net.toClient(State.TYPE, State.CODEC);
		Net.toClient(Said.TYPE, Said.CODEC);
		Net.toClient(Party.TYPE, Party.CODEC);
		Net.toServer(Open.TYPE, Open.CODEC, (m, p) -> Backstage.reply(p, Backstage.open(p, m.kind, m.title, m.stage, m.fee, m.categories)));
		Net.toServer(Do.TYPE, Do.CODEC, 5, (m, p) -> Backstage.reply(p, Backstage.act(p, m)));
		Net.toServer(HandIn.TYPE, HandIn.CODEC, (m, p) -> Backstage.reply(p, Backstage.handIn(p, m.contest, m.category, m.who, m.text, m.slot)));
		Net.toServer(Block.TYPE, Block.CODEC, Stages::change);
	}

	static PastView view(Past p, List<String> names, long now) { return new PastView(p.kind(), p.contest(), p.win().category(), names, p.win().text(), p.win().thing(), now - p.at()); }
}
