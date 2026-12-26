package dev.season.races;

import com.mojang.serialization.Codec;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import dev.season.races.Route.Plate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** All tracks of the world: building them, changing them, and who may do that. Running on them is {@link Heats}. */
public final class Tracks {
	private static final Store<Map<UUID, Track>> ALL = new Store<>("races_tracks", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Track.CODEC), Map::of);

	/** @param number as in {@link Route#number} */
	record Place(Track track, int number) {}

	private static boolean changed;

	private Tracks() {}

	static void init() {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, extra) -> !(player instanceof ServerPlayer p) || !(state.getBlock() instanceof PlateBlock) || mayBreak(p, pos));
		Apps.onOpen(Races.APP, Tracks::show);
	}

	// ---- the list ----

	public static Map<UUID, Track> all(MinecraftServer server) { return ALL.get(server); }
	public static Track get(MinecraftServer server, UUID id) { return id == null ? null : all(server).get(id); }

	static void put(MinecraftServer server, Track t) {
		Map<UUID, Track> all = new HashMap<>(all(server));
		all.put(t.id(), t);
		ALL.set(server, Map.copyOf(all));
		changed = true;
	}

	/** The track a plate belongs to, or null. */
	static Place at(Level level, BlockPos pos) {
		if (level.getServer() == null) return null;
		for (Track t : all(level.getServer()).values()) {
			if (!t.route().dim().equals(level.dimension())) continue;
			Integer n = t.route().number(pos);
			if (n != null) return new Place(t, n);
		}
		return null;
	}

	/** What a plate is called in a sentence. */
	static String word(int number) { return number == 0 ? "The start" : number < 0 ? "The finish" : "Checkpoint " + number; }

	/** A short line above the hotbar, for what somebody is doing with their hands right now. */
	static void tell(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

	private static void sound(ServerPlayer p, BlockPos pos, boolean good, float pitch) { p.level().playSound(null, pos, good ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, .6f, pitch); }

	/** Close enough to a track to work on it. */
	static boolean there(ServerPlayer p, Route r) { return p.isAlive() && !p.isSpectator() && !Away.is(p) && p.level().dimension().equals(r.dim()) && r.area().contains(p.position()); }

	// ---- building ----

	/** Somebody has put down a plate. A start is the beginning of a new track; the others join the track of the book in the other hand. */
	static void placed(ServerPlayer p, BlockPos pos, BlockState state) {
		if (Away.is(p) || !(state.getBlock() instanceof PlateBlock plate)) return;
		MinecraftServer server = p.level().getServer();
		Place old = at(p.level(), pos);
		// A plate that was lost comes back to its place.
		if (old != null) { number(server, old.track); return; }
		if (plate.kind == PlateBlock.Kind.START) {
			Track t = begin(p, pos, state);
			for (InteractionHand h : InteractionHand.values()) if (p.getItemInHand(h).getItem() instanceof BookItem && get(server, BookItem.track(p.getItemInHand(h))) == null) link(p.getItemInHand(h), t);
			tell(p, "A new track! Now right-click the start with a track book.");
			return;
		}
		for (InteractionHand h : InteractionHand.values()) if (p.getItemInHand(h).getItem() instanceof BookItem) {
			Track t = get(server, BookItem.track(p.getItemInHand(h)));
			if (t != null) { add(p, t, pos, state); return; }
		}
		tell(p, "Now right-click it with your track book.");
	}

	private static Track begin(ServerPlayer p, BlockPos pos, BlockState state) {
		MinecraftServer server = p.level().getServer();
		String first = p.getGameProfile().name() + "'s track", name = first;
		for (int n = 2; taken(server, name, null); n++) name = first + " " + n;
		Track t = Track.fresh(UUID.randomUUID(), name, p.getUUID(), new Route(p.level().dimension(), false, 1, new Plate(pos.immutable(), state.getValue(PlateBlock.FACING), 0), List.of(), Optional.empty()));
		put(server, t);
		return t;
	}

	private static boolean taken(MinecraftServer server, String name, UUID but) { return all(server).values().stream().anyMatch(t -> !t.id().equals(but) && t.name().equalsIgnoreCase(name)); }

	private static void link(ItemStack book, Track t) { book.set(Races.LINK, new BookItem.Link(t.id(), t.name())); }

	/** The book on a plate or a board. */
	static void write(ServerPlayer p, ItemStack book, BlockPos pos, BlockState state) {
		if (Away.is(p) || !Net.near(p, pos)) return;
		MinecraftServer server = p.level().getServer();
		Track mine = get(server, BookItem.track(book));
		if (state.getBlock() instanceof BoardBlock) {
			if (mine == null) { tell(p, "First right-click the start of a track with the book, then the board."); return; }
			if (BoardBlock.entity(p.level(), pos) instanceof BoardEntity b) {
				if (b.owner() != null && !b.owner().equals(p.getUUID())) { tell(p, "This board belongs to " + Players.name(server, b.owner()) + "."); return; }
				b.track(mine.id());
				tell(p, "This board now shows the best times of " + mine.name() + ".");
				sound(p, pos, true, 1.2f);
			}
			return;
		}
		Place here = at(p.level(), pos);
		PlateBlock.Kind kind = ((PlateBlock) state.getBlock()).kind;
		if (here != null) {
			if (!here.track.owner().equals(p.getUUID())) { tell(p, "This plate belongs to " + here.track.name() + " by " + Players.name(server, here.track.owner()) + "."); return; }
			if (here.track == mine) { openBook(p, book); return; }
			if (here.number == 0) {
				link(book, here.track);
				tell(p, "This book is now for " + here.track.name() + ". Go on with the checkpoints in order, then the finish.");
				sound(p, pos, true, 1);
			} else tell(p, "This plate already belongs to your " + here.track.name() + ".");
			return;
		}
		if (kind == PlateBlock.Kind.START) {
			// Its track was given up, or something else than a player has put it there.
			Track t = begin(p, pos, state);
			link(book, t);
			tell(p, "A new track begins here. Go on with the checkpoints in order, then the finish.");
			sound(p, pos, true, 1);
			return;
		}
		if (mine == null) { tell(p, "First right-click the start of your track with the book."); return; }
		add(p, mine, pos, state);
	}

	/** Why the route cannot be changed right now, or nothing. */
	private static String fixed(Track t) {
		if (Heats.busy(t.id())) return "Somebody is racing here right now.";
		return t.locked() ? "It has best times. Start over in the book first." : "";
	}

	private static void add(ServerPlayer p, Track t, BlockPos pos, BlockState state) {
		PlateBlock.Kind kind = ((PlateBlock) state.getBlock()).kind;
		String why = !t.owner().equals(p.getUUID()) ? "This book is for a track of somebody else."
			: !t.route().dim().equals(p.level().dimension()) ? "Your track " + t.name() + " is in another world."
			: !fixed(t).isEmpty() ? fixed(t)
			: kind == PlateBlock.Kind.CHECKPOINT && t.route().checkpoints().size() >= Route.MOST ? "Only two digits fit on a plate, so " + Route.MOST + " checkpoints are the most." : "";
		if (!why.isEmpty()) { tell(p, why); sound(p, pos, false, .8f); return; }
		Plate plate = t.route().fresh(pos, state.getValue(PlateBlock.FACING));
		Track now = t.route(kind == PlateBlock.Kind.FINISH ? t.route().finish(plate) : t.route().add(plate));
		put(p.level().getServer(), now);
		number(p.level().getServer(), now);
		int n = now.route().checkpoints().size();
		tell(p, kind == PlateBlock.Kind.FINISH ? "The finish is set. Use the book in the air to open the track." : "Checkpoint " + n + " of " + now.name());
		sound(p, pos, true, kind == PlateBlock.Kind.FINISH ? 1.8f : Math.min(1.9f, .8f + n * .08f));
	}

	/** Writes the right numbers on all plates of a track that are loaded. The others get theirs when somebody comes by with the book or races. */
	static void number(MinecraftServer server, Track t) { for (int i = 0; i < t.route().checkpoints().size(); i++) number(server, t.route(), t.route().checkpoints().get(i).pos(), i + 1); }

	private static void number(MinecraftServer server, Route r, BlockPos pos, int n) {
		ServerLevel level = server.getLevel(r.dim());
		// Never loads land only for a number.
		if (level == null || !level.isLoaded(pos)) return;
		BlockState s = level.getBlockState(pos);
		if (s.getBlock() instanceof CheckpointBlock && s.getValue(CheckpointBlock.NUMBER) != n) level.setBlock(pos, s.setValue(CheckpointBlock.NUMBER, n), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	// ---- taking away ----

	/** Only the builder may take plates away, and not while somebody could lose something by it. */
	static boolean mayBreak(ServerPlayer p, BlockPos pos) {
		if (Away.is(p)) return true;
		Place here = at(p.level(), pos);
		if (here == null) return true;
		Track t = here.track;
		String why = !t.owner().equals(p.getUUID()) ? "Only " + Players.name(p.level().getServer(), t.owner()) + " can take this away." : !fixed(t).isEmpty() ? fixed(t)
			: here.number == 0 && (!t.route().checkpoints().isEmpty() || t.route().finish().isPresent()) ? "This is the start of a track. Give it up in the book first." : "";
		if (!why.isEmpty()) tell(p, why);
		return why.isEmpty();
	}

	/** A plate is not there any more, for whatever reason. */
	static void gone(ServerLevel level, BlockPos pos) {
		Place here = at(level, pos);
		// With best times it stays in the route; somebody has to put it back.
		if (here == null || !fixed(here.track).isEmpty()) return;
		Track t = here.track;
		if (here.number == 0) {
			if (t.route().checkpoints().isEmpty() && t.route().finish().isEmpty()) remove(level.getServer(), t);
			return;
		}
		Track now = t.route(t.route().without(pos));
		put(level.getServer(), now);
		number(level.getServer(), now);
	}

	private static void remove(MinecraftServer server, Track t) {
		payBack(server, t);
		Map<UUID, Track> all = new HashMap<>(all(server));
		all.remove(t.id());
		ALL.set(server, Map.copyOf(all));
		changed = true;
		for (Plate c : t.route().checkpoints()) number(server, t.route(), c.pos(), 0);
	}

	/** Everybody gets back what they have in the jackpot. The track must be saved without it, or be gone, in the same moment. */
	private static void payBack(MinecraftServer server, Track t) {
		t.jackpot().forEach((who, much) -> {
			Money.earn(server, who, much, Money.Source.REFUND, "Jackpot of " + t.name());
			Notify.send(server, who, Races.APP, t.name(), "The track starts over. You get your " + Money.text(much) + " from the jackpot back.");
		});
	}

	// ---- menus ----

	/** Right-click on a plate with nothing special in the hand. */
	static void press(ServerPlayer p, BlockPos pos, PlateBlock.Kind kind) {
		if (Away.is(p) || p.isSpectator()) return;
		Place here = at(p.level(), pos);
		if (here == null) { tell(p, kind == PlateBlock.Kind.START ? "This start has no track. Right-click it with a track book." : "This plate has no track. Right-click it with a track book."); return; }
		if (here.number == 0) Heats.openStart(p, here.track, true);
		else tell(p, word(here.number) + " of " + here.track.name() + ". The race begins at the start plate.");
	}

	static void openBook(ServerPlayer p, ItemStack book) {
		if (Away.is(p)) return;
		MinecraftServer server = p.level().getServer();
		UUID id = BookItem.track(book);
		Track t = get(server, id);
		if (id == null) { tell(p, "Right-click the start of your track with the book first."); return; }
		if (t == null) { book.remove(Races.LINK); tell(p, "The track of this book is gone. Right-click another start."); return; }
		if (!t.owner().equals(p.getUUID())) { tell(p, "This book is for a track of " + Players.name(server, t.owner()) + "."); return; }
		link(book, t);
		if (!there(p, t.route())) { tell(p, t.name() + " is far away. Go there to change it."); return; }
		Net.send(p, settings(server, t, true, "", false));
	}

	private static RacesNet.Settings settings(MinecraftServer server, Track t, boolean open, String say, boolean bad) {
		List<RacesNet.Stop> stops = new ArrayList<>();
		Route r = t.route();
		stops.add(new RacesNet.Stop(Course.START, r.start().pos(), r.start().reach()));
		for (int i = 0; i < r.checkpoints().size(); i++) stops.add(new RacesNet.Stop(i, r.checkpoints().get(i).pos(), r.checkpoints().get(i).reach()));
		r.finish().ifPresent(f -> stops.add(new RacesNet.Stop(r.checkpoints().size(), f.pos(), f.reach())));
		return new RacesNet.Settings(open, t.id(), t.name(), r.boats(), r.laps(), t.fee(), t.depth(), t.open(), t.proven(), !t.locked(), t.problem(), t.runs(), t.earned(), t.pot(), r.length(), stops, r.finish().isPresent(), say, bad);
	}

	/** A change from the book's menu. Everything in it may be wrong. */
	public static void edit(ServerPlayer p, RacesNet.Edit m) {
		MinecraftServer server = p.level().getServer();
		Track t = get(server, m.track());
		if (t == null) { Net.send(p, RacesNet.Settings.GONE); return; }
		if (!t.owner().equals(p.getUUID()) || !there(p, t.route())) return;
		String why = "";
		Track now = t;
		switch (m.what()) {
			case NAME -> {
				String s = clean(m.text());
				if (s.isEmpty()) why = "A track needs a name."; else if (taken(server, s, t.id())) why = "There is a track with this name already."; else now = t.name(s);
			}
			case FEE -> { if (Heats.busy(t.id())) why = "Somebody is racing here right now."; else { now = t.fee(m.number()); if (t.open() && !now.open()) why = now.problem(); } }
			case DEPTH -> now = t.depth((int) Math.clamp(m.number(), 0, Track.DEEPEST));
			case OPEN -> {
				if (m.number() == 0) now = t.open(false); else if (!t.problem().isEmpty()) why = t.problem(); else now = t.open(true);
			}
			case BOATS, LAPS, UP, DOWN, REACH, TAKE_OUT -> {
				why = fixed(t);
				if (why.isEmpty()) {
					Route r = t.route();
					int i = m.index();
					now = t.route(switch (m.what()) {
						case BOATS -> r.boats(m.number() != 0);
						case LAPS -> r.laps((int) Math.clamp(m.number(), 1, Route.MOST_LAPS));
						case UP -> r.move(i, -1);
						case DOWN -> r.move(i, 1);
						case REACH -> i < Course.START || i > r.checkpoints().size() ? r : r.reach(i, (int) Math.clamp(m.number(), 0, Route.MOST_REACH));
						default -> i < 0 || i > r.checkpoints().size() || i == r.checkpoints().size() && r.finish().isEmpty() ? r : r.without(r.plate(i).pos());
					});
					if (now != t) for (Plate c : r.checkpoints()) if (now.route().number(c.pos()) == null) number(server, r, c.pos(), 0);
				}
			}
			case START_OVER -> {
				if (Heats.busy(t.id())) why = "Somebody is racing here right now."; else { payBack(server, t); now = t.unlocked(); }
			}
			case GIVE_UP -> {
				if (Heats.busy(t.id())) why = "Somebody is racing here right now."; else { remove(server, t); Net.send(p, RacesNet.Settings.GONE); return; }
			}
		}
		if (now != t) { put(server, now); number(server, now); }
		Net.send(p, settings(server, now, false, why, !why.isEmpty()));
	}

	/** What somebody has typed as a name, without signs that change colours or lines. */
	static String clean(String s) {
		StringBuilder b = new StringBuilder();
		s.strip().codePoints().filter(c -> c >= ' ' && c != 127 && c != '\u00a7').limit(Track.LONGEST_NAME).forEach(b::appendCodePoint);
		return b.toString().strip();
	}

	// ---- the app ----

	/** All tracks somebody may see: the open ones and their own. */
	static void show(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		List<RacesNet.Card> cards = new ArrayList<>();
		for (Track t : all(server).values()) {
			boolean mine = t.owner().equals(p.getUUID());
			if (!t.open() && !mine) continue;
			Time first = t.best().isEmpty() ? null : t.best().getFirst(), my = Time.of(t.best(), p.getUUID());
			cards.add(new RacesNet.Card(t.id(), t.name(), Players.name(server, t.owner()), mine, t.open(), t.route().boats(), t.route().laps(), t.route().length(), t.route().checkpoints().size(), t.fee(), t.pot(), t.runs(),
				first == null ? "" : Players.name(server, first.who()), first == null ? 0 : first.ticks(), my == null ? 0 : my.ticks(), t.route().start().pos(), t.route().dim().identifier().getPath(), t.route().dim().equals(p.level().dimension())));
		}
		cards.sort(java.util.Comparator.comparing(RacesNet.Card::runs).reversed().thenComparing(RacesNet.Card::name));
		Net.send(p, new RacesNet.Cards(cards));
	}

	static void touched() { changed = true; }

	static void tick(MinecraftServer server) {
		if (changed && server.getTickCount() % 10 == 0) {
			changed = false;
			for (ServerPlayer p : Apps.viewers(server, Races.APP)) show(p);
		}
		if (server.getTickCount() % 8 == 0) for (ServerPlayer p : server.getPlayerList().getPlayers()) guide(p);
	}

	/** Whoever holds the book sees the way of the track in the air, plate by plate, and how wide every plate counts. Nobody else sees it. */
	private static void guide(ServerPlayer p) {
		ItemStack book = p.getMainHandItem().getItem() instanceof BookItem ? p.getMainHandItem() : p.getOffhandItem();
		if (!(book.getItem() instanceof BookItem)) return;
		Track t = get(p.level().getServer(), BookItem.track(book));
		if (t == null || !t.owner().equals(p.getUUID()) || !there(p, t.route()) || Heats.of(p.getUUID()) != null) return;
		number(p.level().getServer(), t);
		Route r = t.route();
		DustParticleOptions line = new DustParticleOptions(0xf0c860, .8f), edge = new DustParticleOptions(0x6fb7f0, .9f);
		int legs = r.checkpoints().size() + (r.finish().isPresent() || !r.checkpoints().isEmpty() ? 1 : 0), sent = 0;
		Vec3 from = r.start().spot().add(0, .5, 0);
		// The dots run along the way, so one can see its direction.
		double shift = p.level().getServer().getTickCount() % 24 / 24.0;
		for (int i = 0; i < legs; i++) {
			Vec3 to = r.plate(i).spot().add(0, .5, 0);
			double far = from.distanceTo(to);
			for (double d = shift * 1.5; d < far && sent < 160; d += 1.5) {
				Vec3 at = from.lerp(to, d / far);
				if (at.distanceToSqr(p.position()) < 40 * 40) { dot(p, line, at); sent++; }
			}
			from = to;
		}
		for (int i = Course.START; i < legs; i++) {
			Plate plate = r.plate(i);
			if (plate.reach() == 0 || plate.spot().distanceToSqr(p.position()) > 40 * 40) continue;
			AABB z = plate.zone();
			for (double x = z.minX; x <= z.maxX && sent < 320; x++) { dot(p, edge, new Vec3(x, plate.pos().getY() + .3, z.minZ)); dot(p, edge, new Vec3(x, plate.pos().getY() + .3, z.maxZ)); sent += 2; }
			for (double y = z.minZ; y <= z.maxZ && sent < 320; y++) { dot(p, edge, new Vec3(z.minX, plate.pos().getY() + .3, y)); dot(p, edge, new Vec3(z.maxX, plate.pos().getY() + .3, y)); sent += 2; }
		}
	}

	private static void dot(ServerPlayer p, DustParticleOptions what, Vec3 at) { p.level().sendParticles(p, what, false, false, at.x, at.y, at.z, 1, 0, 0, 0, 0); }

	/** Sparks where somebody has just passed. */
	static void sparks(ServerLevel level, Plate plate, boolean finish) {
		Vec3 at = plate.spot();
		level.sendParticles(finish ? ParticleTypes.FIREWORK : ParticleTypes.WAX_ON, at.x, at.y + .4, at.z, finish ? 40 : 14, .5 + plate.reach() * .5, .4, .5 + plate.reach() * .5, finish ? .12 : 1);
	}
}
