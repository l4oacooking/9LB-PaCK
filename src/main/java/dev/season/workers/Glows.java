package dev.season.workers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Clock;
import dev.season.api.Net;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Ores that workers came upon and left for their customer. Only the customer sees them glow, until the ore is taken out. */
public final class Glows {
	record Glow(GlobalPos at, long since) {
		static final Codec<Glow> CODEC = RecordCodecBuilder.create(i -> i.group(GlobalPos.CODEC.fieldOf("at").forGetter(Glow::at), Codec.LONG.fieldOf("since").forGetter(Glow::since)).apply(i, Glow::new));
	}

	public record Marks(List<GlobalPos> list) implements CustomPacketPayload {
		public static final Type<Marks> TYPE = Net.type("workers_glows");
		static final StreamCodec<RegistryFriendlyByteBuf, Marks> CODEC = StreamCodec.composite(GlobalPos.STREAM_CODEC.apply(ByteBufCodecs.list()), Marks::list, Marks::new);
		@Override public Type<Marks> type() { return TYPE; }
	}

	private static final Store<Map<UUID, List<Glow>>> GLOWS = new Store<>("workers_glows", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Glow.CODEC.listOf()), Map::of);
	/** Older ones are the first to go. So many lights in one place nobody needs. */
	private static final int MOST = 400;
	private static final long LONGEST = 10 * Clock.DAY;
	/** Players whose list has changed. It is sent now and then, not for every single ore. */
	private static final Set<UUID> CHANGED = new HashSet<>();

	private Glows() {}

	static void init() {
		Net.toClient(Marks.TYPE, Marks.CODEC);
		Players.onJoin(Glows::send);
	}

	public static List<GlobalPos> of(MinecraftServer server, UUID player) { return GLOWS.get(server).getOrDefault(player, List.of()).stream().map(Glow::at).toList(); }

	/** True if it was not known yet. */
	static boolean add(ServerLevel level, UUID player, BlockPos pos) {
		MinecraftServer server = level.getServer();
		GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
		List<Glow> mine = new ArrayList<>(GLOWS.get(server).getOrDefault(player, List.of()));
		if (mine.stream().anyMatch(g -> g.at.equals(at))) return false;
		mine.add(new Glow(at, Clock.now(server)));
		while (mine.size() > MOST) mine.removeFirst();
		put(server, player, mine);
		return true;
	}

	private static void put(MinecraftServer server, UUID player, List<Glow> list) {
		Map<UUID, List<Glow>> all = new HashMap<>(GLOWS.get(server));
		if (list.isEmpty()) all.remove(player); else all.put(player, List.copyOf(list));
		GLOWS.set(server, Map.copyOf(all));
		CHANGED.add(player);
	}

	static void forget() { CHANGED.clear(); }

	static void tell(MinecraftServer server) {
		for (UUID id : CHANGED) { ServerPlayer p = Players.online(server, id); if (p != null) send(p); }
		CHANGED.clear();
	}

	private static void send(ServerPlayer p) { Net.send(p, new Marks(of(p.level().getServer(), p.getUUID()))); }

	/** Every few seconds: lights whose ore is gone go out. Where nothing is loaded nothing can have changed. */
	static void check(MinecraftServer server) {
		long now = Clock.now(server);
		for (Map.Entry<UUID, List<Glow>> e : GLOWS.get(server).entrySet()) {
			List<Glow> left = e.getValue().stream().filter(g -> {
				ServerLevel level = server.getLevel(g.at.dimension());
				return level != null && now - g.since < LONGEST && (!level.isLoaded(g.at.pos()) || Rules.treasure(level.getBlockState(g.at.pos())));
			}).toList();
			if (left.size() != e.getValue().size()) put(server, e.getKey(), left);
		}
	}
}
