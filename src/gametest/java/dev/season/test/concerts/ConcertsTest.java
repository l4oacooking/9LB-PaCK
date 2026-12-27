package dev.season.test.concerts;

import dev.season.Season;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.concerts.Concerts;
import dev.season.concerts.GateBlock;
import dev.season.concerts.GateBlockEntity;
import dev.season.concerts.PosterBlock;
import dev.season.concerts.TicketItem;
import dev.season.concerts.Till;
import dev.season.concerts.Tour;
import dev.season.concerts.Tours;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Tickets, the way to the stage and home, and the turnstile, on a real server. */
public class ConcertsTest {
	/** Players who are in a tournament, as far as the others know. */
	private static final Set<UUID> AWAY = new HashSet<>();
	static { Away.when(p -> AWAY.contains(p.getUUID())); }

	private static void check(GameTestHelper t, boolean ok, String what) { t.assertTrue(ok, Component.literal(what)); }

	private static ServerPlayer player(GameTestHelper t, double x, double y, double z) {
		@SuppressWarnings("removal") ServerPlayer p = t.makeMockServerPlayerInLevel();
		Vec3 at = t.absoluteVec(new Vec3(x, y, z));
		p.snapTo(at.x, at.y, at.z, 0, 0);
		p.setOnGround(true);
		return p;
	}
	private static void floor(GameTestHelper t) { for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) t.setBlock(new BlockPos(x, 0, z), Blocks.STONE); }
	private static void gone(MinecraftServer server, ServerPlayer... all) { for (ServerPlayer p : all) server.getPlayerList().remove(p); }
	private static ItemStack ticket(ServerPlayer p) { for (ItemStack s : p.getInventory()) if (s.is(Concerts.TICKET)) return s; return ItemStack.EMPTY; }

	/** Announces a concert at the host's place. Returns its number. */
	private static int concert(GameTestHelper t, MinecraftServer server, ServerPlayer host, long in, long price) {
		check(t, Tours.name(server, host, "Test tour", 1) == null, "named");
		check(t, Tours.announce(server, host, "Yard", in, Tour.SHORTEST, price) != null, "not without a place");
		String no = Tours.here(server, host);
		check(t, no == null, "place marked: " + no);
		no = Tours.announce(server, host, "Yard", in, Tour.SHORTEST, price);
		check(t, no == null, "announced: " + no);
		return Tours.BOOK.get(server).tourOf(host.getUUID()).orElseThrow().stops().getFirst().id();
	}

	private static void begunBefore(MinecraftServer server, int id, long ago) {
		Tour.Stop on = Tours.BOOK.get(server).stop(id).orElseThrow();
		Tours.BOOK.set(server, Tours.BOOK.get(server).with(new Tour.Stop(on.id(), on.name(), on.place(), on.at(), on.length(), on.price(), on.state(), Clock.now(server) - ago, on.ended(), on.told(), on.sold())));
	}

	@GameTest(maxTicks = 100) public void aConcertFromTicketToHome(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 6.5, 1, 6.5), guest = player(t, 1.5, 1, 1.5);
		long hostHad = Money.balance(server, host.getUUID()), guestHad = Money.balance(server, guest.getUUID());
		int id = concert(t, server, host, 0, 30);
		check(t, Tours.go(server, guest, id) != null, "nobody gets in without a ticket");
		check(t, Tours.buy(server, host, id, 30, 0) != null, "the host needs no ticket");
		check(t, Tours.buy(server, guest, id, 29, 0) != null, "a price that was not shown is not taken");
		check(t, Tours.buy(server, guest, id, 30, 0) == null && Tours.buy(server, guest, id, 30, 0) != null, "a double click buys one");
		check(t, Money.balance(server, guest.getUUID()) == guestHad - 30, "paid once");
		check(t, !ticket(guest).isEmpty(), "has a ticket");
		for (int i = 0; i < 4; i++) Tours.tick(server);
		check(t, Money.balance(server, host.getUUID()) == hostHad + 30, "the host has the money, once: " + Money.balance(server, host.getUUID()));
		check(t, Tours.cancel(server, host, id) != null, "too late to cancel");
		Vec3 before = guest.position();
		String no = Tours.go(server, guest, id);
		check(t, no == null, "goes: " + no);
		check(t, guest.position().distanceTo(host.position()) < 1, "is at the stage: " + guest.position());
		check(t, ticket(guest).getOrDefault(Concerts.TORN, 0) == TicketItem.USED, "the ticket is torn");
		check(t, Tours.go(server, guest, id) != null, "not twice");
		guest.setOnGround(true);
		no = Tours.home(server, guest);
		check(t, no == null, "goes home: " + no);
		check(t, guest.position().distanceTo(before) < .01, "exactly where they were");
		guest.setOnGround(true);
		check(t, Tours.home(server, guest) != null, "home works once");
		check(t, Tours.go(server, guest, id) == null, "may come back with the torn ticket while it is on");
		check(t, Tours.end(server, host, id) != null, "who is paid does not leave after a second");
		// Five minutes later. The clock itself belongs to everybody, so only this concert is told.
		begunBefore(server, id, Tour.SHORTEST);
		check(t, Tours.end(server, host, id) == null, "ended");
		check(t, Money.balance(server, host.getUUID()) == hostHad + 30, "nothing is paid again at the end");
		guest.setOnGround(true);
		check(t, Tours.home(server, guest) == null, "home still works for a while");
		gone(server, host, guest);
		t.succeed();
	}

	@GameTest(maxTicks = 100) public void aCancelledConcertGivesEverythingBack(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 6.5, 1, 6.5), a = player(t, 1.5, 1, 1.5), b = player(t, 2.5, 1, 1.5);
		long hostHad = Money.balance(server, host.getUUID()), had = Money.balance(server, a.getUUID());
		int id = concert(t, server, host, 24000, 40);
		check(t, Tours.buy(server, a, id, 40, 0) == null && Tours.buy(server, a, id, 40, 1) == null, "two tickets");
		check(t, Tours.buy(server, a, id, 40, 2) != null, "no money for a third");
		TicketItem.Info info = ticket(a).get(Concerts.TICKET_INFO);
		Tours.carried(server, b, info);
		Tour.Sold sold = Tours.BOOK.get(server).stop(id).orElseThrow().ticket(info.number()).orElseThrow();
		check(t, sold.holder().equals(b.getUUID()) && sold.payer().equals(a.getUUID()), "a ticket can be given away");
		check(t, Tours.go(server, b, id) != null, "the doors are closed until the day");
		check(t, Tours.cancel(server, a, id) != null, "only the host can cancel");
		check(t, Tours.cancel(server, host, id) == null, "cancelled");
		check(t, Tours.cancel(server, host, id) != null, "only once");
		check(t, Money.balance(server, a.getUUID()) == had, "all money is back: " + Money.balance(server, a.getUUID()));
		check(t, Money.balance(server, host.getUUID()) == hostHad, "the host has earned nothing");
		check(t, Tours.carried(server, a, info) == TicketItem.CANCELLED, "the ticket is void");
		gone(server, host, a, b);
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void freeTicketsAreOnePerPlayer(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 6.5, 1, 6.5), a = player(t, 1.5, 1, 1.5);
		int id = concert(t, server, host, 24000, 0);
		check(t, Tours.buy(server, a, id, 0, 0) == null, "one is fine");
		for (int had = 0; had < 5; had++) check(t, Tours.buy(server, a, id, 0, had) != null, "a second one is not");
		check(t, Tours.BOOK.get(server).stop(id).orElseThrow().sold().size() == 1, "one ticket");
		check(t, Tours.drop(server, host) != null, "a tour with tickets cannot just be ended");
		check(t, Tours.cancel(server, host, id) == null, "cancelled");
		check(t, Tours.here(server, host) == null && Tours.announce(server, host, "Again", 0, Tour.SHORTEST, 0) == null, "the same tour goes on after that");
		Tour tour = Tours.BOOK.get(server).tourOf(host.getUUID()).orElseThrow();
		check(t, Tours.cancel(server, host, tour.stops().stream().filter(Tour.Stop::open).findFirst().orElseThrow().id()) == null, "cancelled, too");
		check(t, Tours.here(server, host) == null && Tours.announce(server, host, "And again", 0, Tour.SHORTEST, 0) != null, "nobody lets all phones ring again and again");
		String no = Tours.drop(server, host);
		check(t, no == null, "now it can be ended: " + no);
		check(t, Tours.name(server, host, "Next tour", 1) == null && Tours.here(server, host) == null && Tours.announce(server, host, "And again", 0, Tour.SHORTEST, 0) != null, "a new tour does not help");
		check(t, Tours.drop(server, host) == null, "thrown away");
		check(t, Tours.BOOK.get(server).tourOf(host.getUUID()).isEmpty(), "and the next one can begin");
		gone(server, host, a);
		t.succeed();
	}

	/** In a tournament "Home" does not work, so its time does not run out there. */
	@GameTest(maxTicks = 60) public void homeWaitsForTheEndOfATournament(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 6.5, 1, 6.5), a = player(t, 1.5, 1, 1.5), b = player(t, 2.5, 1, 1.5);
		int id = concert(t, server, host, 0, 0);
		for (ServerPlayer p : List.of(a, b)) check(t, Tours.buy(server, p, id, 0, 0) == null, "a ticket");
		for (int i = 0; i < 4; i++) Tours.tick(server);
		for (ServerPlayer p : List.of(a, b)) { String no = Tours.go(server, p, id); check(t, no == null, "goes: " + no); }
		AWAY.add(a.getUUID());
		check(t, Tours.end(server, host, id) == null, "ended");
		long now = Clock.now(server);
		check(t, trip(server, a).until() == -Tour.HOME, "the time of somebody in a tournament does not begin: " + trip(server, a).until());
		check(t, trip(server, b).until() == now + Tour.HOME, "the time of somebody else does");
		AWAY.add(b.getUUID());
		Tours.tick(server);
		check(t, trip(server, a).until() == -Tour.HOME && trip(server, b).until() == -Tour.HOME, "both wait");
		AWAY.clear();
		Tours.tick(server);
		check(t, trip(server, a).until() == now + Tour.HOME && trip(server, b).until() == now + Tour.HOME, "back in the world it runs again");
		gone(server, host, a, b);
		t.succeed();
	}
	private static Tour.Trip trip(MinecraftServer server, ServerPlayer p) { return Tours.BOOK.get(server).trips().get(p.getUUID()); }

	/** The bags of the money cart are carried on foot. */
	@GameTest(maxTicks = 60) public void nobodyTravelsWithAMoneyBag(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 6.5, 1, 6.5), a = player(t, 1.5, 1, 1.5);
		int id = concert(t, server, host, 0, 0);
		check(t, Tours.buy(server, a, id, 0, 0) == null, "a ticket");
		ItemStack bag = new ItemStack(BuiltInRegistries.ITEM.getValue(Season.id("events_money_bag")));
		a.getInventory().setItem(20, bag.copy());
		Vec3 before = a.position();
		check(t, Tours.go(server, a, id) != null && a.position().equals(before), "not to the concert");
		a.getInventory().setItem(20, ItemStack.EMPTY);
		String no = Tours.go(server, a, id);
		check(t, no == null, "without it: " + no);
		a.setOnGround(true);
		a.getInventory().setItem(20, bag.copy());
		check(t, Tours.home(server, a) != null, "and not home");
		a.getInventory().setItem(20, ItemStack.EMPTY);
		no = Tours.home(server, a);
		check(t, no == null, "without it: " + no);
		gone(server, host, a);
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void aHostWhoDoesNotComePaysBack(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 6.5, 1, 6.5), a = player(t, 1.5, 1, 1.5);
		long hostHad = Money.balance(server, host.getUUID()), had = Money.balance(server, a.getUUID());
		int id = concert(t, server, host, 0, 35);
		check(t, Tours.buy(server, a, id, 35, 0) == null, "bought");
		gone(server, host, a);
		Tour.Stop s = Tours.BOOK.get(server).stop(id).orElseThrow();
		for (int i = 0; i < 4; i++) Tours.step(server, id, s.at() + 1);
		check(t, Tours.BOOK.get(server).stop(id).orElseThrow().state() == Tour.State.PLANNED, "everybody waits");
		Tours.step(server, id, s.at() + Tour.WAIT + 1);
		check(t, Tours.BOOK.get(server).stop(id).orElseThrow().state() == Tour.State.CANCELLED, "nobody came");
		check(t, Money.balance(server, a.getUUID()) == had, "the money is back, also for somebody who is offline");
		check(t, Money.balance(server, host.getUUID()) == hostHad, "and the host has nothing");
		t.succeed();
	}

	private static GateBlockEntity gate(GameTestHelper t, UUID owner, long price, List<UUID> guests) {
		BlockState s = Concerts.GATE.defaultBlockState().setValue(GateBlock.FACING, Direction.SOUTH);
		t.setBlock(new BlockPos(3, 1, 3), s);
		t.setBlock(new BlockPos(3, 2, 3), s.setValue(GateBlock.HALF, DoubleBlockHalf.UPPER));
		GateBlockEntity g = t.getBlockEntity(new BlockPos(3, 1, 3), GateBlockEntity.class);
		g.owner(owner);
		g.set("Test", price, guests);
		return g;
	}
	/** Whether somebody could walk straight through the middle of the gate from where they stand. */
	private static boolean open(GameTestHelper t, ServerPlayer p) {
		for (int y = 1; y < 3; y++) {
			BlockPos pos = t.absolutePos(new BlockPos(3, y, 3));
			var shape = t.getLevel().getBlockState(pos).getCollisionShape(t.getLevel(), pos, CollisionContext.of(p));
			AABB way = new AABB(pos.getX() + .2, pos.getY() + .1, pos.getZ() + .3, pos.getX() + .8, pos.getY() + .7, pos.getZ() + .7);
			if (!shape.isEmpty() && shape.move(pos).toAabbs().stream().anyMatch(b -> b.intersects(way))) return false;
		}
		return true;
	}
	private static void step(GameTestHelper t, GateBlockEntity g, ServerPlayer p, double z) { Vec3 at = t.absoluteVec(new Vec3(3.5, 1, z)); p.snapTo(at.x, at.y, at.z, 0, 0); g.tick(t.getLevel()); }

	@GameTest(maxTicks = 60) public void theGateTakesMoneyOnceAndLetsInOnce(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer owner = player(t, 6.5, 1, 6.5), friend = player(t, 3.5, 1, 5), guest = player(t, 3.5, 1, 5);
		long ownerHad = Money.balance(server, owner.getUUID()), had = Money.balance(server, guest.getUUID());
		GateBlockEntity g = gate(t, owner.getUUID(), 25, List.of(friend.getUUID()));
		check(t, open(t, friend) && !open(t, guest), "friends go free, others do not");
		step(t, g, guest, 3.9);
		check(t, !open(t, guest), "also not when leaning against it");
		check(t, g.pay(guest, 24) != null && Money.balance(server, guest.getUUID()) == had, "not for more than the price they have seen");
		check(t, g.pay(guest, 25) == null && g.pay(guest, 25) != null, "paid, and only once");
		check(t, Money.balance(server, guest.getUUID()) == had - 25 && open(t, guest), "open now");
		check(t, Money.balance(server, owner.getUUID()) == ownerHad, "the owner gets it when they are in");
		for (double z = 5; z > 2; z -= .2) step(t, g, guest, z);
		check(t, Money.balance(server, owner.getUUID()) == ownerHad + 25, "the owner has it");
		check(t, open(t, guest), "everybody can leave");
		step(t, g, guest, 5);
		check(t, !open(t, guest), "the second time costs again");
		check(t, g.pay(guest, 25) == null, "paid again");
		t.getLevel().destroyBlock(t.absolutePos(new BlockPos(3, 2, 3)), false);
		t.assertBlockPresent(Blocks.AIR, new BlockPos(3, 1, 3));
		check(t, Money.balance(server, guest.getUUID()) == had - 25, "money back when the gate is taken away: " + Money.balance(server, guest.getUUID()));
		gone(server, owner, friend, guest);
		t.succeed();
	}

	/** From in front of the gate to behind it in one tick, with a changed game or on a slow server. */
	@GameTest(maxTicks = 60) public void theGateNoticesWhoIsFast(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer owner = player(t, 6.5, 1, 6.5), guest = player(t, 3.5, 1, 4.4);
		long ownerHad = Money.balance(server, owner.getUUID());
		GateBlockEntity g = gate(t, owner.getUUID(), 10, List.of());
		check(t, g.pay(guest, 10) == null, "paid");
		step(t, g, guest, 2.6);
		check(t, Money.balance(server, owner.getUUID()) == ownerHad + 10 && !g.paid(guest.getUUID()), "right after paying");
		step(t, g, guest, 4.4);
		check(t, !open(t, guest), "the second time costs again");
		check(t, g.pay(guest, 10) == null, "paid again");
		step(t, g, guest, 4.4);
		step(t, g, guest, 3.2);
		step(t, g, guest, 2.6);
		check(t, Money.balance(server, owner.getUUID()) == ownerHad + 20 && !g.paid(guest.getUUID()), "a tick later, with one stop in the gate");
		gone(server, owner, guest);
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void whoPaysAndNeverGoesInGetsItBack(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer owner = player(t, 6.5, 1, 6.5), guest = player(t, 3.5, 1, 5);
		long ownerHad = Money.balance(server, owner.getUUID()), had = Money.balance(server, guest.getUUID());
		GateBlockEntity g = gate(t, owner.getUUID(), 25, List.of());
		check(t, g.pay(guest, 25) == null, "paid");
		var saved = g.saveCustomOnly(t.getLevel().registryAccess());
		check(t, !saved.contains("paid"), "the money is not in the block, where a crash or a truck could copy it: " + saved);
		gone(server, guest);
		Till.giveBackOld(server, Clock.now(server) + Till.WAIT);
		check(t, Money.balance(server, guest.getUUID()) == had - 25, "it waits for a day");
		for (int i = 0; i < 3; i++) Till.giveBackOld(server, Clock.now(server) + Till.WAIT + 1);
		check(t, Money.balance(server, guest.getUUID()) == had, "then it comes back, once");
		g.tick(t.getLevel());
		check(t, !g.paid(guest.getUUID()), "and the gate knows");
		t.getLevel().destroyBlock(t.absolutePos(new BlockPos(3, 1, 3)), false);
		check(t, Money.balance(server, guest.getUUID()) == had && Money.balance(server, owner.getUUID()) == ownerHad, "nothing more when the gate goes");
		gone(server, owner);
		t.succeed();
	}

	/** Minecraft writes the kind of a block under "id", so the gate's own must not be there. In a gate from before 0.3.0 it is lost and has to be made anew. */
	@GameTest(maxTicks = 40) public void theGateKnowsItselfAfterARestart(GameTestHelper t) {
		GateBlockEntity g = gate(t, UUID.randomUUID(), 25, List.of());
		net.minecraft.core.HolderLookup.Provider all = t.getLevel().registryAccess();
		net.minecraft.nbt.CompoundTag before = g.saveCustomOnly(all), saved = g.saveWithFullMetadata(all);
		net.minecraft.world.level.block.entity.BlockEntity again = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(g.getBlockPos(), g.getBlockState(), saved, all);
		t.assertTrue(again != null && again.saveCustomOnly(all).equals(before) && before.contains("gate"), "the same after a restart: " + before + " and " + (again == null ? null : again.saveCustomOnly(all)));
		saved.remove("gate");
		GateBlockEntity old = (GateBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(g.getBlockPos(), g.getBlockState(), saved, all);
		t.getLevel().setBlockEntity(old);
		t.runAfterDelay(3, () -> { t.assertTrue(old.saveCustomOnly(all).contains("gate"), "an old gate gets a new one"); t.succeed(); });
	}

	@GameTest(maxTicks = 40) public void onlyTheOwnerBreaksTheGate(GameTestHelper t) {
		floor(t);
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer owner = player(t, 6.5, 1, 6.5), other = player(t, 1.5, 1, 6.5);
		gate(t, owner.getUUID(), 25, List.of());
		for (int y = 1; y < 3; y++) {
			BlockPos pos = t.absolutePos(new BlockPos(3, y, 3));
			BlockState s = t.getLevel().getBlockState(pos);
			check(t, s.getDestroyProgress(owner, t.getLevel(), pos) > 0 && s.getDestroyProgress(other, t.getLevel(), pos) == 0, "half " + y);
		}
		gone(server, owner, other);
		t.succeed();
	}

	@GameTest(maxTicks = 40) public void aPosterNeedsItsWallAndDropsOnce(GameTestHelper t) {
		floor(t);
		for (int y = 1; y < 3; y++) t.setBlock(new BlockPos(3, y, 2), Blocks.STONE);
		BlockState s = Concerts.POSTER.defaultBlockState().setValue(PosterBlock.FACING, Direction.SOUTH);
		t.setBlock(new BlockPos(3, 1, 3), s);
		t.setBlock(new BlockPos(3, 2, 3), s.setValue(PosterBlock.HALF, DoubleBlockHalf.UPPER));
		t.setBlock(new BlockPos(3, 2, 2), Blocks.AIR);
		t.runAfterDelay(5, () -> {
			t.assertBlockPresent(Blocks.AIR, new BlockPos(3, 1, 3));
			t.assertBlockPresent(Blocks.AIR, new BlockPos(3, 2, 3));
			int n = t.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(t.absolutePos(new BlockPos(3, 1, 3))).inflate(3)).stream().mapToInt(e -> e.getItem().getCount()).sum();
			check(t, n == 1, "one poster, not " + n);
			t.succeed();
		});
	}
}
