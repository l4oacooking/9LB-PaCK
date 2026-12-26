package dev.season.concerts;

import dev.season.api.Net;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Everything that travels between the players' games and the server about concerts, gates and trucks. */
public final class Msg {
	private static final StreamCodec<ByteBuf, String> TEXT = ByteBufCodecs.stringUtf8(200);
	private static final StreamCodec<ByteBuf, List<String>> TEXTS = TEXT.apply(ByteBufCodecs.list(200));
	private static final StreamCodec<ByteBuf, List<UUID>> IDS = UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(200));

	private Msg() {}

	// ---- to the server ----

	/** NAME: text, number = design. HERE. CANCEL, END, GO: stop. HOME. DROP: ends the tour. */
	public enum Do { NAME, HERE, CANCEL, END, GO, HOME, DROP }
	public record Act(Do what, int stop, long number, String text) implements CustomPacketPayload {
		public static final Type<Act> TYPE = Net.type("concerts_act");
		static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.idMapper(n -> Do.values()[Math.floorMod(n, Do.values().length)], Do::ordinal), Act::what, ByteBufCodecs.VAR_INT, Act::stop,
			ByteBufCodecs.VAR_LONG, Act::number, TEXT, Act::text, Act::new);
		public Act(Do what, int stop) { this(what, stop, 0, ""); }
		@Override public Type<Act> type() { return TYPE; }
	}

	/** @param seen the price on the button @param had how many tickets one has, so that a double click does not buy two */
	public record Buy(int stop, long seen, int had) implements CustomPacketPayload {
		public static final Type<Buy> TYPE = Net.type("concerts_buy");
		static final StreamCodec<RegistryFriendlyByteBuf, Buy> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Buy::stop, ByteBufCodecs.VAR_LONG, Buy::seen, ByteBufCodecs.VAR_INT, Buy::had, Buy::new);
		@Override public Type<Buy> type() { return TYPE; }
	}

	/** A new stop at the marked place. @param in ticks from now */
	public record Announce(String name, long in, long length, long price) implements CustomPacketPayload {
		public static final Type<Announce> TYPE = Net.type("concerts_announce");
		static final StreamCodec<RegistryFriendlyByteBuf, Announce> CODEC = StreamCodec.composite(TEXT, Announce::name, ByteBufCodecs.VAR_LONG, Announce::in, ByteBufCodecs.VAR_LONG, Announce::length, ByteBufCodecs.VAR_LONG, Announce::price, Announce::new);
		@Override public Type<Announce> type() { return TYPE; }
	}

	/** Which tour a poster shows, 0 = the next concert of all. */
	public record PosterSet(BlockPos at, int tour) implements CustomPacketPayload {
		public static final Type<PosterSet> TYPE = Net.type("concerts_poster");
		static final StreamCodec<RegistryFriendlyByteBuf, PosterSet> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, PosterSet::at, ByteBufCodecs.VAR_INT, PosterSet::tour, PosterSet::new);
		@Override public Type<PosterSet> type() { return TYPE; }
	}

	public record GatePay(BlockPos at, long seen) implements CustomPacketPayload {
		public static final Type<GatePay> TYPE = Net.type("concerts_gate_pay");
		static final StreamCodec<RegistryFriendlyByteBuf, GatePay> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, GatePay::at, ByteBufCodecs.VAR_LONG, GatePay::seen, GatePay::new);
		@Override public Type<GatePay> type() { return TYPE; }
	}
	public record GateSet(BlockPos at, String name, long price, List<UUID> guests) implements CustomPacketPayload {
		public static final Type<GateSet> TYPE = Net.type("concerts_gate_set");
		static final StreamCodec<RegistryFriendlyByteBuf, GateSet> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, GateSet::at, TEXT, GateSet::name, ByteBufCodecs.VAR_LONG, GateSet::price, IDS, GateSet::guests, GateSet::new);
		@Override public Type<GateSet> type() { return TYPE; }
	}

	/** Packs the area between two corners. @param really false = only look what would happen */
	public record Pack(boolean really, BlockPos a, BlockPos b, String name) implements CustomPacketPayload {
		public static final Type<Pack> TYPE = Net.type("concerts_pack");
		static final StreamCodec<RegistryFriendlyByteBuf, Pack> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Pack::really, BlockPos.STREAM_CODEC, Pack::a, BlockPos.STREAM_CODEC, Pack::b, TEXT, Pack::name, Pack::new);
		@Override public Type<Pack> type() { return TYPE; }
	}
	/** Unfolds the load of the truck in the hand. @param corner the lowest one after turning */
	public record Unfold(boolean really, UUID load, BlockPos corner, int turns) implements CustomPacketPayload {
		public static final Type<Unfold> TYPE = Net.type("concerts_unfold");
		static final StreamCodec<RegistryFriendlyByteBuf, Unfold> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Unfold::really, UUIDUtil.STREAM_CODEC, Unfold::load, BlockPos.STREAM_CODEC, Unfold::corner, ByteBufCodecs.VAR_INT, Unfold::turns, Unfold::new);
		@Override public Type<Unfold> type() { return TYPE; }
	}
	/** SHAPE: which blocks it covers, for the outline. RELOAD: put it into the empty truck I carry. */
	public record LoadAsk(UUID load, boolean reload) implements CustomPacketPayload {
		public static final Type<LoadAsk> TYPE = Net.type("concerts_load");
		static final StreamCodec<RegistryFriendlyByteBuf, LoadAsk> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, LoadAsk::load, ByteBufCodecs.BOOL, LoadAsk::reload, LoadAsk::new);
		@Override public Type<LoadAsk> type() { return TYPE; }
	}

	// ---- to the players ----

	/** @param mine tickets this player can still use @param been they have used one @param income only for the host, else 0 */
	public record StopView(int id, String name, String where, long at, long begun, long length, long price, Tour.State state, int sold, int mine, boolean been, long income) {
		static final StreamCodec<ByteBuf, StopView> CODEC = StreamCodec.of((b, s) -> {
			ByteBufCodecs.VAR_INT.encode(b, s.id); TEXT.encode(b, s.name); TEXT.encode(b, s.where);
			b.writeLong(s.at).writeLong(s.begun).writeLong(s.length).writeLong(s.price).writeByte(s.state.ordinal()).writeInt(s.sold).writeInt(s.mine).writeBoolean(s.been).writeLong(s.income);
		}, b -> new StopView(ByteBufCodecs.VAR_INT.decode(b), TEXT.decode(b), TEXT.decode(b), b.readLong(), b.readLong(), b.readLong(), b.readLong(), Tour.State.values()[Math.floorMod(b.readByte(), Tour.State.values().length)],
			b.readInt(), b.readInt(), b.readBoolean(), b.readLong()));
		public boolean open() { return state == Tour.State.PLANNED || state == Tour.State.ON; }
		public boolean doors(long now) { return state == Tour.State.ON || state == Tour.State.PLANNED && now >= at; }
	}
	/** @param here the marked place for the next stop, "" = none; only for the host @param active more can be added to it, or there are concerts ahead */
	public record TourView(int id, UUID host, String hostName, String name, int design, String here, boolean active, List<StopView> stops) {
		static final StreamCodec<ByteBuf, TourView> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, TourView::id, UUIDUtil.STREAM_CODEC, TourView::host, TEXT, TourView::hostName, TEXT, TourView::name,
			ByteBufCodecs.VAR_INT, TourView::design, TEXT, TourView::here, ByteBufCodecs.BOOL, TourView::active, StopView.CODEC.apply(ByteBufCodecs.list()), TourView::stops, TourView::new);
		/** Concerts to come or on right now. */
		public boolean ahead() { return stops.stream().anyMatch(StopView::open); }
	}
	/** One's own packed stage. @param carried its truck is in one's pockets @param busy not certain on disk yet */
	public record LoadView(UUID id, String name, String size, int blocks, long at, boolean carried, boolean busy) {
		static final StreamCodec<ByteBuf, LoadView> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, LoadView::id, TEXT, LoadView::name, TEXT, LoadView::size, ByteBufCodecs.VAR_INT, LoadView::blocks,
			ByteBufCodecs.VAR_LONG, LoadView::at, ByteBufCodecs.BOOL, LoadView::carried, ByteBufCodecs.BOOL, LoadView::busy, LoadView::new);
	}
	/** Everything a player may know. @param away the concert they went to, 0 = none @param until the clock when "Home" ends, {@link Long#MAX_VALUE} = the show is on */
	public record State(long now, List<TourView> tours, int away, String stage, long until, List<LoadView> loads) implements CustomPacketPayload {
		public static final Type<State> TYPE = Net.type("concerts_state");
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, State::now, TourView.CODEC.apply(ByteBufCodecs.list()), State::tours, ByteBufCodecs.VAR_INT, State::away,
			TEXT, State::stage, ByteBufCodecs.VAR_LONG, State::until, LoadView.CODEC.apply(ByteBufCodecs.list()), State::loads, State::new);
		@Override public Type<State> type() { return TYPE; }
	}

	/** An answer, shown at the bottom of the open menu, or above the hotbar if there is none. */
	public record Said(String text, boolean bad) implements CustomPacketPayload {
		public static final Type<Said> TYPE = Net.type("concerts_said");
		static final StreamCodec<RegistryFriendlyByteBuf, Said> CODEC = StreamCodec.composite(TEXT, Said::text, ByteBufCodecs.BOOL, Said::bad, Said::new);
		@Override public Type<Said> type() { return TYPE; }
	}

	/** For the owner's menu of a gate. The rest is in the gate itself. */
	public record Person(UUID id, String name) {
		static final StreamCodec<ByteBuf, Person> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Person::id, TEXT, Person::name, Person::new);
	}
	public record GateView(BlockPos at, List<Person> people) implements CustomPacketPayload {
		public static final Type<GateView> TYPE = Net.type("concerts_gate");
		static final StreamCodec<RegistryFriendlyByteBuf, GateView> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, GateView::at, Person.CODEC.apply(ByteBufCodecs.list()), GateView::people, GateView::new);
		@Override public Type<GateView> type() { return TYPE; }
	}

	/** What a truck would do or has done. @param marks blocks that make trouble */
	public record Report(boolean pack, boolean done, List<String> problems, List<String> notes, List<BlockPos> marks, int blocks, int contents) implements CustomPacketPayload {
		public static final Type<Report> TYPE = Net.type("concerts_report");
		static final StreamCodec<RegistryFriendlyByteBuf, Report> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Report::pack, ByteBufCodecs.BOOL, Report::done, TEXTS, Report::problems, TEXTS, Report::notes,
			BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(200)), Report::marks, ByteBufCodecs.VAR_INT, Report::blocks, ByteBufCodecs.VAR_INT, Report::contents, Report::new);
		@Override public Type<Report> type() { return TYPE; }
	}
	/** Six numbers per box, see {@link Boxes#flat}. */
	public record Shape(UUID load, int w, int h, int d, List<Integer> boxes) implements CustomPacketPayload {
		public static final Type<Shape> TYPE = Net.type("concerts_shape");
		static final StreamCodec<RegistryFriendlyByteBuf, Shape> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Shape::load, ByteBufCodecs.VAR_INT, Shape::w, ByteBufCodecs.VAR_INT, Shape::h, ByteBufCodecs.VAR_INT, Shape::d,
			ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(20000)), Shape::boxes, Shape::new);
		@Override public Type<Shape> type() { return TYPE; }
	}

	/** A text from the world, like a block's name, that fits into a message. */
	static String cut(String s) { return s.length() > 190 ? s.substring(0, 190) : s; }

	static void init() {
		Net.toClient(State.TYPE, State.CODEC);
		Net.toClient(Said.TYPE, Said.CODEC);
		Net.toClient(GateView.TYPE, GateView.CODEC);
		Net.toClient(Report.TYPE, Report.CODEC);
		Net.toClient(Shape.TYPE, Shape.CODEC);
		Net.toServer(Act.TYPE, Act.CODEC, Tours::act);
		Net.toServer(Buy.TYPE, Buy.CODEC, Tours::buy);
		Net.toServer(Announce.TYPE, Announce.CODEC, Tours::announce);
		Net.toServer(PosterSet.TYPE, PosterSet.CODEC, Gates::poster);
		Net.toServer(GatePay.TYPE, GatePay.CODEC, Gates::pay);
		Net.toServer(GateSet.TYPE, GateSet.CODEC, Gates::set);
		Net.toServer(Pack.TYPE, Pack.CODEC, 10, Trucks::pack);
		Net.toServer(Unfold.TYPE, Unfold.CODEC, 10, Trucks::unfold);
		Net.toServer(LoadAsk.TYPE, LoadAsk.CODEC, Trucks::load);
	}
}
