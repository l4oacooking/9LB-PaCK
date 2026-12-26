package dev.season.missions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Everything about missions that is saved with the world. */
public final class Book {
	private static final int KEPT = 30;

	/** How a mission ended: done, caught, out of time, no thanks, the hidden thing was found, or it could not go on (nobody's fault). */
	public enum End {
		DONE, BUSTED, LATE, REFUSED, LOST, OFF;
		static final Codec<End> CODEC = Codec.STRING.xmap(s -> { for (End e : values()) if (e.id().equals(s)) return e; return OFF; }, End::id);
		public String id() { return name().toLowerCase(Locale.ROOT); }
	}

	/**
	 * A mission somebody has right now.
	 * @param left ticks left to do it @param planted what they left at the friend's home @param stay ticks it still has to stay there @param base what was there before: chickens, golems, cookies
	 * @param bed where they wake up without the bed they only borrow @param bedKnown false = not looked at yet
	 */
	record Running(String kind, UUID friend, long given, long left, int progress, Optional<GlobalPos> planted, long stay, int base, Optional<ServerPlayer.RespawnConfig> bed, boolean bedKnown) {
		static final Codec<Running> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("kind").forGetter(Running::kind), UUIDUtil.STRING_CODEC.fieldOf("friend").forGetter(Running::friend),
			Codec.LONG.fieldOf("given").forGetter(Running::given), Codec.LONG.fieldOf("left").forGetter(Running::left), Codec.INT.optionalFieldOf("progress", 0).forGetter(Running::progress),
			GlobalPos.CODEC.optionalFieldOf("planted").forGetter(Running::planted), Codec.LONG.optionalFieldOf("stay", 0L).forGetter(Running::stay),
			Codec.INT.optionalFieldOf("base", -1).forGetter(Running::base), ServerPlayer.RespawnConfig.CODEC.optionalFieldOf("bed").forGetter(Running::bed),
			Codec.BOOL.optionalFieldOf("bed_known", false).forGetter(Running::bedKnown)).apply(i, Running::new));
	}

	/** @param by who caught them, or empty */
	public record Past(String kind, String friend, long at, End end, long money, String by) {
		static final Codec<Past> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("kind").forGetter(Past::kind), Codec.STRING.fieldOf("friend").forGetter(Past::friend),
			Codec.LONG.fieldOf("at").forGetter(Past::at), End.CODEC.fieldOf("end").forGetter(Past::end), Codec.LONG.optionalFieldOf("money", 0L).forGetter(Past::money),
			Codec.STRING.optionalFieldOf("by", "").forGetter(Past::by)).apply(i, Past::new));
	}

	/** One player's missions so far, newest first. @param caught others they have caught */
	public record Page(List<Past> past, int done, int busted, int caught, long earned) {
		static final Page EMPTY = new Page(List.of(), 0, 0, 0, 0);
		static final Codec<Page> CODEC = RecordCodecBuilder.create(i -> i.group(Past.CODEC.listOf().optionalFieldOf("past", List.of()).forGetter(Page::past), Codec.INT.optionalFieldOf("done", 0).forGetter(Page::done),
			Codec.INT.optionalFieldOf("busted", 0).forGetter(Page::busted), Codec.INT.optionalFieldOf("caught", 0).forGetter(Page::caught),
			Codec.LONG.optionalFieldOf("earned", 0L).forGetter(Page::earned)).apply(i, Page::new));

		Page with(Past p) {
			List<Past> all = new ArrayList<>(past);
			all.addFirst(p);
			while (all.size() > KEPT) all.removeLast();
			return new Page(List.copyOf(all), done + (p.end == End.DONE ? 1 : 0), busted + (p.end == End.BUSTED ? 1 : 0), caught, earned + p.money);
		}

		Page caughtOne(long money) { return new Page(past, done, busted, caught + 1, earned + money); }

		/** How many missions lie between now and the last one of this kind; -1 = never had it. */
		int ago(Kind k) { for (int i = 0; i < past.size(); i++) if (past.get(i).kind.equals(k.id())) return i; return -1; }
	}

	/** @param next when new missions are given, -1 = not decided yet */
	record All(long next, Map<UUID, Running> running, Map<UUID, Page> pages) {
		static final Codec<All> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.optionalFieldOf("next", -1L).forGetter(All::next),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Running.CODEC).optionalFieldOf("running", Map.of()).forGetter(All::running),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Page.CODEC).optionalFieldOf("pages", Map.of()).forGetter(All::pages)).apply(i, All::new));
	}

	private static final Store<All> ALL = new Store<>("missions", All.CODEC, () -> new All(-1, Map.of(), Map.of()));

	private Book() {}

	static long next(MinecraftServer server) { return ALL.get(server).next; }
	static void next(MinecraftServer server, long at) { All a = ALL.get(server); ALL.set(server, new All(at, a.running, a.pages)); }

	static Map<UUID, Running> running(MinecraftServer server) { return ALL.get(server).running; }
	/** @param r null = they have none any more */
	static void running(MinecraftServer server, UUID player, Running r) {
		All a = ALL.get(server);
		Map<UUID, Running> all = new HashMap<>(a.running);
		if (r == null) all.remove(player); else all.put(player, r);
		ALL.set(server, new All(a.next, all, a.pages));
	}

	public static Page page(MinecraftServer server, UUID player) { return ALL.get(server).pages.getOrDefault(player, Page.EMPTY); }
	static void page(MinecraftServer server, UUID player, Page page) {
		All a = ALL.get(server);
		Map<UUID, Page> all = new HashMap<>(a.pages);
		all.put(player, page);
		ALL.set(server, new All(a.next, a.running, all));
	}
}
