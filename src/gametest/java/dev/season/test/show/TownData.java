package dev.season.test.show;

import dev.season.Season;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Store;
import dev.season.bank.BankNet;
import dev.season.bank.Lot;
import dev.season.bank.PhoneBank;
import dev.season.bank.Teller;
import dev.season.bank.Wish;
import dev.season.jobs.BankJobs;
import dev.season.jobs.Board;
import dev.season.jobs.Bounties;
import dev.season.jobs.JobsNet;
import dev.season.jobs.Kinds;
import dev.season.jobs.Orders;
import dev.season.market.Group;
import dev.season.market.Licences;
import dev.season.market.StallEntity;
import dev.season.market.Stalls;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What the friends own, sold, ordered and owe after some days of play. */
final class TownData {
	private TownData() {}

	// ---- keys to what the mod keeps for itself ----

	static Object secret(String type, String field) { try { Field f = Class.forName("dev.season." + type).getDeclaredField(field); f.setAccessible(true); return f.get(null); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }
	static void secret(String type, String field, Object value) { try { Field f = Class.forName("dev.season." + type).getDeclaredField(field); f.setAccessible(true); f.set(null, value); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }
	@SuppressWarnings("unchecked") static <T> Store<T> store(String type, String field) { return (Store<T>) secret(type, field); }

	static void clock(MinecraftServer s, double days) { TownData.<Long>store("api.Clock", "TIME").set(s, (long) (days * Clock.DAY)); }

	/** No events and no missions in between. */
	static void quiet(MinecraftServer s) {
		try {
			var plan = Class.forName("dev.season.events.Director$Plan").getDeclaredConstructors()[0];
			plan.setAccessible(true);
			store("events.Director", "PLAN").set(s, plan.newInstance(Long.MAX_VALUE / 4, 0L, "", -1L));
			Method m = Class.forName("dev.season.missions.Book").getDeclaredMethod("next", MinecraftServer.class, long.class);
			m.setAccessible(true);
			m.invoke(null, s, Long.MAX_VALUE / 4);
		} catch (ReflectiveOperationException e) { Season.LOG.info("SCENE NOTE not quiet: {}", e.toString()); }
	}

	// ---- stalls ----

	/** @param facing where the front looks @param pack so many for the price */
	record Booth(int x, int z, Direction facing, String color, String owner, Item goods, int count, int pack, long price) {}
	private static final Direction S = Direction.SOUTH, N = Direction.NORTH, E = Direction.EAST;
	static final List<Booth> BOOTHS = List.of(
		new Booth(16, -4, S, "red", "Nora", Items.GOLDEN_CARROT, 96, 8, 25), new Booth(17, -4, S, "red", "Nora", Items.CAKE, 9, 1, 40),
		new Booth(20, -4, S, "blue", "Kai", Items.DIAMOND_PICKAXE, 5, 1, 95), new Booth(21, -4, S, "blue", "Kai", Items.BOW, 6, 1, 30),
		new Booth(24, -4, S, "pink", "Luna", Items.CHERRY_SAPLING, 48, 4, 10), new Booth(25, -4, S, "pink", "Luna", Items.SUNFLOWER, 32, 4, 12),
		new Booth(28, -4, S, "yellow", "Ivy", Items.LANTERN, 64, 8, 45), new Booth(29, -4, S, "yellow", "Ivy", Items.RED_BED, 6, 1, 15),
		new Booth(17, 4, N, "green", "Milo", Items.OAK_LOG, 512, 64, 70), new Booth(18, 4, N, "green", "Milo", Items.CHERRY_LOG, 256, 32, 48),
		new Booth(22, 4, N, "light_blue", "Finn", Items.PISTON, 40, 4, 36), new Booth(23, 4, N, "light_blue", "Finn", Items.TNT, 24, 2, 50),
		new Booth(26, 4, N, "orange", "me", Items.WHITE_WOOL, 192, 16, 60), new Booth(27, 4, N, "orange", "me", Items.EGG, 64, 16, 30),
		new Booth(31, 4, N, "purple", "Zed", Items.ENDER_PEARL, 24, 4, 44), new Booth(32, 4, N, "purple", "Zed", Items.SHULKER_BOX, 4, 1, 220),
		new Booth(-12, -7, E, "cyan", "Rex", Items.DIAMOND, 18, 1, 24), new Booth(-12, -6, E, "cyan", "Rex", Items.IRON_INGOT, 128, 16, 60),
		new Booth(-12, -1, E, "red", "Nora", Items.BREAD, 128, 16, 30), new Booth(-12, 0, E, "red", "Nora", Items.PUMPKIN_PIE, 48, 4, 20),
		new Booth(-6, 10, N, "white", "Rex", Items.FIREWORK_ROCKET, 192, 16, 38), new Booth(-5, 10, N, "white", "Rex", Items.MUSIC_DISC_CAT, 1, 1, 150),
		new Booth(-10, 10, N, "pink", "Luna", Items.POPPY, 64, 8, 6), new Booth(-9, 10, N, "pink", "Luna", Items.AZALEA, 24, 2, 9));

	static void stalls(MinecraftServer s, TownKit k, Map<String, ServerPlayer> all) {
		Licences.Licence[] l = new Licences.Licence[1];
		java.util.function.Function<String, UUID> id = n -> all.get(n).getUUID();
		java.util.function.Function<String, Licences.Licence> of = n -> new Licences.Licence(id.apply(n), 0, false, Optional.empty());
		store("market.LicenceDesk", "STORE").set(s, new Licences(Map.ofEntries(
			Map.entry(Group.FOOD, of.apply("Nora")), Map.entry(Group.TOOLS, of.apply("Kai")), Map.entry(Group.PLANTS, of.apply("Luna")), Map.entry(Group.LIGHTS, of.apply("Ivy")), Map.entry(Group.WOOD, new Licences.Licence(id.apply("Milo"), 0, false, Optional.of(id.apply("Finn")))),
			Map.entry(Group.REDSTONE, of.apply("Finn")), Map.entry(Group.ANIMALS, of.apply("me")), Map.entry(Group.END, of.apply("Zed")), Map.entry(Group.ROCKETS, of.apply("Rex")), Map.entry(Group.POTIONS, of.apply("Ivy"))),
			Map.of(), Map.of(), Set.of(id.apply("Nora"), id.apply("Kai"), id.apply("Luna"), id.apply("Ivy"), id.apply("Milo"), id.apply("Finn"), id.apply("me"), id.apply("Zed"), id.apply("Rex")), Map.of(),
			Map.of(id.apply("Nora"), 1, id.apply("Kai"), 1, id.apply("Luna"), 1, id.apply("Ivy"), 2, id.apply("Milo"), 1, id.apply("Finn"), 1, id.apply("me"), 1, id.apply("Zed"), 1, id.apply("Rex"), 1)));
		for (Booth b : BOOTHS) {
			ServerPlayer p = all.get(b.owner);
			BlockPos at = k.pos(b.x, 0, b.z);
			p.level().setBlock(at.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 18);
			var state = TownKit.state("season:market_stall[facing=" + b.facing.getSerializedName() + ",half=lower,color=" + b.color + "]");
			p.level().setBlock(at, state, 3);
			state.getBlock().setPlacedBy(p.level(), at, state, p, new ItemStack(state.getBlock()));
			if (!(p.level().getBlockEntity(at) instanceof StallEntity be)) { Season.LOG.info("SCENE NOTE no stall at {}", at); continue; }
			int slot = 0;
			for (int left = b.count; left > 0; slot++) { ItemStack one = new ItemStack(b.goods); one.setCount(Math.min(left, one.getMaxStackSize())); left -= one.getCount(); be.stock().setItem(slot, one); }
			Vec3 was = p.position();
			p.setPos(Vec3.atBottomCenterOf(at.relative(b.facing)));
			p.level().getBlockState(at).useWithoutItem(p.level(), p, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
			String no = Stalls.price(p, b.pack, b.price);
			if (no != null) Season.LOG.info("SCENE NOTE price of {}: {}", b.goods, no);
			p.closeContainer();
			p.setPos(was);
		}
	}

	static BlockPos stall(TownKit k, Item goods) { return BOOTHS.stream().filter(b -> b.goods == goods).findFirst().map(b -> k.pos(b.x, 0, b.z)).orElseThrow(); }

	/** Somebody buys so many packs at the stall with these goods. */
	static void buys(MinecraftServer s, TownKit k, ServerPlayer p, Item goods, int packs) {
		BlockPos at = stall(k, goods);
		Vec3 was = p.position();
		p.setPos(Vec3.atBottomCenterOf(at).add(0, 0, .2));
		String no = p.level().getBlockEntity(at) instanceof StallEntity be ? Stalls.buy(p, at, be.revision(), packs) : "no stall";
		p.setPos(was);
		if (no != null) Season.LOG.info("SCENE NOTE {} cannot buy {}: {}", p.getGameProfile().name(), goods, no);
	}

	/** Somebody sells these things at a counter of the bank. */
	static void sells(MinecraftServer s, BlockPos counter, ServerPlayer p, Item goods, int count) {
		Vec3 was = p.position();
		p.setPos(Vec3.atBottomCenterOf(counter.south(1)));
		for (int left = count; left > 0; left -= 2000) {
			int n = Math.min(left, 2000);
			for (int i = 9; i < 36 && n > 0; i++) if (p.getInventory().getItem(i).isEmpty()) { ItemStack one = new ItemStack(goods); one.setCount(Math.min(n, one.getMaxStackSize())); n -= one.getCount(); p.getInventory().setItem(i, one); }
			Teller.sell(p, new BankNet.Sell(counter, Optional.of(goods), true, 0));
		}
		p.setPos(was);
	}

	/** Five game days of life, day after day. */
	static void life(MinecraftServer s, TownKit k, BlockPos counter, Map<String, ServerPlayer> all) {
		ServerPlayer me = all.get("me"), nora = all.get("Nora"), kai = all.get("Kai"), milo = all.get("Milo"), rex = all.get("Rex"), zed = all.get("Zed"), ivy = all.get("Ivy"), luna = all.get("Luna"), finn = all.get("Finn");
		clock(s, .4);
		sells(s, counter, me, Items.COAL, 48);
		clock(s, 1.2);
		Money.earn(s, kai.getUUID(), 53_000, Money.Source.BANK, "Sold 9 kinds of things");
		Money.earn(s, nora.getUUID(), 22_900, Money.Source.SHOP, "Sold 640 Bread");
		Money.earn(s, luna.getUUID(), 11_800, Money.Source.BANK, "Sold 5 kinds of things");
		Money.earn(s, ivy.getUUID(), 5_700, Money.Source.SHOP, "Sold lanterns");
		Money.earn(s, milo.getUUID(), 2_900, Money.Source.BANK, "Sold logs");
		Money.earn(s, zed.getUUID(), 1_800, Money.Source.BANK, "Sold pearls");
		Money.earn(s, finn.getUUID(), 800, Money.Source.BANK, "Sold redstone");
		Money.earn(s, rex.getUUID(), 600, Money.Source.BANK, "Sold iron");
		sells(s, counter, me, Items.IRON_INGOT, 32);
		clock(s, 1.6);
		Money.earn(s, me.getUUID(), 1500, Money.Source.MISSION, "Secret mission: The duck");
		clock(s, 1.7);
		buys(s, k, me, Items.DIAMOND_PICKAXE, 1);
		sells(s, counter, milo, Items.OAK_LOG, 700);
		clock(s, 2.3);
		buys(s, k, zed, Items.WHITE_WOOL, 2);
		sells(s, counter, rex, Items.COBBLESTONE, 1700);
		sells(s, counter, finn, Items.WHEAT, 600);
		clock(s, 2.6);
		Money.earn(s, me.getUUID(), 2000, Money.Source.PRIZE, "Prize: Manhunt");
		clock(s, 2.9);
		sells(s, counter, me, Items.DIAMOND, 14);
		sells(s, counter, kai, Items.IRON_INGOT, 150);
		clock(s, 3.4);
		buys(s, k, ivy, Items.EGG, 2);
		buys(s, k, me, Items.GOLDEN_CARROT, 2);
		sells(s, counter, zed, Items.ENDER_PEARL, 40);
		clock(s, 3.7);
		Money.earn(s, me.getUUID(), 900, Money.Source.MISSION, "Secret mission: Paparazzi");
		clock(s, 3.9);
		PhoneBank.send(nora, me.getUUID(), 500);
		sells(s, counter, luna, Items.SALMON, 260);
		sells(s, counter, kai, Items.COAL, 700);
		clock(s, 4.3);
		TownData.<Map<UUID, Board>>store("jobs.BankJobs", "BOARDS");
		BankJobs.set(s, me.getUUID(), new Board(List.of(job("bring_bread", 32, 0, .5)), 90, Clock.realDay(), 4, Clock.realDay()));
		me.getInventory().add(new ItemStack(Items.BREAD, 32));
		say(BankJobs.handIn(me, 1, 0));
		sells(s, counter, rex, Items.DIAMOND, 26);
		sells(s, counter, nora, Items.GOLD_INGOT, 90);
		clock(s, 4.6);
		sells(s, counter, me, Items.GOLD_INGOT, 40);
		buys(s, k, milo, Items.WHITE_WOOL, 3);
		sells(s, counter, ivy, Items.CARROT, 900);
		clock(s, 4.85);
		say(Bounties.put(me, rex.getUUID(), 400, false));
		buys(s, k, luna, Items.EGG, 1);
	}
	static void say(JobsNet.Say m) { if (m.bad()) Season.LOG.info("SCENE NOTE no: {}", m.text()); }

	private static int id;
	private static Board.Job job(String kind, int amount, long progress, double days) { return new Board.Job(++id, kind, amount, progress, Board.pay(Kinds.get(kind), amount, dev.season.api.Prices.base(kind.startsWith("bring_") ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(kind.substring(6))) : Items.AIR)), (long) (days * Clock.DAY)); }

	/** What hangs on the boards today: after the new day has begun. */
	static void today(MinecraftServer s, Map<String, ServerPlayer> all) {
		ServerPlayer me = all.get("me"), nora = all.get("Nora"), kai = all.get("Kai"), milo = all.get("Milo"), rex = all.get("Rex"), zed = all.get("Zed"), ivy = all.get("Ivy"), luna = all.get("Luna"), finn = all.get("Finn");
		TownData.<List<Wish>>store("bank.Rates", "WISHES").set(s, List.of(new Wish("gold", Clock.now(s) - Clock.DAY / 4, Clock.now(s) + Clock.DAY * 3 / 4)));
		id = 10;
		BankJobs.set(s, me.getUUID(), new Board(List.of(job("bring_lantern", 8, 0, 2.6), job("kill_creeper", 8, 5, 2.1), job("mine_diamond", 3, 1, 1.7), job("bring_cake", 2, 0, 1.2), job("boat", 1000, 64_000, .9), job("fish", 15, 6, .4)), 30, -1, 5, Clock.realDay()));
		me.getInventory().add(new ItemStack(Items.LANTERN, 8));
		say(Orders.post(kai, Items.OBSIDIAN, 32, 260));
		say(Orders.post(luna, Items.GLASS, 192, 180));
		say(Orders.post(ivy, Items.BLAZE_ROD, 12, 420));
		say(Orders.post(me, Items.COBBLESTONE, 512, 90));
		say(Orders.post(milo, Items.SADDLE, 1, 150));
		say(Orders.post(nora, Items.HONEY_BOTTLE, 16, 350));
		say(Bounties.put(nora, rex.getUUID(), 1500, false));
		say(Bounties.put(kai, rex.getUUID(), 600, true));
		say(Bounties.put(luna, zed.getUUID(), 750, false));
		say(Bounties.put(milo, zed.getUUID(), 200, true));
		say(Bounties.put(ivy, finn.getUUID(), 300, true));
		// One bidding runs, and Ivy wants to sell the potions to me.
		Licences l = TownData.<Licences>store("market.LicenceDesk", "STORE").get(s);
		TownData.<Licences>store("market.LicenceDesk", "STORE").set(s, new Licences(l.owned(), Map.of(Group.BOOKS, new Licences.Auction(kai.getUUID(), 3_400, Clock.now(s) + 4 * Clock.MINUTE, Set.of(kai.getUUID(), nora.getUUID(), me.getUUID()))),
			Map.of(Group.POTIONS, new Licences.Offer(me.getUUID(), 1_800)), l.freeUsed(), l.played(), l.taken()));
	}

	/** Pockets of somebody who comes from the mine. */
	static void pockets(ServerPlayer p) {
		p.getInventory().clearContent();
		Object[][] all = { { Items.IRON_INGOT, 64 }, { Items.IRON_INGOT, 21 }, { Items.GOLD_INGOT, 38 }, { Items.DIAMOND, 12 }, { Items.COAL, 64 }, { Items.COAL, 40 }, { Items.EMERALD, 9 }, { Items.OAK_LOG, 64 }, { Items.SALMON, 17 }, { Items.ENDER_PEARL, 6 }, { Items.DIAMOND_PICKAXE, 1 }, { Items.TORCH, 40 }, { Items.BREAD, 11 }, { Items.STRING, 14 }, { Items.LANTERN, 8 } };
		for (int i = 0; i < all.length; i++) p.getInventory().setItem(i == 10 ? 0 : i + 9, new ItemStack((Item) all[i][0], (int) all[i][1]));
	}
}
