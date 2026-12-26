package dev.season.missions;

import dev.season.api.Net;
import dev.season.missions.Book.End;
import dev.season.missions.Book.Past;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The messages of this part. */
public final class MissionsNet {
	public static final int NAME = 24;
	private static final StreamCodec<io.netty.buffer.ByteBuf, String> TEXT = ByteBufCodecs.STRING_UTF8;
	private static final StreamCodec<io.netty.buffer.ByteBuf, Integer> INT = ByteBufCodecs.VAR_INT;
	private static final StreamCodec<io.netty.buffer.ByteBuf, Long> LONG = ByteBufCodecs.VAR_LONG;
	private static final StreamCodec<io.netty.buffer.ByteBuf, Boolean> BOOL = ByteBufCodecs.BOOL;

	private MissionsNet() {}

	// ---- to the players ----

	/** The mission somebody has. The texts are in {@link Kind}. @param planted it is in place and has to stay for {@code stay} ticks @param waiting why the time stands still, or empty */
	public record Task(String kind, UUID friend, String name, long left, int progress, int need, boolean planted, long stay, String waiting) {
		static final StreamCodec<RegistryFriendlyByteBuf, Task> CODEC = StreamCodec.composite(TEXT, Task::kind, UUIDUtil.STREAM_CODEC, Task::friend, TEXT, Task::name, LONG, Task::left, INT, Task::progress, INT, Task::need,
			BOOL, Task::planted, LONG, Task::stay, TEXT, Task::waiting, Task::new);
	}

	private static final StreamCodec<RegistryFriendlyByteBuf, Past> PAST = StreamCodec.composite(TEXT, Past::kind, TEXT, Past::friend, LONG, Past::at, INT.map(i -> End.values()[Math.floorMod(i, End.values().length)], End::ordinal), Past::end,
		LONG, Past::money, TEXT, Past::by, Past::new);

	/** Everything the app shows. Only ever sent to the one it is about. */
	public record State(Optional<Task> task, List<Past> past, int done, int busted, int caught, long earned, int rest, long now) implements CustomPacketPayload {
		public static final Type<State> TYPE = Net.type("missions_state");
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.optional(Task.CODEC), State::task, PAST.apply(ByteBufCodecs.list()), State::past, INT, State::done, INT, State::busted,
			INT, State::caught, LONG, State::earned, INT, State::rest, LONG, State::now, State::new);
		@Override public Type<State> type() { return TYPE; }
	}

	/** A short line that only this player sees. */
	public record Hint(boolean good, String text) implements CustomPacketPayload {
		public static final Type<Hint> TYPE = Net.type("missions_hint");
		static final StreamCodec<RegistryFriendlyByteBuf, Hint> CODEC = StreamCodec.composite(BOOL, Hint::good, TEXT, Hint::text, Hint::new);
		@Override public Type<Hint> type() { return TYPE; }
	}

	/** Somebody's home. @param house what they call it, or empty */
	public record Place(UUID owner, String name, String house, boolean online, Optional<GlobalPos> at) {
		static final StreamCodec<RegistryFriendlyByteBuf, Place> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Place::owner, TEXT, Place::name, TEXT, Place::house, BOOL, Place::online,
			ByteBufCodecs.optional(GlobalPos.STREAM_CODEC), Place::at, Place::new);
	}

	/** All homes, and the town if there is a town stone. */
	public record Map(List<Place> places, Optional<GlobalPos> town, String townName) implements CustomPacketPayload {
		public static final Type<Map> TYPE = Net.type("missions_map");
		static final StreamCodec<RegistryFriendlyByteBuf, Map> CODEC = StreamCodec.composite(Place.CODEC.apply(ByteBufCodecs.list()), Map::places, ByteBufCodecs.optional(GlobalPos.STREAM_CODEC), Map::town, TEXT, Map::townName, Map::new);
		@Override public Type<Map> type() { return TYPE; }
	}

	// ---- to the server ----

	/** The mission key was pressed. @param entity what they point at, -1 = a block */
	public record Press(int entity, Optional<BlockPos> block) implements CustomPacketPayload {
		public static final Type<Press> TYPE = Net.type("missions_press");
		static final StreamCodec<RegistryFriendlyByteBuf, Press> CODEC = StreamCodec.composite(ByteBufCodecs.INT, Press::entity, ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Press::block, Press::new);
		@Override public Type<Press> type() { return TYPE; }
	}

	/** "No thanks." @param kind the mission they saw, so that a late click does not throw away a new one */
	public record Refuse(String kind) implements CustomPacketPayload {
		public static final Type<Refuse> TYPE = Net.type("missions_refuse");
		static final StreamCodec<RegistryFriendlyByteBuf, Refuse> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Refuse::kind, Refuse::new);
		@Override public Type<Refuse> type() { return TYPE; }
	}

	/** Names a home sign or a town stone. For the stone it also makes it the place where people wake up. */
	public record Name(BlockPos pos, String name) implements CustomPacketPayload {
		public static final Type<Name> TYPE = Net.type("missions_name");
		static final StreamCodec<RegistryFriendlyByteBuf, Name> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Name::pos, ByteBufCodecs.stringUtf8(NAME * 4), Name::name, Name::new);
		@Override public Type<Name> type() { return TYPE; }
	}

	/** The owner of a home sign lets others live on this land, or not. */
	public record Open(BlockPos pos, boolean open) implements CustomPacketPayload {
		public static final Type<Open> TYPE = Net.type("missions_open");
		static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::pos, BOOL, Open::open, Open::new);
		@Override public Type<Open> type() { return TYPE; }
	}

	static void init() {
		Net.toClient(State.TYPE, State.CODEC);
		Net.toClient(Hint.TYPE, Hint.CODEC);
		Net.toClient(Map.TYPE, Map.CODEC);
		Net.toServer(Press.TYPE, Press.CODEC, (m, p) -> Agency.press(p, m.entity, m.block));
		Net.toServer(Refuse.TYPE, Refuse.CODEC, (m, p) -> { Run r = Agency.of(p.level().getServer(), p.getUUID()); if (r != null && r.kind.id().equals(m.kind)) Agency.refuse(p); });
		Net.toServer(Name.TYPE, Name.CODEC, (m, p) -> Places.name(p, m.pos, m.name));
		Net.toServer(Open.TYPE, Open.CODEC, (m, p) -> Places.open(p, m.pos, m.open));
	}
}
