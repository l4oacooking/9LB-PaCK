package dev.season.museum;

import com.mojang.serialization.Codec;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Prices;
import dev.season.api.Store;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Treasure hunts on the server: burying, drawing the map, and who may open which chest. */
public final class Hunts {
	public static final int TITLE = 28, RIDDLE = 220;
	/** Hunts that are over and still kept, for the app and for old maps. Open ones are never forgotten. */
	private static final int FOUND = 100, TAKEN_BACK = 60;
	/** How far the X is at most from the middle of the map, in squares. Nobody should have to look only at the middle. */
	private static final int ASIDE = 12;

	private static final Store<List<Hunt>> HUNTS = new Store<>("museum_hunts", Hunt.CODEC.listOf(), List::of);
	/** The drawn land of each hunt, on its own because it is large and never changes. */
	static final Codec<Map<Integer, byte[]>> LANDS_CODEC = Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Codec.BYTE_BUFFER.xmap(Hunts::bytes, ByteBuffer::wrap));
	private static final Store<Map<Integer, byte[]>> LANDS = new Store<>("museum_lands", LANDS_CODEC, Map::of);

	private Hunts() {}

	private static byte[] bytes(ByteBuffer b) { byte[] out = new byte[b.remaining()]; b.duplicate().get(out); return out; }

	/** Newest first. */
	public static List<Hunt> all(MinecraftServer server) { return HUNTS.get(server); }
	/** The hunt with this number, or null. */
	public static Hunt get(MinecraftServer server, int id) { return HUNTS.get(server).stream().filter(h -> h.id() == id).findFirst().orElse(null); }

	/** What the map of this hunt shows. */
	public static Land land(MinecraftServer server, int id) { return Land.unpack(LANDS.get(server).getOrDefault(id, new byte[0])); }

	private static void put(MinecraftServer server, Hunt h) {
		List<Hunt> more = new ArrayList<>(HUNTS.get(server));
		int i = 0;
		while (i < more.size() && more.get(i).id() != h.id()) i++;
		if (i < more.size()) more.set(i, h); else more.addFirst(h);
		List<Hunt> all = Hunt.trimmed(more, FOUND, TAKEN_BACK);
		HUNTS.set(server, all);
		Map<Integer, byte[]> lands = LANDS.get(server);
		if (lands.keySet().stream().anyMatch(id -> all.stream().noneMatch(x -> x.id() == id))) {
			Map<Integer, byte[]> less = new HashMap<>(lands);
			less.keySet().removeIf(id -> all.stream().noneMatch(x -> x.id() == id));
			LANDS.set(server, Map.copyOf(less));
		}
		Halls.changed();
	}

	// ---- burying ----

	/** Locks the chest whose contents the player has open and draws the map for it. Says why not, or null. */
	public static String bury(ServerPlayer p, String title, String riddle, boolean town) {
		if (Away.is(p) || !Halls.real(p.level())) return "Not during a tournament.";
		if (!(p.containerMenu instanceof TreasureMenu m) || m.chest() == null || !m.stillValid(p)) return "Go to your chest first.";
		TreasureEntity be = m.chest();
		ServerLevel level = p.level();
		MinecraftServer server = level.getServer();
		if (be.stock().isEmpty()) return "Put a treasure into it first.";
		if (level.dimensionType().hasCeiling()) return "Nobody can draw a map under this roof. Bury it where there is a sky.";
		BlockPos at = be.getBlockPos();
		// Not simply the next number: after a crash that one could be on an old map already, which would then open this chest.
		int id;
		do id = 1 + level.getRandom().nextInt(Integer.MAX_VALUE - 1); while (get(server, id) != null);
		String me = Players.name(server, p.getUUID()), name = Words.tidy(title, TITLE, false);
		if (name.isEmpty()) name = me + "'s treasure";
		// The chest is somewhere near the middle, but where exactly is luck.
		Random dice = new Random(at.asLong() * 31 + id);
		int half = Land.SIZE / 2 * Land.STEP, x0 = at.getX() - half + (dice.nextInt(2 * ASIDE + 1) - ASIDE) * Land.STEP, z0 = at.getZ() - half + (dice.nextInt(2 * ASIDE + 1) - ASIDE) * Land.STEP;
		Land land = Surveyor.land(level, x0, z0);
		GlobalPos spawn = server.getRespawnData().globalPos();
		boolean way = town && spawn.dimension() == level.dimension();
		double dx = at.getX() - spawn.pos().getX(), dz = at.getZ() - spawn.pos().getZ();
		Sketch.Mark mark = new Sketch.Mark((at.getX() + .5 - x0) / Land.STEP, (at.getZ() + .5 - z0) / Land.STEP, way && Math.hypot(dx, dz) >= 24, way ? (spawn.pos().getX() + .5 - x0) / Land.STEP : 0, way ? (spawn.pos().getZ() + .5 - z0) / Land.STEP : 0);
		Hunt h = new Hunt(id, p.getUUID(), GlobalPos.of(level.dimension(), at.immutable()), name, Words.tidy(riddle, RIDDLE, true), Clock.now(server), Surveyor.depth(level, at), way ? Words.walk(dx, dz) : "", mark, Hunt.State.OPEN, Optional.empty(), List.of(p.getUUID()));
		Map<Integer, byte[]> lands = new HashMap<>(LANDS.get(server));
		lands.put(id, land.pack());
		LANDS.set(server, Map.copyOf(lands));
		put(server, h);
		be.lock(id);
		p.closeContainer();
		Give.to(p, map(h, me));
		level.playSound(null, at, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1, .8f);
		level.playSound(null, p.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1, 1);
		Net.send(p, picture(server, h));
		Notify.send(p, MuseumNet.APP, "\"" + name + "\" is locked", "Cover it up. Then sell the map or give it away.");
		return null;
	}

	private static ItemStack map(Hunt h, String by) {
		ItemStack map = new ItemStack(Museum.TREASURE_MAP);
		map.set(Museum.MAP, new TreasureMapItem.Paper(h.id(), h.title(), by));
		return map;
	}

	private static MuseumNet.Picture picture(MinecraftServer server, Hunt h) {
		return new MuseumNet.Picture(h.id(), h.title(), Players.name(server, h.by()), h.riddle(), LANDS.get(server).getOrDefault(h.id(), new byte[0]), h.mark(), h.depth(), h.walk(), h.state(),
			h.found().map(f -> Players.name(server, f.who())).orElse(""), Halls.day(h.since()), h.found().map(f -> Halls.day(f.at())).orElse(0));
	}

	// ---- looking and finding ----

	static int number(ItemStack stack) { TreasureMapItem.Paper p = stack.is(Museum.TREASURE_MAP) ? stack.get(Museum.MAP) : null; return p == null ? 0 : p.hunt(); }
	public static boolean holds(Player p, int hunt) { if (hunt > 0) for (ItemStack s : p.getInventory()) if (number(s) == hunt) return true; return false; }

	/** Somebody unfolds a map: from their hand, or one on a stand. */
	static void look(ServerPlayer p, ItemStack stack) {
		MinecraftServer server = p.level().getServer();
		int id = number(stack);
		Hunt h = id == 0 ? null : get(server, id);
		if (h == null) { p.displayClientMessage(Component.literal(id == 0 ? "Empty paper. Fill a treasure chest, and it draws a map for you." : "The ink has faded. This hunt was over long ago."), true); return; }
		if (h.open() && !h.seen().contains(p.getUUID())) put(server, h = h.seenBy(p.getUUID()));
		p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, .8f);
		Net.send(p, picture(server, h));
	}
	static void read(ServerPlayer p, BlockPos stand) { if (!p.isSpectator() && Net.near(p, stand) && p.level().getBlockEntity(stand) instanceof StandEntity be && number(be.item()) > 0) look(p, be.item()); }

	/** A right-click on a treasure chest. */
	static void use(ServerPlayer p, TreasureEntity be) {
		if (Away.is(p) || !Halls.real(p.level()) || p.isSpectator()) return;
		// Placed by a command or a machine: whoever comes first may have it.
		if (be.owner() == null) be.setOwner(p.getUUID(), p.getGameProfile().name());
		if (be.hunt() == 0) { if (be.mine(p)) open(p, be, ""); else locked(p, be, "This is " + be.ownerName() + "'s treasure chest."); return; }
		// The owner's own menu is opened by their game, see TreasureBlock.
		if (be.mine(p)) return;
		if (!holds(p, be.hunt())) { locked(p, be, "Locked. Only its treasure map opens it."); return; }
		Hunt h = get(p.level().getServer(), be.hunt());
		if (h == null || !h.fits(GlobalPos.of(p.level().dimension(), be.getBlockPos()))) { locked(p, be, "This hunt is over. Only " + be.ownerName() + " can open it now."); return; }
		found(p, be, h);
	}
	private static void locked(ServerPlayer p, TreasureEntity be, String why) {
		p.level().playSound(null, be.getBlockPos(), SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1, 1);
		p.displayClientMessage(Component.literal(why), true);
	}
	/** @param from who had hidden it, or empty */
	private static void open(ServerPlayer p, TreasureEntity be, String from) {
		p.openMenu(new SimpleMenuProvider((id, bag, who) -> new TreasureMenu(id, bag, be), Component.literal("Treasure chest"))).ifPresent(id -> Net.send(p, new MuseumNet.Chest(id, be.getBlockPos(), from)));
	}

	/** The great moment: chest and contents belong to the finder from now on. They take the things out themselves, so nothing falls into a cave. */
	private static void found(ServerPlayer p, TreasureEntity be, Hunt h) {
		ServerLevel level = p.level();
		MinecraftServer server = level.getServer();
		UUID hider = be.owner();
		String me = Players.name(server, p.getUUID()), him = Players.name(server, hider);
		be.unlock(p.getUUID(), p.getGameProfile().name());
		List<ItemStack> things = best(be);
		put(server, h.found(new Hunt.Found(p.getUUID(), Clock.now(server), things)));
		String what = things.isEmpty() ? "It was empty." : "Inside: " + list(things) + ".", after = Clock.text(Math.max(0, Clock.now(server) - h.since()));
		Notify.send(server, hider, MuseumNet.APP, me + " found your treasure", "\"" + h.title() + "\" lay in the ground for " + after + ".");
		for (UUID who : h.seen()) if (!who.equals(hider) && !who.equals(p.getUUID())) Notify.send(server, who, MuseumNet.APP, "\"" + h.title() + "\" is found", me + " was faster than everybody.");
		News.publish(server, me + " digs up a treasure", him + " had buried \"" + h.title() + "\" " + after + " ago. " + what, things.isEmpty() ? new ItemStack(Museum.CHEST) : things.getFirst());
		BlockPos at = be.getBlockPos();
		level.playSound(null, at, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1, .7f);
		level.playSound(null, at, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, .6f, 1);
		level.sendParticles(ParticleTypes.WAX_ON, at.getX() + .5, at.getY() + 1, at.getZ() + .5, 26, .5, .4, .5, 3);
		open(p, be, him);
	}

	/** The most valuable things inside, each kind once with how many there are. */
	private static List<ItemStack> best(TreasureEntity be) {
		List<ItemStack> kinds = new ArrayList<>();
		for (ItemStack s : be.stock().getItems()) {
			if (s.isEmpty()) continue;
			ItemStack same = kinds.stream().filter(k -> k.is(s.getItem())).findFirst().orElse(null);
			if (same != null) same.grow(s.getCount()); else kinds.add(Kinds.light(s).copyWithCount(s.getCount()));
		}
		kinds.sort(Comparator.comparingDouble((ItemStack s) -> Prices.base(s.getItem()) * s.getCount()).thenComparingInt(s -> s.getRarity().ordinal()).reversed());
		// More than a stack cannot be written down.
		return kinds.stream().limit(5).map(s -> s.copyWithCount(Math.min(s.getCount(), 99))).toList();
	}
	static String list(List<ItemStack> things) { return String.join(", ", things.stream().map(s -> (s.getCount() > 1 ? s.getCount() + " " : "") + Kinds.name(s)).toList()); }

	// ---- taking it back ----

	/** The one who hid it opens it again; the map is worth nothing from then on. Says why not, or null. */
	public static String takeBack(ServerPlayer p, BlockPos pos) {
		if (Away.is(p) || !Halls.real(p.level())) return "Not during a tournament.";
		if (p.isSpectator() || !Net.near(p, pos)) return "You are too far away.";
		if (!(p.level().getBlockEntity(pos) instanceof TreasureEntity be) || be.hunt() == 0) return "There is no treasure here.";
		if (!be.mine(p)) return "Only whoever hid it can take it back.";
		int id = be.hunt();
		be.unlock(p.getUUID(), p.getGameProfile().name());
		gone(p.level().getServer(), id, GlobalPos.of(p.level().dimension(), pos.immutable()));
		p.level().playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1, 1);
		open(p, be, "");
		return null;
	}

	/** The chest is not in the ground any more, and nobody found it. */
	static void gone(MinecraftServer server, int id, GlobalPos at) {
		Hunt h = get(server, id);
		if (h == null || !h.fits(at)) return;
		put(server, h.takenBack());
		// Whoever has paid for the map should know.
		for (UUID who : h.seen()) if (!who.equals(h.by())) Notify.send(server, who, MuseumNet.APP, "\"" + h.title() + "\" is over", Players.name(server, h.by()) + " took the treasure back. The map leads nowhere now.");
	}

	static void tick(MinecraftServer server) {
		if (server.getTickCount() % 200 != 130) return;
		for (Hunt h : HUNTS.get(server)) {
			if (!h.open()) continue;
			ServerLevel level = server.getLevel(h.at().dimension());
			if (level == null || level.isLoaded(h.at().pos()) && !(level.getBlockEntity(h.at().pos()) instanceof TreasureEntity be && be.hunt() == h.id())) gone(server, h.id(), h.at());
		}
	}
}
