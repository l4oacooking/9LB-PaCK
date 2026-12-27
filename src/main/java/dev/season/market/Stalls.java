package dev.season.market;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.Season;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Prices;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Everything that shop items and the old stalls have in common: using them, buying, and the list of all in the world. The list is there because most are in places that are not loaded. */
public final class Stalls {
	/** What the app knows about a stall. The stall itself is the truth, this is a copy. @param at the counter @param count pieces in stock @param needs licences for it; worked out by the stall, because this light copy of a full box has lost what is inside @param sales see {@link Ledger}; players are not told */
	public record Entry(GlobalPos at, UUID owner, ItemStack kind, int amount, long price, int count, List<Group> needs, long sales) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(GlobalPos.CODEC.fieldOf("at").forGetter(Entry::at), UUIDUtil.CODEC.fieldOf("owner").forGetter(Entry::owner),
			ItemStack.OPTIONAL_CODEC.optionalFieldOf("kind", ItemStack.EMPTY).forGetter(Entry::kind), Codec.INT.optionalFieldOf("amount", 1).forGetter(Entry::amount),
			Codec.LONG.optionalFieldOf("price", 0L).forGetter(Entry::price), Codec.INT.optionalFieldOf("count", 0).forGetter(Entry::count),
			LicenceDesk.GROUP.listOf().optionalFieldOf("needs", List.of()).forGetter(Entry::needs), Codec.LONG.optionalFieldOf("sales", 0L).forGetter(Entry::sales)).apply(i, Entry::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM = StreamCodec.composite(GlobalPos.STREAM_CODEC, Entry::at, UUIDUtil.STREAM_CODEC, Entry::owner, ItemStack.OPTIONAL_STREAM_CODEC, Entry::kind,
			ByteBufCodecs.VAR_INT, Entry::amount, ByteBufCodecs.VAR_LONG, Entry::price, ByteBufCodecs.VAR_INT, Entry::count, MarketNet.one(Group.values()).apply(ByteBufCodecs.list(Group.values().length)), Entry::needs,
			(at, owner, kind, amount, price, count, needs) -> new Entry(at, owner, kind, amount, price, count, needs, 0));

		public Deal deal() { return new Deal(amount, price); }
		boolean same(Entry o) { return o != null && at.equals(o.at) && owner.equals(o.owner) && amount == o.amount && price == o.price && count == o.count && sales == o.sales && needs.equals(o.needs) && ItemStack.matches(kind, o.kind); }
	}

	private static final Store<Map<GlobalPos, Entry>> ALL = new Store<>("market_stalls", Entry.CODEC.listOf().xmap(l -> {
		Map<GlobalPos, Entry> m = new HashMap<>();
		l.forEach(e -> m.put(e.at, e));
		return Map.copyOf(m);
	}, m -> List.copyOf(m.values())), Map::of);

	/** Somebody buying ten times in a row is one notification, sent when they stop. */
	private static final class Sale { int pieces; long total, loan; int last; ItemStack what = ItemStack.EMPTY; boolean soldOut; }
	private record SaleKey(UUID owner, UUID buyer, GlobalPos at, int revision) {}
	private static final Map<SaleKey, Sale> SALES = new HashMap<>();
	private static final int PAUSE = 100;
	/** A sale from here on is in the newspaper. */
	private static final long BIG = 2000;
	/** Stalls that were just loaded; their entry in the list is checked on the next tick. */
	private static final List<StallEntity> LOADED = new ArrayList<>();

	private Stalls() {}

	/** Not a copy of the world for a tournament. */
	static boolean real(Level level) { return !level.dimension().identifier().getNamespace().equals(Season.ID); }

	/** What is sold at this block, or null if it is no shop item and no stall. */
	public static StallEntity at(BlockGetter level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof StallBlock) pos = StallBlock.counter(state, pos); else if (!(state.getBlock() instanceof DisplayBlock)) return null;
		return level.getBlockEntity(pos) instanceof StallEntity be ? be : null;
	}

	/** Only the owner can break it. One without an owner is anybody's. */
	static boolean mayBreak(Player player, BlockGetter level, BlockPos pos, BlockState state) {
		StallEntity be = at(level, pos, state);
		return be == null || be.owner() == null || be.mine(player);
	}

	/** A right click: the owner gets the stock, everybody else the price. */
	static InteractionResult use(BlockState state, Level level, BlockPos pos, Player player) {
		StallEntity be = at(level, pos, state);
		if (be == null) return InteractionResult.PASS;
		if (level.isClientSide()) { if (!be.mine(player) && be.owner() != null) StallBlock.open.accept(be.getBlockPos()); return InteractionResult.SUCCESS; }
		if (player instanceof ServerPlayer p && !Away.is(p)) {
			// Placed by a command or a machine: whoever comes first may have it.
			if (be.owner() == null && real(level)) be.setOwner(p.getUUID(), p.getGameProfile().name());
			if (be.mine(p)) openStock(p, be);
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	// ---- the list ----

	public static List<Entry> all(MinecraftServer server) { return List.copyOf(ALL.get(server).values()); }

	private static ItemStack light(StallEntity be) { return be.kind().isEmpty() ? ItemStack.EMPTY : Goods.light(be.kind()); }

	static void list(ServerLevel level, StallEntity be) {
		if (!real(level) || be.owner() == null) return;
		MinecraftServer server = level.getServer();
		GlobalPos at = GlobalPos.of(level.dimension(), be.getBlockPos());
		Entry e = new Entry(at, be.owner(), light(be), be.deal().amount(), be.deal().price(), be.count(), Goods.groups(be.kind()), be.sales());
		if (e.same(ALL.get(server).get(at))) return;
		Map<GlobalPos, Entry> all = new HashMap<>(ALL.get(server));
		all.put(at, e);
		ALL.set(server, Map.copyOf(all));
		LicenceDesk.changed();
	}

	static void unlist(ServerLevel level, BlockPos pos) { unlist(level.getServer(), GlobalPos.of(level.dimension(), pos)); }
	private static void unlist(MinecraftServer server, GlobalPos at) {
		if (!ALL.get(server).containsKey(at)) return;
		Map<GlobalPos, Entry> all = new HashMap<>(ALL.get(server));
		all.remove(at);
		ALL.set(server, Map.copyOf(all));
		LicenceDesk.changed();
	}

	static void loaded(StallEntity be) { LOADED.add(be); }
	static void forget() { LOADED.clear(); SALES.clear(); }

	/** The stall at this place if it is loaded, else null. */
	static StallEntity loaded(MinecraftServer server, GlobalPos at) {
		ServerLevel level = server.getLevel(at.dimension());
		return level != null && level.isLoaded(at.pos()) && level.getBlockEntity(at.pos()) instanceof StallEntity be ? be : null;
	}

	static void tick(MinecraftServer server) {
		if (!LOADED.isEmpty()) {
			for (StallEntity be : List.copyOf(LOADED)) if (!be.isRemoved() && be.getLevel() instanceof ServerLevel level && real(level)) {
				Entry e = ALL.get(server).get(GlobalPos.of(level.dimension(), be.getBlockPos()));
				// Not in the list: built and sold after the last save, so all of its sales are forgotten.
				be.settle(e == null ? 0 : e.sales, e != null && ItemStack.isSameItemSameComponents(e.kind, light(be)) ? e.count : Integer.MAX_VALUE, Clock.now(server));
				list(level, be);
			}
			LOADED.clear();
		}
		// A stall can also vanish without telling anybody, like when a truck packs it or a world is repaired.
		if (server.getTickCount() % 100 == 50) for (GlobalPos at : ALL.get(server).keySet()) {
			ServerLevel level = server.getLevel(at.dimension());
			if (level == null || level.isLoaded(at.pos()) && loaded(server, at) == null) unlist(server, at);
		}
		if (!SALES.isEmpty()) tell(server, false);
	}

	// ---- the owner ----

	static void openStock(ServerPlayer player, StallEntity be) {
		player.openMenu(new SimpleMenuProvider((id, bag, p) -> new StallMenu(id, bag, be), Component.literal(be.display() ? "My shop item" : "My stall")))
			.ifPresent(id -> Net.send(player, new MarketNet.Stock(id, be.getBlockPos())));
	}

	/** Helps with the price: what the bank pays, and the cheapest offer of somebody else. */
	static void compare(ServerPlayer player, StallEntity be) {
		MinecraftServer server = player.level().getServer();
		ItemStack kind = light(be);
		Licences all = LicenceDesk.state(server);
		double bank = kind.isEmpty() ? 0 : Prices.now(server, kind.getItem());
		double other = kind.isEmpty() ? 0 : ALL.get(server).values().stream().filter(e -> !e.owner.equals(player.getUUID()) && e.deal().packs(e.count) > 0 && e.needs.stream().allMatch(g -> all.mayUse(e.owner, g)) && ItemStack.isSameItemSameComponents(e.kind, kind)).mapToDouble(e -> e.deal().each()).min().orElse(0);
		Net.send(player, new MarketNet.Compare(kind, bank, other));
	}

	/** Sets the price at the stall whose stock the player has open. Returns why not, or null. */
	public static String price(ServerPlayer player, int amount, long price) {
		if (Away.is(player)) return "Not during a tournament.";
		if (!(player.containerMenu instanceof StallMenu m) || m.stall() == null || !m.stillValid(player)) return "This is gone.";
		StallEntity be = m.stall();
		if (be.kind().isEmpty()) return "Put something in first.";
		String problem = Deal.problem(amount, price, StallEntity.SLOTS, be.kind().getMaxStackSize());
		if (problem != null) return problem;
		be.setDeal(new Deal(amount, price));
		return null;
	}

	/** The owner has put more into the stall. That counts as using the licence; only looking at it does not. */
	static void filled(ServerPlayer player, StallEntity be) { LicenceDesk.used(player.level().getServer(), player.getUUID(), Goods.groups(be.kind())); }

	// ---- buying ----

	/** @param revision what the buyer's menu showed, so they never get another thing or price than they saw. Returns why it did not work, or null. */
	public static String buy(ServerPlayer buyer, BlockPos at, int revision, int packs) {
		if (Away.is(buyer)) return "Not during a tournament.";
		if (buyer.isSpectator() || !Net.near(buyer, at)) return "You are too far away.";
		ServerLevel level = buyer.level();
		if (!(level.getBlockEntity(at) instanceof StallEntity be) || !real(level)) return "This is gone.";
		if (be.owner() == null || be.kind().isEmpty()) return "There is nothing to buy here.";
		if (be.mine(buyer)) return "This is your own " + be.word() + ".";
		if (be.revision() != revision) return "The owner just changed it. Look again.";
		if (be.missing().isPresent()) return "Closed: no licence for this any more.";
		MinecraftServer server = level.getServer();
		UUID owner = be.owner();
		ItemStack kind = be.kind().copy();
		Deal.Sum sum = be.deal().buy(packs, be.count(), Money.balance(server, buyer.getUUID()), room(buyer.getInventory(), kind));
		if (sum.problem() != null) return sum.problem();
		String what = Goods.name(kind, sum.pieces());
		long got = Money.payOut(server, buyer.getUUID(), owner, sum.total(), Money.Source.SHOP, "Bought " + what + " from " + Players.name(server, owner), "Sold " + what + " to " + buyer.getGameProfile().name());
		if (got < 0) return "You need " + Money.text(sum.total()) + ".";
		be.sell(sum.pieces(), Clock.now(server)).forEach(s -> Give.to(buyer, s));
		LicenceDesk.used(server, owner, Goods.groups(kind));
		Sale sale = SALES.computeIfAbsent(new SaleKey(owner, buyer.getUUID(), GlobalPos.of(level.dimension(), at.immutable()), revision), k -> new Sale());
		sale.pieces += sum.pieces();
		sale.total += sum.total();
		sale.loan += sum.total() - got;
		sale.last = server.getTickCount();
		sale.what = kind;
		sale.soldOut = be.deal().packs(be.count()) == 0;
		level.playSound(null, at, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, .6f, 1.4f);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + .5, at.getY() + (be.display() ? .5 : 1.3), at.getZ() + .5, 6, .35, .2, .35, 0);
		return null;
	}

	/** How many more pieces of this fit into the pockets. */
	public static int room(Inventory bag, ItemStack kind) {
		int room = 0;
		for (ItemStack s : bag.getNonEquipmentItems()) room += s.isEmpty() ? kind.getMaxStackSize() : ItemStack.isSameItemSameComponents(s, kind) ? Math.max(0, kind.getMaxStackSize() - s.getCount()) : 0;
		return room;
	}

	/** Sends the notifications about sales. @param all also those that may still grow, because the server stops */
	static void tell(MinecraftServer server, boolean all) {
		for (Iterator<Map.Entry<SaleKey, Sale>> i = SALES.entrySet().iterator(); i.hasNext(); ) {
			Map.Entry<SaleKey, Sale> e = i.next();
			Sale s = e.getValue();
			if (!all && server.getTickCount() - s.last < PAUSE) continue;
			i.remove();
			String buyer = Players.name(server, e.getKey().buyer), what = Goods.name(s.what, s.pieces);
			Notify.send(server, e.getKey().owner, MarketNet.APP, (s.soldOut ? "Sold out! You got " : "Sold for ") + Money.text(s.total), s.loan > 0 ? Money.text(s.loan) + " of it went to your loan" : what + " to " + buyer);
			if (s.total >= BIG) News.publish(server, "Big deal at the market", buyer + " paid " + Players.name(server, e.getKey().owner) + " " + Money.text(s.total) + " for " + what + ".", s.what);
		}
	}
}
