package dev.season.test.bank;

import dev.season.api.Away;
import dev.season.api.Money;
import dev.season.api.Prices;
import dev.season.bank.Bank;
import dev.season.bank.BankNet.Counter;
import dev.season.bank.BankNet.Line;
import dev.season.bank.BankNet.Person;
import dev.season.bank.BankNet.Sell;
import dev.season.bank.BankNet.Why;
import dev.season.bank.CounterBlock;
import dev.season.bank.Curve;
import dev.season.bank.Loans;
import dev.season.bank.PhoneBank;
import dev.season.bank.Rates;
import dev.season.bank.Teller;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The bank on a real server. The stock is shared by the whole world, so every test sells a thing of its own; each one runs within a tick. */
public class BankTest {
	private static final BlockPos AT = new BlockPos(3, 1, 3);
	/** Players who count as being in a tournament. */
	private static final Set<UUID> GONE = new HashSet<>();
	static { Away.when(p -> GONE.contains(p.getUUID())); }

	private static BlockPos counter(GameTestHelper t) {
		BlockPos pos = t.absolutePos(AT);
		BlockState s = Bank.COUNTER.defaultBlockState();
		t.getLevel().setBlock(pos, s, 3);
		Bank.COUNTER.setPlacedBy(t.getLevel(), pos, s, null, ItemStack.EMPTY);
		return pos;
	}

	/** Runs a test with a counter and a player in front of it, and sends the player home. */
	private static void at(GameTestHelper t, BiConsumer<ServerPlayer, BlockPos> what) {
		BlockPos pos = counter(t);
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		try {
			p.setPos(Vec3.atBottomCenterOf(pos.north()));
			p.getInventory().clearContent();
			what.accept(p, pos);
		} finally {
			t.getLevel().getServer().getPlayerList().remove(p);
		}
		t.succeed();
	}

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }
	private static Line line(ServerPlayer p, BlockPos pos, Item item) { return Teller.look(p, pos, false).lines().stream().filter(l -> l.item() == item && l.why() == Why.BUYS).findFirst().orElseThrow(); }
	private static int drops(GameTestHelper t, BlockPos pos) { return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Bank.COUNTER.asItem())).stream().mapToInt(e -> e.getItem().getCount()).sum(); }

	@GameTest public void eitherHalfTakesTheOtherWithItAndDropsOneCounter(GameTestHelper t) {
		for (boolean upper : new boolean[] {false, true}) {
			BlockPos pos = counter(t);
			t.assertTrue(t.getLevel().getBlockState(pos.above()).is(Bank.COUNTER) && t.getLevel().getBlockState(pos.above()).getValue(CounterBlock.HALF) != t.getLevel().getBlockState(pos).getValue(CounterBlock.HALF), "two halves");
			t.getLevel().destroyBlock(upper ? pos.above() : pos, true);
			t.assertTrue(t.getLevel().getBlockState(pos).isAir() && t.getLevel().getBlockState(pos.above()).isAir(), "both halves are gone");
			t.assertValueEqual(drops(t, pos), 1, "counters dropped");
			t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).forEach(ItemEntity::discard);
		}
		t.succeed();
	}

	@GameTest public void breakingByHandDropsOneAndInCreativeModeNothing(GameTestHelper t) {
		at(t, (p, pos) -> {
			for (boolean creative : new boolean[] {false, true}) for (boolean upper : new boolean[] {false, true}) {
				counter(t);
				p.getAbilities().instabuild = creative;
				p.gameMode.destroyBlock(upper ? pos.above() : pos);
				t.assertTrue(t.getLevel().getBlockState(pos).isAir() && t.getLevel().getBlockState(pos.above()).isAir(), "both halves are gone");
				t.assertValueEqual(drops(t, pos), creative ? 0 : 1, "counters dropped" + (creative ? " in creative mode" : ""));
				t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).forEach(ItemEntity::discard);
			}
		});
	}

	@GameTest public void twoClicksInOneTickSellOnce(GameTestHelper t) {
		at(t, (p, pos) -> {
			UUID id = p.getUUID();
			p.getInventory().setItem(0, new ItemStack(Items.REDSTONE, 64));
			p.getInventory().setItem(1, new ItemStack(Items.REDSTONE, 64));
			long before = Money.balance(server(t), id);
			Line l = line(p, pos, Items.REDSTONE);
			Sell stack = new Sell(pos, Optional.of(Items.REDSTONE), false, l.stackWorth());
			Teller.sell(p, stack);
			Teller.sell(p, stack);
			t.assertValueEqual(p.getInventory().countItem(Items.REDSTONE), 64, "the second click saw an old price and sells nothing");
			t.assertValueEqual((Money.balance(server(t), id) - before) * Curve.DOLLAR + Teller.cents(server(t), id), l.stackWorth(), "paid once");
			Sell all = new Sell(pos, Optional.of(Items.REDSTONE), true, 0);
			Teller.sell(p, all);
			Teller.sell(p, all);
			t.assertValueEqual(p.getInventory().countItem(Items.REDSTONE), 0, "all sold");
			t.assertValueEqual((Money.balance(server(t), id) - before) * Curve.DOLLAR + Teller.cents(server(t), id), l.allWorth(), "and each piece paid once");
			Teller.sell(p, new Sell(pos, Optional.of(Items.BREAD), true, 0));
			Teller.sell(p, new Sell(pos, Optional.of(Items.AIR), true, 0));
			t.assertValueEqual((Money.balance(server(t), id) - before) * Curve.DOLLAR + Teller.cents(server(t), id), l.allWorth(), "nothing for bread and air");
		});
	}

	@GameTest public void nobodyDealsWithTheBankFromATournamentOrTheGrave(GameTestHelper t) {
		at(t, (p, pos) -> {
			MinecraftServer s = server(t);
			UUID id = p.getUUID();
			ServerPlayer friend = t.makeMockServerPlayerInLevel();
			UUID other = friend.getUUID();
			s.getPlayerList().remove(friend);
			p.getInventory().setItem(0, new ItemStack(Items.FLINT, 64));
			for (boolean dead : new boolean[] {false, true}) {
				if (dead) p.setHealth(0); else GONE.add(id);
				Teller.open(p, pos);
				Teller.sell(p, new Sell(pos, Optional.of(Items.FLINT), true, 0));
				Teller.sell(p, new Sell(pos, Optional.empty(), true, 0));
				PhoneBank.send(p, other, 20);
				PhoneBank.loan(p, 100);
				GONE.remove(id);
				p.setHealth(20);
				t.assertValueEqual(p.getInventory().getItem(0).getCount(), 64, "flint kept");
				t.assertValueEqual(Money.balance(s, id), Money.START, "money");
				t.assertValueEqual(Loans.owes(s, id), 0L, "no loan");
			}
			Teller.sell(p, new Sell(pos, Optional.of(Items.FLINT), true, 0));
			t.assertTrue(p.getInventory().getItem(0).isEmpty(), "back home it works");
		});
	}

	@GameTest public void shopMoneyPaysTheLoanAndTheBuyerPaysOnce(GameTestHelper t) {
		at(t, (p, pos) -> {
			MinecraftServer s = server(t);
			UUID seller = p.getUUID(), buyer = UUID.randomUUID();
			Loans.borrow(s, seller, 50);
			long before = Money.balance(s, seller);
			t.assertTrue(Money.pay(s, buyer, seller, 45, Money.Source.SHOP, "Bought", "Sold"), "paid");
			t.assertValueEqual(Money.balance(s, buyer), Money.START - 45, "what the buyer has left");
			t.assertValueEqual(Money.balance(s, seller), before, "nothing arrives yet");
			t.assertValueEqual(Loans.owes(s, seller), 15L, "all of it went to the loan");
			Money.pay(s, buyer, seller, 45, Money.Source.SHOP, "Bought", "Sold");
			t.assertValueEqual(Money.balance(s, seller), before + 30, "the rest arrives");
			t.assertValueEqual(Loans.owes(s, seller), 0L, "paid back");
			t.assertValueEqual(Money.account(s, seller).earned(), 90L, "all of it counts as earned");
		});
	}

	@GameTest public void sellingTakesTheThingsAndPaysWhatWasShown(GameTestHelper t) {
		at(t, (p, pos) -> {
			UUID id = p.getUUID();
			p.getInventory().setItem(3, new ItemStack(Items.GOLD_INGOT, 64));
			p.getInventory().setItem(20, new ItemStack(Items.GOLD_INGOT, 40));
			ItemStack named = new ItemStack(Items.GOLD_INGOT, 5);
			named.set(DataComponents.CUSTOM_NAME, Component.literal("Lucky gold"));
			p.getInventory().setItem(8, named);
			long before = Money.balance(server(t), id);
			Line l = line(p, pos, Items.GOLD_INGOT);
			t.assertValueEqual(l.count(), 104, "gold for the bank, without the named one");
			Teller.sell(p, new Sell(pos, Optional.of(Items.GOLD_INGOT), false, l.stackWorth()));
			t.assertValueEqual(p.getInventory().getItem(20).getCount(), 0, "taken from the back first");
			t.assertValueEqual(p.getInventory().getItem(3).getCount(), 40, "then from the hotbar");
			t.assertValueEqual(Money.balance(server(t), id) - before, l.stackWorth() / Curve.DOLLAR, "dollars");
			t.assertValueEqual(Teller.cents(server(t), id), l.stackWorth() % Curve.DOLLAR, "the rest is kept");
			// The second part brings exactly what is missing to the sum shown at first.
			Teller.sell(p, new Sell(pos, Optional.of(Items.GOLD_INGOT), true, 0));
			t.assertValueEqual((Money.balance(server(t), id) - before) * Curve.DOLLAR + Teller.cents(server(t), id), l.allWorth(), "both parts together");
			t.assertValueEqual(p.getInventory().getItem(8).getCount(), 5, "the named gold stays");
			t.assertTrue(Prices.now(server(t), Items.GOLD_INGOT) < Prices.base(Items.GOLD_INGOT), "the price fell");
			t.assertTrue(Prices.now(server(t), Items.GOLD_BLOCK) < Prices.base(Items.GOLD_BLOCK), "also for blocks");
			t.assertValueEqual(Money.account(server(t), id).earned(), Money.balance(server(t), id) - before, "earned");
		});
	}

	@GameTest public void aWorsePriceAsksAgainAndTakesNothing(GameTestHelper t) {
		at(t, (p, pos) -> {
			p.getInventory().setItem(0, new ItemStack(Items.LAPIS_LAZULI, 64));
			long seen = line(p, pos, Items.LAPIS_LAZULI).allWorth(), before = Money.balance(server(t), p.getUUID());
			ServerPlayer other = t.makeMockServerPlayerInLevel();
			other.setPos(Vec3.atBottomCenterOf(pos.north()));
			other.getInventory().setItem(0, new ItemStack(Items.LAPIS_LAZULI, 64));
			Teller.sell(other, new Sell(pos, Optional.of(Items.LAPIS_LAZULI), true, seen));
			server(t).getPlayerList().remove(other);
			Teller.sell(p, new Sell(pos, Optional.of(Items.LAPIS_LAZULI), true, seen));
			t.assertValueEqual(p.getInventory().getItem(0).getCount(), 64, "lapis kept");
			t.assertValueEqual(Money.balance(server(t), p.getUUID()), before, "money");
			long now = line(p, pos, Items.LAPIS_LAZULI).allWorth();
			t.assertTrue(now < seen, "the first sale lowered the price");
			Teller.sell(p, new Sell(pos, Optional.of(Items.LAPIS_LAZULI), true, now));
			t.assertTrue(p.getInventory().getItem(0).isEmpty(), "sold at the new price");
		});
	}

	@GameTest public void nothingIsSoldFromFarAwayOrWithoutACounter(GameTestHelper t) {
		at(t, (p, pos) -> {
			p.getInventory().setItem(0, new ItemStack(Items.COAL, 64));
			Sell all = new Sell(pos, Optional.of(Items.COAL), true, 0);
			p.setPos(Vec3.atBottomCenterOf(pos.offset(40, 0, 0)));
			Teller.sell(p, all);
			t.assertValueEqual(p.getInventory().getItem(0).getCount(), 64, "too far away");
			p.setPos(Vec3.atBottomCenterOf(pos.north()));
			t.getLevel().removeBlock(pos, false);
			Teller.sell(p, all);
			t.assertValueEqual(p.getInventory().getItem(0).getCount(), 64, "the counter is gone");
		});
	}

	@GameTest public void everythingLeavesRareCraftedAndSpecialThings(GameTestHelper t) {
		at(t, (p, pos) -> {
			ItemStack named = new ItemStack(Items.CALCITE, 3);
			named.set(DataComponents.CUSTOM_NAME, Component.literal("My first stone"));
			List<ItemStack> stay = List.of(new ItemStack(Items.ELYTRA), new ItemStack(Items.BREAD, 9), new ItemStack(Items.IRON_PICKAXE), named);
			for (int i = 0; i < stay.size(); i++) p.getInventory().setItem(i, stay.get(i).copy());
			p.getInventory().setItem(10, new ItemStack(Items.CALCITE, 64));
			p.getInventory().setItem(11, new ItemStack(Items.KELP, 64));
			Counter look = Teller.look(p, pos, false);
			long before = Money.balance(server(t), p.getUUID());
			Teller.sell(p, new Sell(pos, Optional.empty(), true, look.everything()));
			t.assertValueEqual(Money.balance(server(t), p.getUUID()) - before, look.everything() / Curve.DOLLAR, "dollars");
			t.assertTrue(p.getInventory().getItem(10).isEmpty() && p.getInventory().getItem(11).isEmpty(), "the raw things are sold");
			for (int i = 0; i < stay.size(); i++) t.assertTrue(ItemStack.matches(stay.get(i), p.getInventory().getItem(i)), stay.get(i) + " stays");
		});
	}

	@GameTest public void theFirstSalesPayTheLoan(GameTestHelper t) {
		at(t, (p, pos) -> {
			UUID id = p.getUUID();
			MinecraftServer s = server(t);
			t.assertTrue(Loans.borrow(s, id, 501) != null, "more than the limit");
			t.assertTrue(Loans.borrow(s, id, -5) != null && Loans.borrow(s, id, 0) != null, "nothing or less");
			t.assertTrue(Loans.borrow(s, id, 500) == null, "borrowed");
			t.assertTrue(Loans.borrow(s, id, 10) != null, "one at a time");
			t.assertValueEqual(Money.balance(s, id), Money.START + 500, "money from the bank");
			t.assertValueEqual(Loans.owes(s, id), 600L, "a fifth more");
			Money.earn(s, id, 100, Money.Source.GIFT, "a gift");
			Money.earn(s, id, 100, Money.Source.JOB, "a job");
			t.assertValueEqual(Loans.owes(s, id), 600L, "only sales pay it back");
			p.getInventory().setItem(0, new ItemStack(Items.WITHER_SKELETON_SKULL));
			long worth = line(p, pos, Items.WITHER_SKELETON_SKULL).allWorth() / Curve.DOLLAR, before = Money.balance(s, id);
			t.assertTrue(worth > 600, "a skull is worth " + worth);
			Teller.sell(p, new Sell(pos, Optional.of(Items.WITHER_SKELETON_SKULL), true, 0));
			t.assertValueEqual(Money.balance(s, id) - before, worth - 600, "what arrives");
			t.assertValueEqual(Loans.owes(s, id), 0L, "paid back");
			// Paying back by hand, with too little at first.
			Loans.borrow(s, id, 400);
			Money.spend(s, id, Money.balance(s, id) - 80, "shopping");
			t.assertValueEqual(Loans.payBack(s, id), 80L, "all there is");
			t.assertValueEqual(Loans.owes(s, id), 400L, "the rest stays");
			t.assertValueEqual(Loans.payBack(s, id), 0L, "nothing left to pay with");
		});
	}

	/** Two friends who buy from each other in circles earn nothing, so the bank must not lend them more for it. */
	@GameTest public void payingEachOtherDoesNotRaiseTheLoan(GameTestHelper t) {
		at(t, (p, pos) -> {
			MinecraftServer s = server(t);
			UUID a = p.getUUID(), b = UUID.randomUUID();
			for (int i = 0; i < 100; i++) {
				t.assertTrue(Money.pay(s, a, b, 100, Money.Source.SHOP, "bought", "sold"), "there");
				t.assertTrue(Money.pay(s, b, a, 100, Money.Source.SHOP, "bought", "sold"), "and back");
			}
			t.assertValueEqual(Money.account(s, a).earned(), 10_000L, "it is income");
			t.assertTrue(Loans.borrow(s, a, 501) != null, "but the bank lends no more than at the start");
			Money.earn(s, a, 10_000, Money.Source.BANK, "sold to the bank");
			t.assertTrue(Loans.borrow(s, a, 5_000) == null, "real sales count");
		});
	}

	/** The victim of a bounty looks at the list before and after and must not see who paid. */
	@GameTest public void theListOfTheRichestDoesNotTellWhoHasJustPaid(GameTestHelper t) {
		at(t, (p, pos) -> {
			MinecraftServer s = server(t);
			ServerPlayer friend = t.makeMockServerPlayerInLevel();
			UUID b = friend.getUUID();
			s.getPlayerList().remove(friend);
			Money.earn(s, b, 5_000, Money.Source.PRIZE, "A prize");
			PhoneBank.morning(s, 1_000);
			List<Person> before = PhoneBank.account(p).people();
			t.assertValueEqual(person(p, b).wealth(), 5_000L, "roughly what they have");
			t.assertTrue(Money.spend(s, b, 2_000, "Bounty"), "paid");
			PhoneBank.morning(s, 1_000);
			t.assertValueEqual(PhoneBank.account(p).people(), before, "the list on the same game day");
			PhoneBank.morning(s, 1_001);
			t.assertValueEqual(person(p, b).wealth(), 2_000L, "the next day, and not to the dollar");
			t.assertValueEqual(PhoneBank.account(p).balance(), Money.balance(s, p.getUUID()), "one's own money is always exact");
		});
	}
	private static Person person(ServerPlayer p, UUID who) { return PhoneBank.account(p).people().stream().filter(x -> x.id().equals(who)).findFirst().orElseThrow(); }

	@GameTest public void moneyReachesAFriendExactlyOnce(GameTestHelper t) {
		at(t, (p, pos) -> {
			MinecraftServer s = server(t);
			ServerPlayer friend = t.makeMockServerPlayerInLevel();
			UUID a = p.getUUID(), b = friend.getUUID();
			s.getPlayerList().remove(friend);
			PhoneBank.send(p, b, 101);
			PhoneBank.send(p, b, -50);
			PhoneBank.send(p, b, 0);
			PhoneBank.send(p, a, 10);
			PhoneBank.send(p, UUID.randomUUID(), 10);
			t.assertTrue(Money.balance(s, a) == Money.START && Money.balance(s, b) == Money.START, "nothing of that is possible");
			PhoneBank.send(p, b, 60);
			PhoneBank.send(p, b, 60);
			t.assertValueEqual(Money.balance(s, a), Money.START - 60, "sent, and a double click is one payment");
			t.assertValueEqual(Money.balance(s, b), Money.START + 60, "arrived, also while they are away");
			t.assertValueEqual(Money.account(s, b).earned(), 0L, "a gift is not earned");
		});
	}

	@GameTest public void everyThingInTheTableHasAPrice(GameTestHelper t) {
		Rates.TABLE.things().forEach(x -> {
			t.assertTrue(Rates.main(x) != Items.AIR && Math.abs(Prices.base(Rates.main(x)) - x.price()) < 1e-6, x.id());
			t.assertTrue(!Rates.title(x).isBlank() && !Rates.title(x).contains("item.minecraft"), "name of " + x.id());
		});
		t.assertTrue(Prices.base(Items.BREAD) == 0 && Prices.now(server(t), Items.BREAD) == 0, "bread is for shops");
		t.succeed();
	}
}
