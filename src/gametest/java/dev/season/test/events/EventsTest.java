package dev.season.test.events;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import dev.season.Season;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.News;
import dev.season.api.Prices;
import dev.season.events.Cart;
import dev.season.events.CartEntity;
import dev.season.events.Crash;
import dev.season.events.CrateEntity;
import dev.season.events.Director;
import dev.season.events.Events;
import dev.season.events.Fishing;
import dev.season.events.Happening;
import dev.season.events.Headlines;
import dev.season.events.Issue;
import dev.season.events.MoneyBagItem;
import dev.season.events.Moon;
import dev.season.events.Piece;
import dev.season.events.PurseItem;
import dev.season.events.Reporter;
import dev.season.events.Route;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Surprises and the newspaper on a real server. Each test runs within one tick, because there is only one crate and one cart for the whole world. */
public class EventsTest {
	private static int number;
	private static final Set<UUID> AWAY = new HashSet<>();
	static { Away.when(p -> AWAY.contains(p.getUUID())); }

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }

	private static ServerPlayer friend(GameTestHelper t, String name) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name + number++), false);
		ServerPlayer p = new ServerPlayer(server(t), t.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server(t).getPlayerList().placeNewPlayer(connection, p, cookie);
		p.setGameMode(GameType.SURVIVAL);
		p.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		p.getInventory().clearContent();
		p.setPos(t.absolutePos(new BlockPos(3, 2, 3)).getBottomCenter());
		return p;
	}

	/** A stone floor under the test, one player, and everything is cleared away afterwards, also if it fails. */
	private static void with(GameTestHelper t, Consumer<ServerPlayer> what) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) t.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
		ServerPlayer p = friend(t, "anna");
		try { what.accept(p); } finally {
			for (Happening h : Director.KINDS.values()) if (h.running(server(t))) h.stop(server(t));
			items(t).forEach(ItemEntity::discard);
			p.level().getServer().getPlayerList().remove(p);
		}
		t.succeed();
	}

	private static List<ItemEntity> items(GameTestHelper t) { return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(BlockPos.ZERO)).inflate(24), e -> !e.isRemoved()); }
	private static long money(ServerPlayer p) { return Money.balance(p.level().getServer(), p.getUUID()); }
	private static int bags(ServerPlayer p) { int n = 0; for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Events.BAG)) n++; return n; }

	// ---- the crate ----

	@GameTest(skyAccess = true) public void theCrateOpensForWhoeverStandsBesideItAndGivesEverythingOnce(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			Happening crash = Director.KINDS.get("crash");
			long now = Clock.now(server);
			BlockPos at = t.absolutePos(new BlockPos(4, 2, 4));
			p.setPos(at.getX() + 2.5, at.getY(), at.getZ() + .5);
			Crash.put(server, new Crash.Run(at, at, now, now + 36_000, false, Map.of(), Optional.empty(), List.of(), 0));
			for (int i = 0; i < 899; i++) crash.tick(server);
			t.assertTrue(Crash.run(server).orElseThrow().winner().isEmpty(), "open after less than 45 seconds");
			List<CrateEntity> crates = t.getLevel().getEntitiesOfClass(CrateEntity.class, new AABB(at).inflate(6));
			t.assertValueEqual(crates.size(), 1, "crates");
			crash.tick(server);
			Crash.Run open = Crash.run(server).orElseThrow();
			t.assertTrue(open.winner().equals(Optional.of(p.getUUID())), "it did not open for the player beside it");
			int inside = open.loot().size();
			t.assertTrue(inside >= 7, "only " + inside + " things in it");
			for (int i = 0; i < inside * 9 + 20; i++) crash.tick(server);
			t.assertValueEqual(items(t).size(), inside, "things that jumped out");
			t.assertTrue(Crash.run(server).orElseThrow().loot().isEmpty(), "still something inside");
			Crash.Run r = Crash.run(server).orElseThrow();
			t.assertTrue(r.gone() > Clock.now(server), "nobody has decided when it falls apart");
			crash.tick(server);
			t.assertTrue(crash.running(server), "it falls apart at once");
			// Long ago. Not the time of now: that is still 0 in a new world, and 0 means that it is not decided.
			Crash.put(server, r.left(List.of(), -1));
			crash.tick(server);
			t.assertFalse(crash.running(server), "still there");
			t.assertTrue(crates.getFirst().isRemoved(), "the crate stays forever");
			t.assertBlockPresent(Blocks.STONE, new BlockPos(4, 1, 4));
			t.assertBlockPresent(Blocks.AIR, new BlockPos(4, 2, 4));
		});
	}

	@GameTest(skyAccess = true) public void whatIsInAnOpenCrateIsNeverLost(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			Happening crash = Director.KINDS.get("crash");
			long now = Clock.now(server);
			BlockPos at = t.absolutePos(new BlockPos(4, 2, 4));
			Crash.Run open = new Crash.Run(at, at, now, now + 36_000, true, Map.of(), Optional.of(p.getUUID()), List.of(new ItemStack(Items.DIAMOND, 3), PurseItem.of(90)), 0);
			// Stopped with the button on the editor's desk.
			Crash.put(server, open);
			crash.stop(server);
			t.assertValueEqual(p.getInventory().countItem(Items.DIAMOND), 3, "diamonds after it was stopped");
			t.assertValueEqual(p.getInventory().countItem(Events.PURSE), 1, "purses after it was stopped");
			// Everybody has left before it was empty: it lands in the pockets when the time is over.
			BlockPos far = new BlockPos(at.getX() + 20_000, 80, at.getZ());
			Crash.put(server, new Crash.Run(far, far, now - 40_000, now, true, Map.of(), Optional.of(p.getUUID()), List.of(new ItemStack(Items.DIAMOND, 4)), 0));
			crash.tick(server);
			t.assertFalse(crash.running(server), "it never ends");
			t.assertValueEqual(p.getInventory().countItem(Items.DIAMOND), 7, "diamonds after everybody had left");
		});
	}

	/** Everything that runs is written down and read again, as if the server had been stopped in the middle. */
	@GameTest(skyAccess = true) public void everythingGoesOnAfterARestart(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			long now = Clock.now(server);
			BlockPos at = t.absolutePos(new BlockPos(4, 2, 4));
			UUID other = UUID.randomUUID();
			Crash.Run crash = again(t, Crash.Run.CODEC, new Crash.Run(at, at.east(9), now, now + 36_000, true, Map.of(p.getUUID(), 430), Optional.of(other), List.of(new ItemStack(Items.DIAMOND, 3), PurseItem.of(90)), 77));
			t.assertTrue(crash.at().equals(at) && crash.area().equals(at.east(9)) && crash.lands() == now && crash.ends() == now + 36_000 && crash.landed() && crash.lock().equals(Map.of(p.getUUID(), 430)) && crash.winner().equals(Optional.of(other)) && crash.gone() == 77, "crate: " + crash);
			t.assertTrue(crash.loot().size() == 2 && crash.loot().getFirst().getCount() == 3 && crash.loot().getLast().get(Events.DOLLARS) == 90, "in the crate: " + crash.loot());
			Cart.Run cart = new Cart.Run(List.of(new Route.Spot(1.5, 2.5), new Route.Spot(-300.5, 40.5)), 17.25, now + 900, 2, List.of(250L, 300L), Optional.of(other));
			t.assertValueEqual(again(t, Cart.Run.CODEC, cart), cart, "cart");
			Fishing.Run fish = new Fishing.Run(now + 500, Map.of(p.getUUID(), new Fishing.Catch(Map.of("cod", 4), 600_000, 5200, "salmon", 31)));
			t.assertValueEqual(again(t, Fishing.Run.CODEC, fish), fish, "fish");
			Moon.Run moon = new Moon.Run(8, Map.of(other, 3));
			t.assertValueEqual(again(t, Moon.Run.CODEC, moon), moon, "moon");
			// The entity itself is not saved: exactly one new crate stands there afterwards.
			Happening h = Director.KINDS.get("crash");
			Crash.put(server, new Crash.Run(at, at, now, now + 36_000, true, Map.of(), Optional.empty(), List.of(), 0));
			h.tick(server);
			t.getLevel().getEntitiesOfClass(CrateEntity.class, new AABB(at).inflate(6)).forEach(CrateEntity::discard);
			h.forget();
			for (int i = 0; i < 5; i++) h.tick(server);
			t.assertValueEqual(t.getLevel().getEntitiesOfClass(CrateEntity.class, new AABB(at).inflate(6), e -> !e.isRemoved()).size(), 1, "crates after a restart");
		});
	}

	private static <T> T again(GameTestHelper t, Codec<T> codec, T what) {
		var ops = t.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		return codec.parse(ops, codec.encodeStart(ops, what).getOrThrow()).getOrThrow();
	}

	@GameTest(skyAccess = true) public void rivalsAndPlayersInATournamentDoNotTurnTheLock(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			Happening crash = Director.KINDS.get("crash");
			long now = Clock.now(server);
			BlockPos at = t.absolutePos(new BlockPos(4, 2, 4));
			ServerPlayer rival = friend(t, "ben");
			try {
				p.setPos(at.getX() + 2.5, at.getY(), at.getZ() + .5);
				rival.setPos(at.getX() - 1.5, at.getY(), at.getZ() + .5);
				Crash.put(server, new Crash.Run(at, at, now, now + 36_000, true, Map.of(p.getUUID(), 890), Optional.empty(), List.of(), 0));
				for (int i = 0; i < 60; i++) crash.tick(server);
				t.assertTrue(Crash.run(server).orElseThrow().winner().isEmpty(), "opened although two are at the lock");
				AWAY.add(rival.getUUID());
				for (int i = 0; i < 5; i++) crash.tick(server);
				t.assertValueEqual(Crash.run(server).orElseThrow().lock().get(p.getUUID()), 895, "whoever is away is in nobody's way");
				AWAY.add(p.getUUID());
				for (int i = 0; i < 20; i++) crash.tick(server);
				t.assertTrue(Crash.run(server).orElseThrow().winner().isEmpty(), "opened by somebody who is in a tournament");
			} finally { AWAY.clear(); server.getPlayerList().remove(rival); }
		});
	}

	@GameTest public void theLootTableIsThere(GameTestHelper t) {
		for (int i = 0; i < 20; i++) {
			List<ItemStack> loot = Crash.loot(t.getLevel(), t.absolutePos(BlockPos.ZERO));
			long purses = loot.stream().filter(s -> s.is(Events.PURSE)).count();
			t.assertTrue(purses >= 3 && purses <= 5, purses + " purses");
			t.assertTrue(loot.size() - purses >= 5, "the table season:events/crash gave only " + (loot.size() - purses));
		}
		t.succeed();
	}

	// ---- purses and bags ----

	@GameTest public void aPurseIsPaidOnce(GameTestHelper t) {
		with(t, p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, PurseItem.of(75));
			long before = money(p);
			AWAY.add(p.getUUID());
			p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
			AWAY.clear();
			t.assertValueEqual(money(p), before, "money of somebody in a tournament");
			t.assertFalse(p.getMainHandItem().isEmpty(), "the purse is gone for nothing");
			p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
			t.assertValueEqual(money(p) - before, 75L, "money");
			t.assertTrue(p.getMainHandItem().isEmpty(), "the purse is still there");
		});
	}

	@GameTest public void bagsArePaidAtTheCounterAndACopyIsWorthNothing(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			Block counter = BuiltInRegistries.BLOCK.getValue(Season.id("bank_counter"));
			t.assertTrue(MoneyBagItem.counter(counter.defaultBlockState()), "season:bank_counter is not known as a counter");
			BlockPos at = new BlockPos(5, 2, 5);
			t.setBlock(at, counter.defaultBlockState());
			ItemStack bag = MoneyBagItem.make(server, 300), copy = bag.copy();
			p.getInventory().setItem(0, bag);
			p.getInventory().setItem(9, MoneyBagItem.make(server, 250));
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(t.absolutePos(at)), Direction.NORTH, t.absolutePos(at), false);
			long before = money(p);
			t.getLevel().getChunkAt(hit.getBlockPos()).setInhabitedTime(100);
			UseBlockCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, hit);
			t.assertTrue(bags(p) == 2 && money(p) == before, "paid at a counter that somebody has just put down in the wild");
			t.getLevel().getChunkAt(hit.getBlockPos()).setInhabitedTime(Clock.DAY);
			AWAY.add(p.getUUID());
			UseBlockCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, hit);
			AWAY.clear();
			t.assertValueEqual(bags(p), 2, "bags of somebody in a tournament");
			t.assertTrue(UseBlockCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, hit).consumesAction(), "the counter does not take bags");
			t.assertValueEqual(money(p) - before, 550L, "money for two bags");
			t.assertValueEqual(bags(p), 0, "bags left");
			p.getInventory().setItem(0, copy);
			UseBlockCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, hit);
			t.assertValueEqual(money(p) - before, 550L, "money after handing in a copy");
			t.setBlock(at, Blocks.AIR);
		});
	}

	@GameTest public void whoeverDiesDropsTheBagsButKeepsTheRest(GameTestHelper t) {
		with(t, p -> {
			ServerLevel level = t.getLevel();
			boolean before = level.getGameRules().get(GameRules.KEEP_INVENTORY);
			level.getGameRules().set(GameRules.KEEP_INVENTORY, true, server(t));
			try {
				p.getInventory().setItem(3, MoneyBagItem.make(server(t), 300));
				p.getInventory().setItem(4, new ItemStack(Items.DIAMOND, 5));
				p.hurtServer(level, level.damageSources().genericKill(), 10_000);
			} finally { level.getGameRules().set(GameRules.KEEP_INVENTORY, before, server(t)); }
			t.assertTrue(p.isDeadOrDying(), "still alive");
			t.assertValueEqual(bags(p), 0, "bags kept after death");
			t.assertValueEqual(p.getInventory().getItem(4).getCount(), 5, "diamonds");
			List<ItemEntity> on = items(t).stream().filter(e -> e.getItem().is(Events.BAG)).toList();
			t.assertValueEqual(on.size(), 1, "bags on the ground");
			t.assertTrue(on.getFirst().isInvulnerable() && on.getFirst().hasGlowingTag(), "a lying bag can burn or cannot be seen");
		});
	}

	/** Like for a bounty: another part keeps somebody alive in the last moment, with all their things. */
	private static final Set<UUID> SAVED = new HashSet<>();
	static { ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> { if (!SAVED.contains(entity.getUUID())) return true; entity.setHealth(20); return false; }); }

	@GameTest public void whoeverIsSavedInTheLastMomentLosesTheBagsToo(GameTestHelper t) {
		with(t, p -> {
			ServerLevel level = t.getLevel();
			p.getInventory().setItem(3, MoneyBagItem.make(server(t), 300));
			p.getInventory().setItem(4, new ItemStack(Items.DIAMOND, 5));
			SAVED.add(p.getUUID());
			try {
				// A totem is no death.
				p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
				p.hurtServer(level, level.damageSources().lava(), 10_000);
				t.assertValueEqual(bags(p), 1, "bags of somebody with a totem");
				p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
				// The totem also makes fireproof.
				p.removeAllEffects();
				p.invulnerableTime = 0;
				p.hurtServer(level, level.damageSources().lava(), 10_000);
			} finally { SAVED.clear(); }
			t.assertFalse(p.isDeadOrDying(), "the test did not save them");
			t.assertValueEqual(bags(p), 0, "bags that went home with somebody who was caught");
			t.assertValueEqual(p.getInventory().getItem(4).getCount(), 5, "diamonds");
			t.assertValueEqual((int) items(t).stream().filter(e -> e.getItem().is(Events.BAG)).count(), 1, "bags on the ground");
		});
	}

	@GameTest public void noChestHidesABag(GameTestHelper t) {
		with(t, p -> {
			SimpleContainer chest = new SimpleContainer(27);
			chest.setItem(0, MoneyBagItem.make(server(t), 300));
			chest.setItem(1, new ItemStack(Items.DIAMOND, 5));
			p.containerMenu = ChestMenu.threeRows(77, p.getInventory(), chest);
			try {
				MoneyBagItem.unpack(p);
				MoneyBagItem.unpack(p);
				t.assertTrue(chest.getItem(0).isEmpty(), "the bag is still in the chest");
				t.assertValueEqual(chest.getItem(1).getCount(), 5, "diamonds in the chest");
				t.assertValueEqual(bags(p), 1, "bags in the pockets");
				// No room left: it lies on the ground, and only once.
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).isEmpty()) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
				chest.setItem(0, MoneyBagItem.make(server(t), 250));
				MoneyBagItem.unpack(p);
				t.assertTrue(chest.getItem(0).isEmpty(), "the second bag is still in the chest");
				t.assertValueEqual(bags(p) + (int) items(t).stream().filter(e -> e.getItem().is(Events.BAG)).count(), 2, "bags in all");
			} finally { p.containerMenu = p.inventoryMenu; }
		});
	}

	@GameTest public void aBagMakesSlowAndGlows(GameTestHelper t) {
		with(t, p -> {
			ItemStack bag = MoneyBagItem.make(server(t), 100);
			t.assertFalse(bag.getItem().canFitInsideContainerItems(), "it can be hidden in a shulker box");
			p.getInventory().setItem(20, bag);
			for (int i = 0; i < 20; i++) { p.tickCount++; bag.getItem().inventoryTick(bag, t.getLevel(), p, null); }
			t.assertTrue(p.hasEffect(MobEffects.GLOWING) && p.hasEffect(MobEffects.SLOWNESS), "whoever carries a bag cannot be seen");
			p.removeAllEffects();
			AWAY.add(p.getUUID());
			for (int i = 0; i < 20; i++) { p.tickCount++; bag.getItem().inventoryTick(bag, t.getLevel(), p, null); }
			AWAY.clear();
			t.assertFalse(p.hasEffect(MobEffects.SLOWNESS), "slow in a tournament because of a bag");
		});
	}

	// ---- the cart ----

	@GameTest(skyAccess = true) public void theCartStaysOutOfATerritoryThatIsYoungerThanItsRoad(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			Happening driver = Director.KINDS.get("cart");
			BlockPos from = t.absolutePos(new BlockPos(1, 2, 4));
			UUID owner = UUID.randomUUID();
			p.setPos(from.getX() + 5.5, from.getY(), from.getZ() + .5);
			try {
				Homes.set(server, owner, GlobalPos.of(t.getLevel().dimension(), from));
				Cart.start(server, List.of(new Route.Spot(from.getX() + .5, from.getZ() + .5), new Route.Spot(from.getX() + 200.5, from.getZ() + .5)), 4);
				for (int i = 0; i < 10; i++) driver.tick(server);
				t.assertTrue(Cart.entity() == null, "a cart in somebody's garden");
				t.assertTrue(Cart.run(server).orElseThrow().done() > 0, "it does not go on");
				Homes.set(server, owner, null);
				for (int i = 0; i < 10; i++) driver.tick(server);
				CartEntity e = Cart.entity();
				t.assertTrue(e != null, "no cart although nobody lives here any more");
				Homes.set(server, owner, GlobalPos.of(t.getLevel().dimension(), from));
				driver.tick(server);
				t.assertTrue(Cart.entity() == null && e.isRemoved(), "it drives on through a new garden");
			} finally { Homes.set(server, owner, null); }
		});
	}

	@GameTest(skyAccess = true) public void theCartStopsForSomebodyAndOpensAfterThreeKnocks(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			Happening driver = Director.KINDS.get("cart");
			BlockPos from = t.absolutePos(new BlockPos(1, 2, 4));
			p.setPos(from.getX() + 5.5, from.getY(), from.getZ() + .5);
			Cart.start(server, List.of(new Route.Spot(from.getX() + .5, from.getZ() + .5), new Route.Spot(from.getX() + 200.5, from.getZ() + .5)), 4);
			int inside = Cart.run(server).orElseThrow().bags().size();
			long dollars = Cart.run(server).orElseThrow().bags().stream().mapToLong(l -> l).sum();
			for (int i = 0; i < 10; i++) driver.tick(server);
			CartEntity e = Cart.entity();
			t.assertTrue(e != null, "no cart although somebody is near");
			for (int i = 0; i < 40; i++) { e.tickCount++; e.tick(); driver.tick(server); }
			t.assertTrue(e.stopped(), "it drives over people");
			p.setPos(e.getX() + 3, e.getY(), e.getZ());
			for (int i = 0; i < Cart.KNOCKS; i++) {
				t.assertTrue(Cart.run(server).orElseThrow().robber().isEmpty(), "open after " + i + " knocks");
				Cart.knock(e, p);
				Cart.knock(e, p);
				t.assertValueEqual(Cart.run(server).orElseThrow().knocks(), i + 1, "knocks, two at once count as one");
				for (int n = 0; n < 20; n++) { e.tickCount++; e.tick(); driver.tick(server); }
			}
			t.assertTrue(Cart.run(server).orElseThrow().robber().equals(Optional.of(p.getUUID())), "still closed");
			List<ItemEntity> on = items(t).stream().filter(b -> b.getItem().is(Events.BAG)).toList();
			t.assertValueEqual(on.size(), inside, "bags on the ground");
			t.assertValueEqual(on.stream().mapToLong(b -> b.getItem().get(Events.BAG_DATA).dollars()).sum(), dollars, "dollars in them");
			Cart.knock(e, p);
			t.assertValueEqual((int) items(t).stream().filter(b -> b.getItem().is(Events.BAG)).count(), inside, "bags after one more knock");
			driver.stop(server);
			t.assertTrue(e.isRemoved(), "the cart stays");
		});
	}

	// ---- the fishing hour and the full moon ----

	@GameTest public void onlyFreshFishBringTriple(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			double price = Prices.now(server, Items.COD);
			t.assertTrue(price > 0, "the bank does not buy cod");
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COD, 14));
			t.assertFalse(Fishing.sell(p), "sold without a fishing hour");
			AWAY.add(p.getUUID());
			try { Fishing.start(server); Fishing.caught(p, "cod", 1, 900); t.assertFalse(Fishing.sell(p), "sold by somebody in a tournament"); } finally { AWAY.clear(); }
			Fishing.start(server);
			t.assertFalse(Fishing.sell(p), "sold old fish as fresh ones");
			Fishing.caught(p, "cod", 10, 3000);
			long before = money(p);
			t.assertTrue(Fishing.sell(p), "nobody wants fresh fish");
			long got = money(p) - before;
			// To the dollar, and what is left of it waits for the next sale.
			t.assertTrue(got >= Math.floor(price * 30 - 1e-3) && got <= price * 30 + 1e-3, "got " + got + " for 10 fish of " + price);
			t.assertValueEqual(p.getMainHandItem().getCount(), 4, "old fish that are left");
			t.assertFalse(Fishing.sell(p), "sold the old ones as well");
			Fishing.finish(server);
			t.assertValueEqual(money(p) - before - got, Fishing.PRIZE, "the prize");
			t.assertTrue(Fishing.run(server).isEmpty(), "the hour does not end");
		});
	}

	/** The price of fresh fish does not fall, so a rod that fishes by itself must not bring triple for a whole hour. */
	@GameTest public void onlyTheFirstFishAreFresh(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			double price = Prices.now(server, Items.COD);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COD, 64));
			p.getInventory().setItem(12, new ItemStack(Items.COD, 36));
			Fishing.start(server);
			for (int i = 0; i < 10; i++) Fishing.caught(p, "cod", 10, 1000);
			long before = money(p);
			t.assertTrue(Fishing.sell(p), "nobody wants fresh fish");
			long got = money(p) - before;
			t.assertTrue(got >= Math.floor(price * 3 * 64 - 1e-3) && got <= price * 3 * 64 + 1e-3, "got " + got + " for 100 fish of " + price + ", 64 of them fresh");
			t.assertValueEqual(p.getInventory().countItem(Items.COD), 36, "fish left for the usual price");
			// Selling makes no new room on the ice, but a big one can still win.
			Fishing.caught(p, "cod", 5, 13_000);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COD, 5));
			t.assertFalse(Fishing.sell(p), "sold more than 64 as fresh ones");
			t.assertValueEqual(money(p) - before, got, "money");
			t.assertValueEqual(Fishing.run(server).orElseThrow().all().get(p.getUUID()).best(), 13_000, "the biggest one");
		});
	}

	@GameTest public void realCatchesAreWeighed(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			Fishing.start(server);
			FishingHook hook = new FishingHook(p, t.getLevel(), 0, 0);
			LootParams params = new LootParams.Builder(t.getLevel()).withParameter(LootContextParams.ORIGIN, p.position()).withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD)).withParameter(LootContextParams.THIS_ENTITY, hook).create(LootContextParamSets.FISHING);
			int fish = 0;
			for (int i = 0; i < 40; i++) for (ItemStack s : server.reloadableRegistries().getLootTable(BuiltInLootTables.FISHING).getRandomItems(params)) if (Set.of(Items.COD, Items.SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH).contains(s.getItem())) fish += s.getCount();
			t.assertTrue(fish > 10, "only " + fish + " fish");
			Fishing.Catch mine = Fishing.run(server).orElseThrow().all().get(p.getUUID());
			t.assertTrue(mine != null, "the hook was not noticed");
			t.assertValueEqual(mine.fresh().values().stream().mapToInt(i -> i).sum(), fish, "fresh fish");
			t.assertTrue(mine.best() > 0, "not weighed");
		});
	}

	@GameTest(skyAccess = true) public void moonMonstersDropTheirPurseForPlayersOnly(GameTestHelper t) {
		with(t, p -> {
			ServerLevel level = t.getLevel();
			Moon.start(server(t));
			BlockPos at = t.absolutePos(new BlockPos(4, 2, 4));
			t.assertFalse(Moon.place(level, at), "right beside a player");
			p.setPos(at.getX() + 40, at.getY(), at.getZ());
			for (int i = 0; i < 2; i++) {
				t.assertTrue(Moon.place(level, at), "nothing came");
				Mob mob = level.getEntitiesOfClass(Mob.class, new AABB(at).inflate(3), m -> m.getTags().contains(Moon.TAG)).getFirst();
				t.assertTrue(mob.getOffhandItem().is(Events.PURSE), "no purse in the hand");
				mob.hurtServer(level, i == 0 ? level.damageSources().genericKill() : level.damageSources().playerAttack(p), 10_000);
				t.assertTrue(mob.isDeadOrDying(), "it survived that");
				mob.discard();
				List<ItemEntity> purses = items(t).stream().filter(e -> e.getItem().is(Events.PURSE)).toList();
				t.assertValueEqual(purses.size(), i, i == 0 ? "purses although nobody killed it" : "purses");
				if (i == 1) t.assertTrue(purses.getFirst().getItem().getOrDefault(Events.DOLLARS, 0L) >= 10, "an empty purse");
			}
			t.assertValueEqual(Moon.run(server(t)).orElseThrow().purses().get(p.getUUID()), 1, "counted");
		});
	}

	@GameTest public void oneAtATime(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			Fishing.start(server);
			t.assertValueEqual(Director.running(server), "fishing", "what runs");
			t.assertTrue(Director.force(server, "crash").contains("Stop"), "two at once");
			Director.force(server, "stop");
			t.assertValueEqual(Director.running(server), "", "after stopping");
		});
	}

	// ---- the newspaper ----

	@GameTest public void diamondsInTheLavaAreInThePaper(GameTestHelper t) {
		with(t, p -> {
			ServerLevel level = t.getLevel();
			p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 40));
			p.hurtServer(level, level.damageSources().lava(), 10_000);
			t.assertTrue(p.isDeadOrDying(), "still alive");
			Piece story = Reporter.draft(server(t)).stream().filter(s -> s.who().equals(Optional.of(p.getUUID()))).findFirst().orElse(null);
			t.assertTrue(story != null, "nobody writes about it");
			String all = story.headline() + story.body();
			boolean kept = level.getGameRules().get(GameRules.KEEP_INVENTORY);
			t.assertTrue(kept || all.contains("40 diamonds"), "no word about the diamonds: " + all);
			t.assertTrue(all.contains(p.getGameProfile().name()), "no name: " + all);
			t.assertFalse(all.contains("{"), "an open brace: " + all);
			t.assertValueEqual(story.art(), "lava", "picture");
		});
	}

	@GameTest public void nobodyWritesAboutTournaments(GameTestHelper t) {
		with(t, p -> {
			AWAY.add(p.getUUID());
			try { p.hurtServer(t.getLevel(), t.getLevel().damageSources().lava(), 10_000); } finally { AWAY.clear(); }
			t.assertTrue(p.isDeadOrDying(), "still alive");
			t.assertTrue(Reporter.draft(server(t)).stream().noneMatch(s -> s.who().equals(Optional.of(p.getUUID()))), "a death in a game is in the paper");
		});
	}

	@GameTest public void oneNightInTheWrongBedIsOneStory(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			// Homes only count in the overworld, and tests run in it.
			BlockPos bed = t.absolutePos(new BlockPos(2, 2, 2));
			UUID owner = UUID.randomUUID();
			Homes.set(server, owner, GlobalPos.of(t.getLevel().dimension(), bed));
			try {
				String name = p.getGameProfile().name();
				News.publish(server, name + " slept in a strange bed", "The blanket was still warm.");
				EntitySleepEvents.START_SLEEPING.invoker().onStartSleeping(p, bed);
				t.assertValueEqual(beds(p), 0L, "stories of our own after another part has written about it");
				ServerPlayer second = friend(t, "ben");
				try {
					EntitySleepEvents.START_SLEEPING.invoker().onStartSleeping(second, bed);
					EntitySleepEvents.START_SLEEPING.invoker().onStartSleeping(second, bed);
					t.assertValueEqual(beds(second), 1L, "stories about somebody else in the same bed");
					News.publish(server, second.getGameProfile().name() + " slept in a strange bed", "It was soft.");
					t.assertValueEqual(beds(second), 0L, "stories of our own when the other one came later");
				} finally { server.getPlayerList().remove(second); }
			} finally { Homes.set(server, owner, null); }
		});
	}

	private static long beds(ServerPlayer p) { return Reporter.draft(p.level().getServer()).stream().filter(s -> s.group().startsWith("bed ") && s.who().equals(Optional.of(p.getUUID()))).count(); }

	@GameTest public void everyStoryIsPrintedOnce(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			News.publish(server, "Test wins the race", "By a nose.", new ItemStack(Items.GOLD_BLOCK));
			for (int i = 0; i < 12; i++) Reporter.write(server, "bed.wrong", 40 + i, "test " + i, UUID.randomUUID(), Map.of("other", "Ben"), "bed", null);
			Set<Piece> waiting = new HashSet<>(Reporter.draft(server)), printed = new HashSet<>();
			t.assertTrue(waiting.size() >= 13, "only " + waiting.size() + " stories arrived");
			t.assertTrue(waiting.stream().anyMatch(s -> s.headline().equals("Test wins the race") && s.picture().isPresent()), "stories of other parts are missing");
			int before = Reporter.issues(server).isEmpty() ? 0 : Reporter.issues(server).getFirst().number();
			for (int n = 0; n < 10 && !Reporter.draft(server).isEmpty(); n++) {
				t.assertTrue(Reporter.print(server), "did not print");
				Issue issue = Reporter.issues(server).getFirst();
				t.assertValueEqual(issue.number(), ++before, "number");
				t.assertFalse(issue.pieces().isEmpty(), "an empty paper");
				for (Piece s : issue.pieces()) t.assertTrue(printed.add(s), "twice in the paper: " + s.headline());
				t.assertTrue(issue.pieces().getFirst().weight() >= issue.pieces().getLast().weight(), "the biggest story is not on top");
			}
			t.assertTrue(printed.containsAll(waiting), "stories got lost");
			t.assertTrue(Reporter.unread(p), "nobody is told about it");
			t.assertFalse(Reporter.print(server), "prints an empty paper");
			t.assertTrue(Reporter.issues(server).size() <= 12, "keeps all papers forever");
		});
	}

	/** The photos themselves come from Groovebox, which is not here, so another thing with a name stands in for one. */
	@GameTest public void onePhotoPerReaderAndPaper(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			ItemStack photo = new ItemStack(Items.FILLED_MAP), other = new ItemStack(Items.FILLED_MAP);
			photo.set(DataComponents.CUSTOM_NAME, Component.literal("Our house " + p.getUUID()));
			other.set(DataComponents.CUSTOM_NAME, Component.literal("A pig " + p.getUUID()));
			t.assertFalse(Piece.photo(photo), "a map is no photo");
			AWAY.add(p.getUUID());
			try { Reporter.sendPhoto(p, photo); } finally { AWAY.clear(); }
			t.assertValueEqual(mine(p).size(), 0, "photos from inside a tournament");
			Reporter.sendPhoto(p, photo);
			t.assertValueEqual(mine(p).size(), 1, "photos after sending one");
			t.assertTrue(mine(p).getFirst().body().contains("Our house"), "its name is missing: " + mine(p).getFirst().body());
			t.assertValueEqual(photo.getCount(), 1, "photos left in the hand");
			Reporter.sendPhoto(p, other);
			t.assertValueEqual(mine(p).size(), 1, "photos after sending a second one");
			for (int i = 0; i < 20 && !mine(p).isEmpty(); i++) Reporter.print(server);
			Reporter.sendPhoto(p, photo);
			t.assertValueEqual(mine(p).size(), 0, "the same photo again");
			Reporter.sendPhoto(p, other);
			t.assertValueEqual(mine(p).size(), 1, "a new photo for the next paper");
		});
	}

	private static List<Piece> mine(ServerPlayer p) { return Reporter.draft(p.level().getServer()).stream().filter(s -> s.group().equals("photo " + p.getUUID())).toList(); }

	@GameTest public void theFirstOneToDoSomethingIsInThePaperAndTheSecondIsNot(GameTestHelper t) {
		with(t, p -> {
			MinecraftServer server = server(t);
			List<String> missing = new ArrayList<>();
			for (String id : Headlines.firsts()) if (server.getAdvancements().get(Identifier.withDefaultNamespace(id)) == null) missing.add(id);
			t.assertTrue(missing.isEmpty(), "no such advancements: " + missing);
			ServerPlayer second = friend(t, "ben");
			try {
				AdvancementHolder a = server.getAdvancements().get(Identifier.withDefaultNamespace("husbandry/fishy_business"));
				// The first look only notes what they had done before.
				Reporter.firsts(server, p);
				Reporter.firsts(server, second);
				for (ServerPlayer o : List.of(p, second)) { for (String c : a.value().criteria().keySet()) o.getAdvancements().award(a, c); Reporter.firsts(server, o); Reporter.firsts(server, o); }
				t.assertValueEqual((int) Reporter.draft(server).stream().filter(s -> s.group().equals("first") && s.who().equals(Optional.of(p.getUUID()))).count(), 1, "stories about the first");
				t.assertValueEqual((int) Reporter.draft(server).stream().filter(s -> s.group().equals("first") && s.who().equals(Optional.of(second.getUUID()))).count(), 0, "stories about the second");
			} finally { server.getPlayerList().remove(second); }
		});
	}
}
