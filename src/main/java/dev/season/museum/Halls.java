package dev.season.museum;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.api.MoneyBags;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The museum on the server: where it is, what is on its stands, and who gets what for bringing something new. */
public final class Halls {
	/** Blocks from the desk in every direction. */
	public static final int REACH = 48;
	/** From this pay on a new exhibit is in the newspaper. */
	private static final long BIG = 400;

	/** An exhibit that stands somewhere right now. */
	public record Shown(GlobalPos at, String exhibit, UUID owner) {
		static final Codec<Shown> CODEC = RecordCodecBuilder.create(i -> i.group(GlobalPos.CODEC.fieldOf("at").forGetter(Shown::at), Codec.STRING.fieldOf("exhibit").forGetter(Shown::exhibit), UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Shown::owner)).apply(i, Shown::new));
	}
	/** @param desk empty while the museum has no house @param last where its desk stood last, empty before the first one @param shown everything in the catalogue that stands somewhere in the world, also far from the desk */
	public record Hall(Optional<GlobalPos> desk, Optional<GlobalPos> last, Ledger ledger, List<Shown> shown) {
		static final Hall EMPTY = new Hall(Optional.empty(), Optional.empty(), Ledger.EMPTY, List.of());
		private record Line(String id, UUID who, long at, long pay) {
			static final Codec<Line> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("id").forGetter(Line::id), UUIDUtil.STRING_CODEC.fieldOf("who").forGetter(Line::who), Codec.LONG.fieldOf("at").forGetter(Line::at), Codec.LONG.fieldOf("pay").forGetter(Line::pay)).apply(i, Line::new));
		}
		/** A list, so that the order in which things were found is kept. */
		private static final Codec<Map<String, Ledger.Find>> FINDS = Line.CODEC.listOf().xmap(list -> { Map<String, Ledger.Find> m = new LinkedHashMap<>(); list.forEach(l -> m.putIfAbsent(l.id, new Ledger.Find(l.who, l.at, l.pay))); return m; },
			m -> m.entrySet().stream().map(e -> new Line(e.getKey(), e.getValue().who(), e.getValue().at(), e.getValue().pay())).toList());
		static final Codec<Hall> CODEC = RecordCodecBuilder.create(i -> i.group(GlobalPos.CODEC.optionalFieldOf("desk").forGetter(Hall::desk), GlobalPos.CODEC.optionalFieldOf("last").forGetter(Hall::last), FINDS.optionalFieldOf("finds", Map.of()).forGetter(m -> m.ledger.finds()),
			Codec.INT.optionalFieldOf("reached", 0).forGetter(m -> m.ledger.reached()), Shown.CODEC.listOf().optionalFieldOf("shown", List.of()).forGetter(Hall::shown)).apply(i, (desk, last, finds, reached, shown) -> new Hall(desk, last, new Ledger(finds, reached), shown)));

		Hall with(Ledger l) { return new Hall(desk, last, l, shown); }
		Hall with(List<Shown> s) { return new Hall(desk, last, ledger, List.copyOf(s)); }
		/** Whether a stand at this place belongs to the museum. */
		public boolean has(GlobalPos at) { return desk.isPresent() && near(desk.get(), at); }
		static boolean near(GlobalPos a, GlobalPos b) {
			return a.dimension() == b.dimension() && Math.abs(a.pos().getX() - b.pos().getX()) <= REACH && Math.abs(a.pos().getY() - b.pos().getY()) <= REACH && Math.abs(a.pos().getZ() - b.pos().getZ()) <= REACH;
		}
	}

	private static final Store<Hall> HALL = new Store<>("museum", Hall.CODEC, () -> Hall.EMPTY);
	private static boolean changed;

	private Halls() {}

	public static Hall hall(MinecraftServer server) { return HALL.get(server); }
	private static void set(MinecraftServer server, Hall m) { HALL.set(server, m); changed = true; }
	/** Whoever looks at the museum sees the new state at the end of this tick. */
	static void changed() { changed = true; }

	/** Not a copy of the world for a tournament. */
	static boolean real(Level level) { return !level.dimension().identifier().getNamespace().equals(Season.ID); }
	static int day(MinecraftServer server) { return day(Clock.now(server)); }
	static int day(long at) { return (int) (at / Clock.DAY) + 1; }

	/** Stands that came back with their chunk since the last tick. */
	private static final List<StandEntity> BACK = new ArrayList<>();
	/** Only remembers it: while a chunk is being loaded nobody may ask the world anything. */
	static void loaded(StandEntity stand) { BACK.add(stand); }
	/** After a crash a chunk can be newer than the list of what is shown, and a desk can have been put up while a stand was far away from everybody. Runs every tick. */
	public static void back(MinecraftServer server) {
		if (BACK.isEmpty()) return;
		List<StandEntity> all = List.copyOf(BACK);
		BACK.clear();
		for (StandEntity be : all) back(server, be);
	}
	private static void back(MinecraftServer server, StandEntity be) {
		if (be.isRemoved() || be.item().isEmpty() || be.owner() == null || !(be.getLevel() instanceof ServerLevel level) || level.getServer() != server || !real(level)) return;
		Exhibit e = Kinds.of(be.item(), level.registryAccess());
		if (e == null) return;
		GlobalPos at = GlobalPos.of(level.dimension(), be.getBlockPos());
		Shown mine = new Shown(at, e.id(), be.owner());
		if (!hall(server).shown.contains(mine)) list(server, mine);
		if (hall(server).has(at)) enter(server, mine);
		Ledger.Find first = hall(server).ledger.find(e.id());
		if (first != null && first.who().equals(be.owner()) && !be.plate().first()) be.engrave(plate(server, be.plate().kind(), first));
	}
	private static void list(MinecraftServer server, Shown one) {
		List<Shown> shown = new ArrayList<>(hall(server).shown);
		shown.removeIf(s -> s.at.equals(one.at));
		shown.add(one);
		set(server, hall(server).with(shown));
	}

	static void tick(MinecraftServer server) {
		back(server);
		// A stand can also vanish without telling anybody, like when a world is repaired.
		if (server.getTickCount() % 100 == 70) {
			for (Shown s : hall(server).shown) if (gone(server, s.at)) unlist(server, s.at);
			hall(server).desk.filter(at -> { ServerLevel l = server.getLevel(at.dimension()); return l == null || l.isLoaded(at.pos()) && !l.getBlockState(at.pos()).is(Museum.DESK); }).ifPresent(at -> close(server));
		}
		if (!changed) return;
		changed = false;
		for (ServerPlayer p : Apps.viewers(server, MuseumNet.APP)) Net.send(p, MuseumNet.state(p));
	}
	private static boolean gone(MinecraftServer server, GlobalPos at) {
		ServerLevel level = server.getLevel(at.dimension());
		return level == null || level.isLoaded(at.pos()) && !(level.getBlockEntity(at.pos()) instanceof StandEntity be && !be.item().isEmpty());
	}

	// ---- stands ----

	/** Puts one piece from the hand on an empty stand. Says what came of it, in one sentence for above the hotbar. */
	public static String put(ServerPlayer p, StandEntity stand, ItemStack hand) {
		ServerLevel level = p.level();
		MinecraftServer server = level.getServer();
		if (Away.is(p) || !real(level)) return "Not during a tournament.";
		if (!p.isAlive() || p.isSpectator() || hand.isEmpty() || !stand.item().isEmpty()) return "";
		if (!Net.near(p, stand.getBlockPos())) return "You are too far away.";
		// On a stand nobody else could get at it any more.
		if (MoneyBags.is(hand)) return "Too bulky for a stand.";
		GlobalPos at = GlobalPos.of(level.dimension(), stand.getBlockPos());
		UUID who = p.getUUID();
		String me = Players.name(server, who);
		Exhibit e = Kinds.of(hand, level.registryAccess());
		ItemStack one = hand.consumeAndReturn(1, p);
		// On the stand first: whatever happens next, the thing is safe.
		stand.show(one, who, new StandEntity.Plate(Kinds.light(one), me, false, 0, 0));
		level.playSound(null, at.pos(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1, .9f);
		if (e == null) return "On display. The museum does not collect this kind, so no pay.";
		Shown mine = new Shown(at, e.id(), who);
		list(server, mine);
		Hall m = hall(server);
		if (m.has(at) && !m.ledger.has(e.id())) { enter(server, mine); return "The first one of this world!"; }
		Ledger.Find first = m.ledger.find(e.id());
		if (first != null) {
			boolean my = first.who().equals(who);
			if (my) stand.engrave(plate(server, stand.plate().kind(), first));
			return "On display. " + (my ? "You found the first one" : "The first one was found by " + Players.name(server, first.who())) + " on day " + day(first.at()) + ".";
		}
		return m.desk.isEmpty() ? "On display. There is no museum yet: a museum desk makes one." : "On display, but too far from the museum: at most " + REACH + " blocks.";
	}

	private static StandEntity.Plate plate(MinecraftServer server, ItemStack kind, Ledger.Find f) { return new StandEntity.Plate(kind, Players.name(server, f.who()), true, day(f.at()), f.pay()); }

	/** Writes a new kind into the book and pays whoever brought it. */
	private static void enter(MinecraftServer server, Shown s) {
		Exhibit e = Exhibit.of(s.exhibit);
		Hall m = hall(server);
		if (e == null || m.ledger.has(e.id())) return;
		// Written down before the money goes out, so that nothing can be paid twice.
		set(server, m.with(m.ledger.with(e, s.owner, Clock.now(server))));
		ItemStack kind = Kinds.stack(e, server.registryAccess());
		String what = Kinds.name(kind), who = Players.name(server, s.owner);
		if (!e.variant().isEmpty()) what += " (" + horn(e.variant()) + ")";
		long got = Money.earn(server, s.owner, e.pay(), Money.Source.FOUND, "Museum: the first " + what);
		ServerLevel level = server.getLevel(s.at.dimension());
		if (level != null && level.isLoaded(s.at.pos()) && level.getBlockEntity(s.at.pos()) instanceof StandEntity be && !be.item().isEmpty()) {
			be.engrave(plate(server, be.plate().kind(), hall(server).ledger.find(e.id())));
			BlockPos at = s.at.pos();
			level.playSound(null, at, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, .7f, 1.3f);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + .5, at.getY() + 1.1, at.getZ() + .5, 14, .45, .35, .45, 0);
		}
		Notify.send(server, s.owner, MuseumNet.APP, "New in the museum: " + what, "The first of this world. You get " + Money.text(e.pay()) + (got < e.pay() ? ", " + Money.text(e.pay() - got) + " of it went to your loan." : "."));
		if (e.pay() >= BIG) News.publish(server, "Museum shows the first " + what, who + " brought it. The museum paid " + Money.text(e.pay()) + " for this " + e.rank().title + " piece.", kind);
		milestones(server);
	}

	/** "ponder_goat_horn" becomes "Ponder". */
	public static String horn(String variant) { String s = variant.split("_")[0]; return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

	private static void milestones(MinecraftServer server) {
		for (Ledger.Milestone m : hall(server).ledger.due()) {
			set(server, hall(server).with(hall(server).ledger.paid(m)));
			// Everybody who ever played here, also those who sleep now: the museum belongs to all.
			for (UUID who : Players.all(server).keySet()) {
				Money.earn(server, who, m.pay(), Money.Source.PRIZE, "Museum: " + m.count() + " exhibits");
				Notify.send(server, who, MuseumNet.APP, m.count() + " exhibits in the museum!", "Everybody gets " + Money.text(m.pay()) + ".");
			}
			List<Ledger.Finder> best = hall(server).ledger.finders();
			News.publish(server, m.headline(), "Everybody in town gets " + Money.text(m.pay()) + "." + (best.isEmpty() ? "" : " " + Players.name(server, best.getFirst().who()) + " has found the most so far: " + best.getFirst().kinds() + "."), new ItemStack(Museum.DESK));
		}
	}

	/** Whoever brought it takes it home. Says why not, or null. */
	public static String take(ServerPlayer p, BlockPos pos) {
		if (Away.is(p) || !real(p.level())) return "Not during a tournament.";
		if (p.isSpectator() || !Net.near(p, pos)) return "You are too far away.";
		if (!(p.level().getBlockEntity(pos) instanceof StandEntity be) || be.item().isEmpty()) return "There is nothing on it.";
		if (!be.mine(p)) return "Only whoever brought it can take it back.";
		ItemStack it = be.lift();
		unlist(p.level(), pos);
		Give.to(p, it);
		p.level().playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1, 1);
		return null;
	}

	/** Turns the thing a little. Anybody may, nothing can happen to it. */
	static void turn(ServerPlayer p, BlockPos pos) {
		if (Away.is(p) || !real(p.level()) || p.isSpectator() || !Net.near(p, pos) || !(p.level().getBlockEntity(pos) instanceof StandEntity be) || be.item().isEmpty()) return;
		be.turnOn();
		p.level().playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1, 1);
	}

	static void unlist(ServerLevel level, BlockPos pos) { unlist(level.getServer(), GlobalPos.of(level.dimension(), pos.immutable())); }
	private static void unlist(MinecraftServer server, GlobalPos at) {
		Hall m = hall(server);
		if (m.shown.stream().anyMatch(s -> s.at.equals(at))) set(server, m.with(m.shown.stream().filter(s -> !s.at.equals(at)).toList()));
	}

	// ---- the desk ----

	static void deskPlaced(ServerPlayer p, BlockPos pos) {
		if (Away.is(p) || !real(p.level())) return;
		boolean free = hall(p.level().getServer()).desk.isEmpty();
		if (free) settle(p.level().getServer(), GlobalPos.of(p.level().dimension(), pos.immutable()), p.getUUID());
		p.displayClientMessage(Component.literal(free ? "This is the museum now. Stands within " + REACH + " blocks belong to it." : "There is a museum already. Right-click to move it here."), true);
	}

	/** Moves the museum to this desk. Says why not, or null. */
	public static String moveTo(ServerPlayer p, BlockPos pos) {
		if (Away.is(p) || !real(p.level())) return "Not during a tournament.";
		if (p.isSpectator() || !Net.near(p, pos) || !p.level().getBlockState(pos).is(Museum.DESK)) return "You are too far away.";
		GlobalPos at = GlobalPos.of(p.level().dimension(), pos.immutable());
		if (hall(p.level().getServer()).desk.filter(at::equals).isPresent()) return "This is the museum already.";
		settle(p.level().getServer(), at, p.getUUID());
		return null;
	}

	private static void settle(MinecraftServer server, GlobalPos at, UUID who) {
		Hall old = hall(server);
		set(server, new Hall(Optional.of(at), Optional.of(at), old.ledger, old.shown));
		boolean first = old.last.isEmpty();
		// Whoever only moves the desk around in the same house tells nobody anything new.
		if (first || !Hall.near(old.last.get(), at)) Notify.all(server, MuseumNet.APP, first ? "The town has a museum!" : "The museum has moved", first ? Players.name(server, who) + " opened it. The first one of each kind brings money." : Players.name(server, who) + " moved it to a new house.");
		if (first) News.publish(server, "A museum opens its doors", Players.name(server, who) + " put the desk up. Now it needs things to show: whoever brings the first of a kind gets paid.", new ItemStack(Museum.DESK));
		// What stood here already counts from now on.
		for (Shown s : hall(server).shown) if (hall(server).has(s.at)) enter(server, s);
	}

	static void deskGone(ServerLevel level, BlockPos pos) { if (hall(level.getServer()).desk.filter(GlobalPos.of(level.dimension(), pos)::equals).isPresent()) close(level.getServer()); }
	private static void close(MinecraftServer server) { set(server, new Hall(Optional.empty(), hall(server).last, hall(server).ledger, hall(server).shown)); }

	/** For the tests: an empty museum. */
	public static void forget(MinecraftServer server) { set(server, Hall.EMPTY); }
}
