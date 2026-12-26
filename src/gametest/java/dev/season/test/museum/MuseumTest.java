package dev.season.test.museum;

import dev.season.Season;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.api.MoneyBags;
import dev.season.api.News;
import dev.season.museum.Exhibit;
import dev.season.museum.Halls;
import dev.season.museum.Kinds;
import dev.season.museum.Ledger;
import dev.season.museum.Museum;
import dev.season.museum.StandBlock;
import dev.season.museum.StandEntity;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The museum on a real server. There is one for the whole world, so each test empties it first and runs within a tick. */
public class MuseumTest {
	private static final BlockPos DESK = new BlockPos(1, 1, 1), A = new BlockPos(3, 1, 3), B = new BlockPos(5, 1, 3);
	/** Players who count as being in a tournament. */
	private static final Set<UUID> GONE = new HashSet<>();
	static { Away.when(p -> GONE.contains(p.getUUID())); }

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }
	private static long money(GameTestHelper t, ServerPlayer p) { return Money.balance(server(t), p.getUUID()); }
	private static Ledger ledger(GameTestHelper t) { return Halls.hall(server(t)).ledger(); }

	private static ServerPlayer player(GameTestHelper t) {
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		p.setPos(Vec3.atBottomCenterOf(t.absolutePos(new BlockPos(3, 1, 2))));
		p.getInventory().clearContent();
		return p;
	}

	/** The same person comes back later, with what was saved of them. */
	private static ServerPlayer again(GameTestHelper t, ServerPlayer before) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(before.getGameProfile(), false);
		ServerPlayer p = new ServerPlayer(server(t), t.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server(t).getPlayerList().placeNewPlayer(connection, p, cookie);
		return p;
	}

	/** Two players and an empty museum, tidied up afterwards whatever happens. */
	private static void with(GameTestHelper t, java.util.function.BiConsumer<ServerPlayer, ServerPlayer> what) {
		Halls.forget(server(t));
		ServerPlayer anna = player(t), ben = player(t);
		try { what.accept(anna, ben); } finally {
			GONE.removeAll(Set.of(anna.getUUID(), ben.getUUID()));
			for (BlockPos p : BlockPos.betweenClosed(t.absolutePos(new BlockPos(0, 1, 0)), t.absolutePos(new BlockPos(7, 3, 7)))) t.getLevel().removeBlock(p.immutable(), false);
			for (ServerPlayer p : List.of(anna, ben)) if (server(t).getPlayerList().getPlayer(p.getUUID()) != null) server(t).getPlayerList().remove(p);
			lying(t).forEach(ItemEntity::discard);
			Halls.forget(server(t));
		}
		t.succeed();
	}

	private static BlockPos desk(GameTestHelper t, ServerPlayer by, BlockPos at) {
		BlockPos pos = t.absolutePos(at);
		BlockState s = Museum.DESK.defaultBlockState();
		t.getLevel().setBlock(pos, s, 3);
		Museum.DESK.setPlacedBy(t.getLevel(), pos, s, by, new ItemStack(Museum.DESK));
		return pos;
	}
	private static StandEntity stand(GameTestHelper t, StandBlock block, BlockPos at) {
		t.getLevel().setBlock(t.absolutePos(at), block.defaultBlockState(), 3);
		return (StandEntity) t.getLevel().getBlockEntity(t.absolutePos(at));
	}
	/** Takes the thing into the hand and right-clicks the stand. */
	private static void show(GameTestHelper t, ServerPlayer p, BlockPos at, ItemStack stack) {
		p.setItemInHand(InteractionHand.MAIN_HAND, stack);
		t.useBlock(at, p);
	}
	private static int has(ServerPlayer p, Item item) { return p.getInventory().countItem(item); }
	private static List<ItemEntity> lying(GameTestHelper t) { return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(A)).inflate(8)); }

	@GameTest public void theFirstOfAKindIsPaidOnce(GameTestHelper t) {
		with(t, (anna, ben) -> {
			desk(t, anna, DESK);
			StandEntity one = stand(t, Museum.PEDESTAL, A), two = stand(t, Museum.CASE, B);
			long pay = Exhibit.of("minecraft:diamond").pay(), had = money(t, anna), others = money(t, ben);
			show(t, anna, A, new ItemStack(Items.DIAMOND, 3));
			t.assertTrue(one.item().is(Items.DIAMOND) && one.item().getCount() == 1, "one piece is on the pedestal");
			t.assertValueEqual(has(anna, Items.DIAMOND), 2, "diamonds left in the hand");
			t.assertValueEqual(money(t, anna) - had, pay, "paid for the first diamond");
			t.assertTrue(one.plate().first() && one.plate().pay() == pay, "the plate says so");
			t.assertTrue(ledger(t).has("minecraft:diamond"), "it is in the book");
			show(t, anna, B, new ItemStack(Items.DIAMOND));
			t.assertTrue(two.item().is(Items.DIAMOND), "a second one may be shown");
			show(t, ben, A, new ItemStack(Items.EMERALD));
			t.assertTrue(one.item().is(Items.DIAMOND) && has(ben, Items.EMERALD) == 1, "nothing is put on a full stand");
			String problem = Halls.take(anna, two.getBlockPos());
			t.assertTrue(problem == null, "the finder takes it back, but: " + problem);
			show(t, ben, B, new ItemStack(Items.DIAMOND));
			t.assertValueEqual(money(t, anna) - had, pay, "nothing more for the same kind");
			t.assertValueEqual(money(t, ben), others, "nor for somebody else's");
			t.assertTrue(!two.plate().first(), "that plate does not say it was the first");
		});
	}

	@GameTest public void onlyWhoBroughtItTakesItBackAndThePlateStays(GameTestHelper t) {
		with(t, (anna, ben) -> {
			desk(t, anna, DESK);
			StandEntity be = stand(t, Museum.PEDESTAL, A);
			ItemStack sword = new ItemStack(Items.TRIDENT);
			sword.set(DataComponents.CUSTOM_NAME, Component.literal("Poseidon"));
			sword.setDamageValue(17);
			show(t, anna, A, sword.copy());
			BlockPos pos = be.getBlockPos();
			t.assertTrue(Halls.take(ben, pos) != null && !be.item().isEmpty(), "a stranger cannot take it");
			BlockState s = t.getLevel().getBlockState(pos);
			t.assertTrue(s.getDestroyProgress(ben, t.getLevel(), pos) == 0, "nor break the stand");
			t.assertTrue(s.getDestroyProgress(anna, t.getLevel(), pos) > 0, "but the finder can");
			anna.setPos(anna.position().add(0, 30, 0));
			t.assertTrue(Halls.take(anna, pos) != null && !be.item().isEmpty(), "not from far away");
			anna.setPos(anna.position().add(0, -30, 0));
			GONE.add(anna.getUUID());
			t.assertTrue(Halls.take(anna, pos) != null && !be.item().isEmpty(), "not during a tournament");
			GONE.remove(anna.getUUID());
			String problem = Halls.take(anna, pos);
			t.assertTrue(problem == null, "should work, but: " + problem);
			t.assertTrue(anna.getInventory().contains(x -> ItemStack.matches(x, sword)), "the very same trident is back");
			t.assertTrue(be.item().isEmpty() && be.plate().first() && be.plate().kind().getHoverName().getString().equals("Poseidon"), "the plate stays");
			t.assertTrue(Halls.take(anna, pos) != null, "only once");
			t.assertValueEqual(has(anna, Items.TRIDENT), 1, "tridents");
			t.assertTrue(ledger(t).has("minecraft:trident") && Halls.hall(server(t)).shown().isEmpty(), "the entry stays, the place is free");
			t.assertTrue(s.getDestroyProgress(ben, t.getLevel(), pos) > 0, "an empty stand is anybody's");
		});
	}

	@GameTest public void aBrokenStandGivesTheThingToWhoBroughtIt(GameTestHelper t) {
		with(t, (anna, ben) -> {
			desk(t, anna, DESK);
			for (StandBlock b : new StandBlock[] { Museum.PEDESTAL, Museum.CASE, Museum.FRAME }) {
				anna.getInventory().clearContent();
				stand(t, b, A);
				show(t, anna, A, new ItemStack(Items.AMETHYST_SHARD));
				t.assertValueEqual(has(anna, Items.AMETHYST_SHARD), 0, "shards in the bag while it is shown");
				t.getLevel().destroyBlock(t.absolutePos(A), true);
				t.assertValueEqual(has(anna, Items.AMETHYST_SHARD), 1, "shards back in the bag");
				t.assertTrue(lying(t).stream().noneMatch(e -> e.getItem().is(Items.AMETHYST_SHARD)), "none on the floor");
				t.assertValueEqual((int) lying(t).stream().filter(e -> e.getItem().is(b.asItem())).count(), 1, "the stand itself drops");
				t.assertTrue(Halls.hall(server(t)).shown().isEmpty(), "it is off the list");
				lying(t).forEach(ItemEntity::discard);
			}
		});
	}

	@GameTest public void withoutADeskNobodyIsPaidUntilThereIsOne(GameTestHelper t) {
		with(t, (anna, ben) -> {
			stand(t, Museum.PEDESTAL, A);
			long had = money(t, anna);
			show(t, anna, A, new ItemStack(Items.BLAZE_ROD));
			t.assertValueEqual(money(t, anna), had, "no museum, no money");
			t.assertTrue(!ledger(t).has("minecraft:blaze_rod"), "not in the book");
			BlockPos first = desk(t, ben, DESK);
			t.assertValueEqual(money(t, anna) - had, Exhibit.of("minecraft:blaze_rod").pay(), "what stands there already counts, for whoever brought it");
			t.assertTrue(((StandEntity) t.getLevel().getBlockEntity(t.absolutePos(A))).plate().first(), "and gets its plate");
			// A second desk changes nothing until somebody says so.
			BlockPos second = desk(t, anna, new BlockPos(5, 1, 1));
			t.assertValueEqual(Halls.hall(server(t)).desk().orElseThrow().pos(), first, "the desk of the museum");
			t.assertTrue(Halls.moveTo(anna, first) != null, "it is there already");
			t.assertTrue(Halls.moveTo(anna, second.above()) != null, "not where no desk is");
			String problem = Halls.moveTo(anna, second);
			t.assertTrue(problem == null, "should move, but: " + problem);
			t.getLevel().destroyBlock(first, false);
			t.assertValueEqual(Halls.hall(server(t)).desk().orElseThrow().pos(), second, "the desk after moving");
			t.getLevel().destroyBlock(second, false);
			t.assertTrue(Halls.hall(server(t)).desk().isEmpty() && ledger(t).has("minecraft:blaze_rod"), "without a desk the museum is closed, but its book is kept");
			t.assertValueEqual(money(t, anna) - had, Exhibit.of("minecraft:blaze_rod").pay(), "and nothing was paid twice");
		});
	}

	@GameTest public void onlyStandsNearTheDeskBelongToIt(GameTestHelper t) {
		with(t, (anna, ben) -> {
			desk(t, anna, DESK);
			ServerLevel level = t.getLevel();
			long had = money(t, anna);
			// Straight up, where no other test is.
			for (int up : new int[] { Halls.REACH + 1, Halls.REACH }) {
				BlockPos pos = t.absolutePos(DESK).above(up);
				if (level.isOutsideBuildHeight(pos)) return;
				anna.setPos(Vec3.atBottomCenterOf(pos.above()));
				level.setBlock(pos, Museum.CASE.defaultBlockState(), 3);
				String said = Halls.put(anna, (StandEntity) level.getBlockEntity(pos), new ItemStack(Items.GHAST_TEAR));
				t.assertTrue(up > Halls.REACH == said.contains("too far"), up + " blocks away: " + said);
				t.assertValueEqual(money(t, anna) - had, up > Halls.REACH ? 0L : Exhibit.of("minecraft:ghast_tear").pay(), "paid " + up + " blocks away");
				level.removeBlock(pos, false);
			}
			t.assertValueEqual(has(anna, Items.GHAST_TEAR), 2, "both came back");
		});
	}

	@GameTest public void milestonesPayEverybodyOnce(GameTestHelper t) {
		with(t, (anna, ben) -> {
			desk(t, anna, DESK);
			StandEntity be = stand(t, Museum.PEDESTAL, A);
			Ledger.Milestone first = Ledger.MILESTONES.getFirst();
			List<Exhibit> all = Kinds.all();
			long had = money(t, anna), others = money(t, ben), pay = 0;
			for (int i = 0; i < first.count() + 3; i++) {
				t.assertValueEqual(money(t, ben) - others, i < first.count() ? 0L : first.pay(), "paid to a friend after " + i + " exhibits");
				ItemStack thing = Kinds.stack(all.get(i), t.getLevel().registryAccess());
				Halls.put(anna, be, thing);
				t.assertTrue(ledger(t).has(all.get(i).id()), all.get(i).id() + " is in the book");
				pay += all.get(i).pay();
				Halls.take(anna, be.getBlockPos());
			}
			t.assertValueEqual(money(t, anna) - had, pay + first.pay(), "paid to the finder in all");
			t.assertValueEqual(ledger(t).reached(), first.count(), "milestone reached");
		});
	}

	@GameTest public void everyExhibitIsThereAndIsRecognised(GameTestHelper t) {
		List<String> missing = Exhibit.all().stream().filter(e -> !Kinds.all().contains(e)).map(Exhibit::id).toList();
		t.assertTrue(missing.isEmpty(), "not in this game: " + missing);
		for (Exhibit e : Kinds.all()) {
			ItemStack s = Kinds.stack(e, t.getLevel().registryAccess());
			t.assertTrue(e.equals(Kinds.of(s, t.getLevel().registryAccess())), e.id() + " is recognised as " + Kinds.of(s, t.getLevel().registryAccess()));
			t.assertTrue(!Kinds.name(s).contains("."), e.id() + " has a name: " + Kinds.name(s));
		}
		t.succeed();
	}

	/** Everything with the museum happens in the first tick; only the two players take longer. */
	@GameTest(maxTicks = 200) public void theThingWaitsForWhoeverIsNotThere(GameTestHelper t) {
		ServerPlayer anna = player(t), ben = player(t);
		stand(t, Museum.PEDESTAL, A);
		stand(t, Museum.CASE, B);
		show(t, anna, A, new ItemStack(Items.NETHER_STAR));
		show(t, ben, B, new ItemStack(Items.ELYTRA));
		GONE.add(anna.getUUID());
		server(t).getPlayerList().remove(ben);
		t.getLevel().destroyBlock(t.absolutePos(A), false);
		t.getLevel().destroyBlock(t.absolutePos(B), false);
		t.assertTrue(lying(t).isEmpty(), "nothing lies on the floor: " + lying(t));
		t.runAfterDelay(45, () -> {
			t.assertValueEqual(has(anna, Items.NETHER_STAR), 0, "stars during the tournament");
			GONE.remove(anna.getUUID());
			ServerPlayer back = again(t, ben);
			t.assertValueEqual(has(back, Items.ELYTRA), 0, "nothing was in the bag that was saved");
			// Long enough for it to come twice.
			t.runAfterDelay(65, () -> {
				t.assertValueEqual(has(anna, Items.NETHER_STAR), 1, "stars after the tournament");
				t.assertValueEqual(has(back, Items.ELYTRA), 1, "elytra after coming back");
				for (ServerPlayer p : List.of(anna, back)) server(t).getPlayerList().remove(p);
				t.succeed();
			});
		});
	}

	/** On a stand nobody else could get at it, so the robber would have all the time in the world. */
	@GameTest public void aMoneyBagIsTooBulkyForAStand(GameTestHelper t) {
		with(t, (anna, ben) -> {
			ItemStack bag = new ItemStack(BuiltInRegistries.ITEM.getValue(Season.id("events_money_bag")));
			t.assertTrue(MoneyBags.is(bag), "a bag of the money cart: " + bag);
			for (StandBlock b : new StandBlock[] { Museum.PEDESTAL, Museum.CASE, Museum.FRAME }) {
				StandEntity be = stand(t, b, A);
				show(t, anna, A, bag.copy());
				t.assertTrue(be.item().isEmpty() && MoneyBags.carries(anna), "it stays in the hand");
			}
		});
	}

	@GameTest public void aFullBagLosesNothing(GameTestHelper t) {
		with(t, (anna, ben) -> {
			StandEntity be = stand(t, Museum.PEDESTAL, A);
			show(t, anna, A, new ItemStack(Items.TOTEM_OF_UNDYING));
			for (int i = 0; i < 36; i++) anna.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
			String problem = Halls.take(anna, be.getBlockPos());
			t.assertTrue(problem == null, "should work, but: " + problem);
			t.assertTrue(Halls.take(anna, be.getBlockPos()) != null, "the second click in the same tick gets nothing");
			t.assertTrue(lying(t).stream().noneMatch(e -> e.getItem().is(Items.TOTEM_OF_UNDYING)), "none on the floor");
			t.assertValueEqual(Give.waiting(server(t), anna.getUUID()) + has(anna, Items.TOTEM_OF_UNDYING), 1, "totems in all");
			t.assertValueEqual(has(anna, Items.DIRT), 36 * 64, "dirt still in the bag");
		});
	}

	/** The server has crashed: the chunk was saved with the thing on its stand, the museum's own list was not. */
	@GameTest public void whatStandsThereComesBackIntoTheBook(GameTestHelper t) {
		with(t, (anna, ben) -> {
			StandEntity be = stand(t, Museum.PEDESTAL, A);
			BlockPos pos = be.getBlockPos();
			show(t, anna, A, new ItemStack(Items.HEART_OF_THE_SEA));
			CompoundTag saved = be.saveWithFullMetadata(t.getLevel().registryAccess());
			Halls.forget(server(t));
			desk(t, ben, DESK);
			long had = money(t, anna), pay = Exhibit.of("minecraft:heart_of_the_sea").pay();
			t.assertTrue(!ledger(t).has("minecraft:heart_of_the_sea"), "the list knows nothing of it");
			for (int times = 0; times < 2; times++) {
				t.getLevel().getChunkAt(pos).removeBlockEntity(pos);
				t.getLevel().setBlockEntity(BlockEntity.loadStatic(pos, t.getLevel().getBlockState(pos), saved, t.getLevel().registryAccess()));
				Halls.back(server(t));
				t.assertTrue(ledger(t).has("minecraft:heart_of_the_sea"), "in the book again");
				t.assertValueEqual(Halls.hall(server(t)).shown().size(), 1, "things on show");
				t.assertValueEqual(money(t, anna) - had, pay, "paid in all, after loading it " + (times + 1) + " times");
				t.assertTrue(((StandEntity) t.getLevel().getBlockEntity(pos)).plate().first(), "with its plate");
			}
			t.assertValueEqual(has(anna, Items.HEART_OF_THE_SEA), 0, "nothing came into the bag");
			String problem = Halls.take(anna, pos);
			t.assertTrue(problem == null && has(anna, Items.HEART_OF_THE_SEA) == 1, "and it can be taken home once, but: " + problem);
		});
	}

	@GameTest public void theDeskIsNewsOnlyOnce(GameTestHelper t) {
		with(t, (anna, ben) -> {
			News.publish(server(t), "Before", "");
			for (int i = 0; i < 3; i++) {
				BlockPos pos = desk(t, anna, DESK);
				t.assertTrue(Halls.hall(server(t)).desk().isPresent(), "open");
				t.getLevel().destroyBlock(pos, false);
				t.assertTrue(Halls.hall(server(t)).desk().isEmpty(), "closed");
			}
			t.assertValueEqual(News.all(server(t)).stream().takeWhile(s -> !s.headline().equals("Before")).map(News.Story::headline).toList(), List.of("A museum opens its doors"), "headlines about it");
		});
	}

	@GameTest public void nobodyDonatesACopyFromATournament(GameTestHelper t) {
		with(t, (anna, ben) -> {
			desk(t, anna, DESK);
			StandEntity be = stand(t, Museum.PEDESTAL, A);
			long had = money(t, anna);
			Consumer<String> nothing = why -> {
				show(t, anna, A, new ItemStack(Items.BELL));
				t.assertTrue(be.item().isEmpty() && has(anna, Items.BELL) == 1 && money(t, anna) == had, why);
			};
			GONE.add(anna.getUUID());
			nothing.accept("not during a tournament");
			GONE.remove(anna.getUUID());
			anna.setPos(anna.position().add(0, 30, 0));
			nothing.accept("not from far away");
			anna.setPos(anna.position().add(0, -30, 0));
			show(t, anna, A, new ItemStack(Items.BELL));
			t.assertTrue(be.item().is(Items.BELL) && ledger(t).find("minecraft:bell").at() <= Clock.now(server(t)), "but else it works");
		});
	}
}
