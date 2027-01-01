package dev.season.test.cars;

import dev.season.api.Money;
import dev.season.cars.Car;
import dev.season.cars.CarsNet;
import dev.season.cars.Garage;
import dev.season.cars.Model;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Cars on a real server: buying, keys, driving over blocks and into walls, what lies in them, and that nothing gets lost. Every test has a road of its own, high above the others. */
public class CarsTest {
	private static final int LONG = 34, WIDE = 11;

	private static MinecraftServer server(GameTestHelper t) { return t.getLevel().getServer(); }
	private static BlockPos road(GameTestHelper t, int floor) { return t.absolutePos(new BlockPos(0, 30 + floor * 14, 0)); }
	private static void lay(GameTestHelper t, BlockPos at, Block of) { for (int x = -16; x <= 32; x += 16) for (int z = -16; z <= LONG + 16; z += 16) t.getLevel().setChunkForced((at.getX() + x) >> 4, (at.getZ() + z) >> 4, true); for (int x = 0; x < WIDE; x++) for (int z = 0; z < LONG; z++) for (int y = -1; y < 9; y++) t.getLevel().setBlock(at.offset(x, y, z), (y < 0 ? of : Blocks.AIR).defaultBlockState(), 2); }

	private static ServerPlayer player(GameTestHelper t, BlockPos at, long money) {
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		p.setPos(Vec3.atBottomCenterOf(at));
		p.setYRot(0);
		p.getInventory().clearContent();
		Money.spend(server(t), p.getUUID(), Money.balance(server(t), p.getUUID()), "test");
		Money.earn(server(t), p.getUUID(), money, Money.Source.GIFT, "test");
		return p;
	}

	private static Car bought(GameTestHelper t, ServerPlayer p, Model m) {
		t.assertTrue(Garage.buy(p, m).isEmpty(), Component.literal("buying " + m + " failed"));
		UUID id = Garage.of(server(t), p.getUUID()).getLast().id();
		Car c = Garage.body(id);
		t.assertTrue(c != null, Component.literal("no body of the car"));
		return c;
	}

	/** Puts it at the start of the road, as if it had been driven there. */
	private static void start(Car c, BlockPos road) { c.setPos(road.getX() + WIDE / 2.0, road.getY(), road.getZ() + 4); c.setYRot(0); c.settle(); }

	@GameTest(maxTicks = 60) public void aCarCostsMoneyAndStandsThere(GameTestHelper t) {
		BlockPos r = road(t, 0);
		lay(t, r, Blocks.STONE);
		ServerPlayer p = player(t, r.offset(5, 0, 12), Model.PRICE - 1);
		t.assertFalse(Garage.buy(p, Model.ACCENT).isEmpty(), Component.literal("too cheap"));
		Money.earn(server(t), p.getUUID(), 11, Money.Source.GIFT, "test");
		Car c = bought(t, p, Model.ACCENT);
		t.assertValueEqual(Money.balance(server(t), p.getUUID()), 10L, Component.literal("money left"));
		t.assertTrue(c.distanceTo(p) < 15 && c.model() == Model.ACCENT, Component.literal("it stands nearby"));
		double y = c.getY();
		t.runAfterDelay(30, () -> { t.assertTrue(Math.abs(c.getY() - y) < .05 && !c.isRemoved(), Component.literal("it stays where it is: " + (c.getY() - y))); t.succeed(); });
	}

	@GameTest(maxTicks = 60) public void onlyWhoHasAKeyDrives(GameTestHelper t) {
		BlockPos r = road(t, 1);
		lay(t, r, Blocks.STONE);
		ServerPlayer p = player(t, r.offset(5, 0, 12), Model.PRICE), q = player(t, r.offset(6, 0, 12), 0);
		Car c = bought(t, p, Model.G80);
		c.interact(q, InteractionHand.MAIN_HAND);
		t.assertFalse(q.isPassenger(), Component.literal("a stranger got in"));
		c.interact(p, InteractionHand.MAIN_HAND);
		c.interact(q, InteractionHand.MAIN_HAND);
		t.assertTrue(p.getVehicle() == c && q.getVehicle() == c && c.getFirstPassenger() == p, Component.literal("with the owner one may ride along"));
		CarsNet.Step s = new CarsNet.Step(c.getId(), c.getX(), c.getY(), c.getZ() + .5, 0, 0, 0, 10, .5f, 0);
		t.assertFalse(CarsNet.step(q, s), Component.literal("a passenger steered"));
		p.stopRiding();
		t.assertFalse(CarsNet.step(q, s), Component.literal("a stranger left alone in it drove away"));
		Garage.allow(server(t), p.getUUID(), q.getUUID(), true);
		t.assertTrue(CarsNet.step(q, s), Component.literal("with a key they may"));
		Garage.allow(server(t), p.getUUID(), q.getUUID(), false);
		t.assertFalse(q.isPassenger(), Component.literal("without the key they have to get out"));
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void theServerBelievesNoNonsense(GameTestHelper t) {
		BlockPos r = road(t, 2);
		lay(t, r, Blocks.STONE);
		ServerPlayer p = player(t, r.offset(5, 0, 12), Model.PRICE);
		Car c = bought(t, p, Model.HILUX);
		start(c, r);
		p.startRiding(c);
		Vec3 at = c.position();
		t.assertTrue(p.getVehicle() == c && CarsNet.step(p, new CarsNet.Step(c.getId(), at.x, at.y, at.z, 0, 0, 0, 0, .5f, 0)), Component.literal("something possible"));
		t.assertFalse(CarsNet.step(p, new CarsNet.Step(c.getId(), at.x, at.y, at.z + 9, 0, 0, 0, 10, .5f, 0)), Component.literal("too fast"));
		t.assertFalse(CarsNet.step(p, new CarsNet.Step(c.getId(), at.x, at.y + 3, at.z, 0, 0, 0, 10, .5f, 0)), Component.literal("flying"));
		t.assertFalse(CarsNet.step(p, new CarsNet.Step(c.getId(), Double.NaN, at.y, at.z, 0, 0, 0, 10, .5f, 0)), Component.literal("no number"));
		for (int y = 0; y < 3; y++) for (int x = 0; x < WIDE; x++) t.getLevel().setBlock(r.offset(x, y, 5), Blocks.STONE.defaultBlockState(), 2);
		t.assertFalse(CarsNet.step(p, new CarsNet.Step(c.getId(), at.x, at.y, at.z + 1, 0, 0, 0, 10, .5f, 0)), Component.literal("through a wall"));
		t.assertTrue(c.position().equals(at), Component.literal("it did not move"));
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void itClimbsOneBlockAndTwoStopIt(GameTestHelper t) {
		for (Model m : Model.values()) {
			BlockPos r = road(t, 3);
			lay(t, r, Blocks.STONE);
			for (int x = 0; x < WIDE; x++) for (int z = 12; z < LONG; z++) t.getLevel().setBlock(r.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 2);
			for (int x = 0; x < WIDE; x++) for (int y = 1; y < 3; y++) t.getLevel().setBlock(r.offset(x, y, 26), Blocks.STONE.defaultBlockState(), 2);
			Car c = new Car(dev.season.cars.Cars.CAR, t.getLevel());
			dev.season.test.cars.Peek.model(c, m);
			start(c, r);
			boolean hit = false;
			double far = -Double.MAX_VALUE;
			for (int i = 0; i < 260; i++) { hit |= c.roll(.5, 0, false); far = Math.max(far, c.getZ()); }
			t.assertTrue(Math.abs(c.getY() - r.getY() - 1) < .05, Component.literal(m + " did not get up: " + (c.getY() - r.getY())));
			t.assertTrue(hit && far + m.length / 2 < r.getZ() + 26.6 && far > r.getZ() + 20, Component.literal(m + " at the wall: " + (far - r.getZ())));
			t.assertTrue(t.getLevel().getBlockState(r.offset(5, 1, 26)).is(Blocks.STONE), Component.literal("the wall is still there"));
		}
		t.succeed();
	}

	@GameTest(maxTicks = 60) public void grassAndSandAreSlower(GameTestHelper t) {
		BlockPos r = road(t, 4);
		double[] way = new double[3];
		Block[] of = { Blocks.STONE, Blocks.GRASS_BLOCK, Blocks.SANDSTONE };
		for (int i = 0; i < 3; i++) {
			lay(t, r, of[i]);
			if (i == 2) for (int x = 0; x < WIDE; x++) for (int z = 0; z < LONG; z++) t.getLevel().setBlock(r.offset(x, -1, z), Blocks.SNOW_BLOCK.defaultBlockState(), 2);
			Car c = new Car(dev.season.cars.Cars.CAR, t.getLevel());
			dev.season.test.cars.Peek.model(c, Model.ACCENT);
			start(c, r);
			for (int k = 0; k < 50; k++) c.roll(1, 0, false);
			way[i] = c.getZ() - r.getZ();
		}
		t.assertTrue(way[0] > way[1] + .5 && way[1] > way[2] + .3, Component.literal("stone " + way[0] + ", grass " + way[1] + ", snow " + way[2]));
		t.succeed();
	}

	@GameTest(maxTicks = 140) public void whatLiesInItStaysInIt(GameTestHelper t) {
		BlockPos r = road(t, 5);
		lay(t, r, Blocks.STONE);
		ServerPlayer p = player(t, r.offset(5, 0, 12), Model.PRICE + Model.TOW);
		Car c = bought(t, p, Model.SILVERADO);
		p.setShiftKeyDown(true);
		c.interact(p, InteractionHand.MAIN_HAND);
		t.assertTrue(p.containerMenu instanceof ChestMenu m && m.getRowCount() == 6, Component.literal("the bed is open"));
		t.assertTrue(java.util.Arrays.stream(new Model[] { Model.SILVERADO, Model.HILUX }).allMatch(x -> x.slots == 54), Component.literal("pickups carry most"));
		((ChestMenu) p.containerMenu).getContainer().setItem(7, new ItemStack(Items.DIAMOND, 33));
		p.closeContainer();
		p.setShiftKeyDown(false);
		UUID id = Garage.of(server(t), p.getUUID()).getFirst().id();
		t.assertValueEqual(Garage.get(server(t), id).things().get(7).getCount(), 33, Component.literal("saved"));
		t.assertTrue(Garage.tow(p, id).isEmpty(), Component.literal("towed"));
		Car now = Garage.body(id);
		t.assertTrue(now != null && now != c && c.isRemoved(), Component.literal("there is one car, not two"));
		p.setShiftKeyDown(true);
		now.interact(p, InteractionHand.MAIN_HAND);
		t.assertTrue(((ChestMenu) p.containerMenu).getContainer().getItem(7).getCount() == 33, Component.literal("the diamonds came along"));
		p.closeContainer();
		// A body that vanishes, as when nobody is near for a while, comes back with everything.
		now.discard();
		t.runAfterDelay(90, () -> { Car again = Garage.body(id); t.assertTrue(again != null && again != now && again.model() == Model.SILVERADO, Component.literal("it came back")); t.succeed(); });
	}

	@GameTest(maxTicks = 60) public void twoCarsDoNotDriveThroughEachOther(GameTestHelper t) {
		BlockPos r = road(t, 6);
		lay(t, r, Blocks.STONE);
		ServerPlayer p = player(t, r.offset(5, 0, 12), Model.PRICE * 2);
		Car c = bought(t, p, Model.HILUX);
		start(c, r);
		c.drive().gear = 2;
		c.drive().ahead = 8;
		int i = 0;
		// What the driver's game works out, the server accepts step by step.
		p.startRiding(c);
		for (; i < 30; i++) { Vec3 was = c.position(); c.roll(.6, .15, false); Vec3 now = c.position(); float yaw = c.getYRot(), pitch = c.getXRot(); c.setPos(was); t.assertTrue(CarsNet.step(p, new CarsNet.Step(c.getId(), now.x, now.y, now.z, yaw, pitch, 0, 8, .5f, 0)), Component.literal("step " + i + " refused")); c.setPos(now); }
		t.assertTrue(c.getZ() > r.getZ() + 12, Component.literal("a bought car drives: " + (c.getZ() - r.getZ())));
		p.stopRiding();
		start(c, r);
		p.setPos(Vec3.atBottomCenterOf(r.offset(5, 0, 22)));
		UUID first = Garage.of(server(t), p.getUUID()).getFirst().id();
		t.assertTrue(Garage.buy(p, Model.ACCENT).isEmpty(), Component.literal("the second one"));
		Car d = Garage.of(server(t), p.getUUID()).stream().filter(o -> !o.id().equals(first)).map(o -> Garage.body(o.id())).findFirst().orElseThrow();
		d.setPos(r.getX() + WIDE / 2.0, r.getY(), r.getZ() + 18);
		d.setYRot(0);
		d.settle();
		c.drive().gear = 1;
		boolean hit = false;
		for (int k = 0; k < 120; k++) hit |= c.roll(.8, 0, false);
		t.assertTrue(hit && d.getZ() - c.getZ() > (c.model().length + d.model().length) / 2 - .6, Component.literal("they are " + (d.getZ() - c.getZ()) + " apart"));
		t.succeed();
	}
}
