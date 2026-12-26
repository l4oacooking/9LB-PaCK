package dev.season.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Notifications on the phone. They slide in at the top of the screen and stay in the phone's list. Use these instead of chat messages. */
public final class Notify {
	private static final int KEPT = 30;

	/** @param app the phone app it belongs to, whose icon is shown and which a click opens */
	public record Notice(String app, String title, String text) {
		static final Codec<Notice> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("app").forGetter(Notice::app), Codec.STRING.fieldOf("title").forGetter(Notice::title),
			Codec.STRING.fieldOf("text").forGetter(Notice::text)).apply(i, Notice::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Notice> STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Notice::app, ByteBufCodecs.STRING_UTF8, Notice::title, ByteBufCodecs.STRING_UTF8, Notice::text, Notice::new);
	}

	/** Newest first. {@code fresh} = this many of them have not been shown yet. */
	public record Notices(List<Notice> list, int fresh) implements CustomPacketPayload {
		public static final Type<Notices> TYPE = Net.type("notices");
		static final StreamCodec<RegistryFriendlyByteBuf, Notices> CODEC = StreamCodec.composite(Notice.STREAM.apply(ByteBufCodecs.list()), Notices::list, ByteBufCodecs.VAR_INT, Notices::fresh, Notices::new);
		@Override public Type<Notices> type() { return TYPE; }
	}

	private record Box(List<Notice> list, int fresh) {
		static final Codec<Box> CODEC = RecordCodecBuilder.create(i -> i.group(Notice.CODEC.listOf().fieldOf("list").forGetter(Box::list), Codec.INT.fieldOf("fresh").forGetter(Box::fresh)).apply(i, Box::new));
	}

	private static final Store<Map<UUID, Box>> BOXES = new Store<>("notices", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Box.CODEC), Map::of);

	private Notify() {}

	public static void init() {
		Net.toClient(Notices.TYPE, Notices.CODEC);
		Players.onJoin(p -> deliver(p.level().getServer(), p));
	}

	public static void send(ServerPlayer player, String app, String title, String text) { send(player.level().getServer(), player.getUUID(), app, title, text); }

	/** Offline players see it when they are back. */
	public static void send(MinecraftServer server, UUID player, String app, String title, String text) {
		Box old = BOXES.get(server).getOrDefault(player, new Box(List.of(), 0));
		List<Notice> list = new ArrayList<>(old.list);
		list.addFirst(new Notice(app, title, text));
		while (list.size() > KEPT) list.removeLast();
		put(server, player, new Box(List.copyOf(list), Math.min(old.fresh + 1, list.size())));
		ServerPlayer p = Players.online(server, player);
		if (p != null) deliver(server, p);
	}

	/** To everybody who is online. */
	public static void all(MinecraftServer server, String app, String title, String text) {
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) send(p, app, title, text);
	}

	private static void deliver(MinecraftServer server, ServerPlayer p) {
		Box box = BOXES.get(server).get(p.getUUID());
		if (box == null) return;
		Net.send(p, new Notices(box.list, box.fresh));
		if (box.fresh > 0) put(server, p.getUUID(), new Box(box.list, 0));
	}

	private static void put(MinecraftServer server, UUID player, Box box) {
		Map<UUID, Box> all = new HashMap<>(BOXES.get(server));
		all.put(player, box);
		BOXES.set(server, all);
	}
}
