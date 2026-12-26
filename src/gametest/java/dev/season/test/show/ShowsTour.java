package dev.season.test.show;

import dev.groovebox.dj.Booth;
import dev.season.api.Money;
import dev.season.client.phone.PhoneApps;
import dev.season.concerts.Concerts;
import dev.season.concerts.Depot;
import dev.season.concerts.Msg;
import dev.season.concerts.Tours;
import dev.season.concerts.Trucks;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

/** The tour truck, and the menus of the concerts. */
final class ShowsTour {
	private final Shows s;
	private ShowsBuild b;

	ShowsTour(Shows s) { this.s = s; }

	private void small() {
		BlockPos middle = s.flat(s.land(Biomes.SUNFLOWER_PLAINS, Biomes.MEADOW, Biomes.PLAINS), 24);
		s.people();
		s.server(m -> {
			b = new ShowsBuild(m.overworld(), middle, 0);
			for (int i = 0; i < 90; i++) b.any(b.random.nextInt(45) - 22, 0, b.random.nextInt(20) + 3, "short_grass", "poppy", "dandelion", "oxeye_daisy", "cornflower", "short_grass", "azure_bluet", "short_grass");
			for (int x = -24; x <= 24; x += 8) b.feature(x + b.random.nextInt(4), -20 - b.random.nextInt(4), x % 3 == 0 ? "fancy_oak" : "oak");
			stage();
			b.join();
			s.dressed();
		});
	}

	/** 21 wide, 11 high, 13 deep: fits into the truck. */
	private void stage() {
		b.fill(-10, 0, -12, 10, 0, 0, "spruce_planks");
		b.fill(-10, 0, 0, 10, 0, 0, "stripped_dark_oak_log[axis=x]");
		b.both(3, 1, -12, 10, 1, -12, "dark_oak_planks");
		b.fill(-9, 1, -12, 9, 8, -12, "blue_terracotta");
		for (int x = -9; x <= 9; x += 3) b.fill(x, 1, -12, x, 8, -12, "stripped_dark_oak_log");
		b.fill(-6, 2, -11, 6, 8, -11, "groovebox:led_wall[facing=south]");
		for (int z : new int[] {-12, 0}) b.both(10, 1, z, 10, z == 0 ? 7 : 9, z, "stripped_dark_oak_log");
		for (int x = -10; x <= 10; x++) for (int z = -12; z <= 0; z++) b.set(x, z <= -9 ? 10 : z <= -5 ? 9 : 8, z, Math.floorMod(x, 4) < 2 ? "magenta_wool" : "white_wool");
		for (int x = -9; x <= 9; x += 3) b.set(x, 7, 0, x % 2 == 0 ? "lantern[hanging=true]" : "groovebox:rave_light[facing=down]");
		b.both(8, 1, -2, 9, 4, -1, "dropper[facing=south]");
		b.both(8, 5, -2, 9, 5, -1, "polished_blackstone_slab");
		b.fill(-2, 1, -5, 2, 1, -5, "black_concrete");
		b.booth(0, 1, -5);
		b.both(5, 1, -9, 5, 1, -9, "note_block");
		b.two(7, 1, -9, "barrel[facing=up]");
		for (int x : new int[] {4, 6}) b.two(x, 1, 0, "potted_flowering_azalea_bush");
		b.two(3, 1, -1, "groovebox:co2_jet[facing=up]");
	}

	private ItemStack truck(MinecraftServer m) { return Studio.me(m).getMainHandItem(); }
	private void hold(ItemStack what) { s.server(m -> Studio.me(m).setItemInHand(InteractionHand.MAIN_HAND, what)); }
	private static void marks(String name, Object value) { try { Shows.field(Class.forName("dev.season.client.concerts.TruckMarks"), null, name, value); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); } }
	private void stand(double x, double y, double z, double toX, double toY, double toZ) { s.stand(b.vec(x, y, z), b.vec(toX, toY, toZ), true); }

	void truck() {
		small();
		s.cmd("time set 3000");
		BlockPos a = b.at(-10, 0, -12), c = b.at(10, 10, 0);
		s.server(m -> {
			Shows.play(m.overworld(), b.at(0, 1, -5), Booth.Lights.PARTY);
			put("Kai", -4.5, 6.6, 20); put("Nora", 1.6, 4.2, 200); put("Finn", 4.4, 5.4, 190); put("Ivy", 3, 7, 170);
			s.a("Kai").holds(new ItemStack(Concerts.TRUCK));
			for (String n : new String[] {"Nora", "Finn", "Ivy"}) { Vec3 to = b.vec(0, 3, -6); s.a(n).holds(ItemStack.EMPTY); s.a(n).look(to.x, to.y, to.z); }
			face("Kai", -6.6, 1.8, 9.8);
		});
		hold(new ItemStack(Concerts.TRUCK));
		view();
		s.wait(30);
		s.drawn();
		s.deaf();
		s.t.runOnClient(mc -> { marks("a", a); marks("b", c); });
		s.wait(5);
		s.photo("truck-mark");
		stand(-4.1, 1.35, 8.35, -4.62, 1.15, 6.6);
		s.fov(50);
		s.server(m -> face("Kai", -4.1, 1.5, 8.4));
		s.wait(5);
		s.photo("truck-kai");
		stand(0, 6, 14, 0, 4, -6);
		s.fov(70);
		s.t.runOnClient(mc -> { try { Shows.field(Class.forName("dev.season.client.concerts.PackScreen"), null, "name", "Meadow Stage"); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); } });
		s.hush();
		s.open(() -> Shows.screen("concerts.PackScreen"));
		s.wait(20);
		s.menu("app-pack");
		s.close();
		s.server(m -> Trucks.pack(new Msg.Pack(true, a, c, "Meadow Stage"), Studio.me(m)));
		s.wait(20);
		Studio.note("in the truck: " + s.ask(m -> truck(m).get(Concerts.CARGO)));
		s.server(m -> { s.a("Kai").holds(truck(m).copy()); face("Kai", -6.6, 1.8, 9.8); });
		view();
		s.t.runOnClient(mc -> marks("pinned", a));
		s.wait(30);
		s.photo("truck-ghost");
		// Without the outline: the land where the stage was.
		ItemStack[] load = {null};
		s.server(m -> { load[0] = truck(m).copy(); Studio.me(m).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); });
		s.wait(6);
		s.photo("truck-gone");
		stand(-4.1, 1.35, 8.35, -4.62, 1.15, 6.6);
		s.fov(50);
		s.server(m -> face("Kai", -4.1, 1.5, 8.4));
		s.wait(5);
		s.photo("truck-kai-gone");
		s.server(m -> Studio.me(m).setItemInHand(InteractionHand.MAIN_HAND, load[0]));
		s.server(m -> face("Kai", -6.6, 1.8, 9.8));
		view();
		settled();
		s.server(m -> {
			var l = Depot.of(Studio.me(m).getUUID()).getFirst();
			Studio.note("busy " + Depot.busy(l) + ", in the hand " + truck(m) + " " + truck(m).get(Concerts.CARGO));
			Trucks.unfold(new Msg.Unfold(true, l.id(), a, 0), Studio.me(m));
			if (Shows.booth(m.overworld(), b.at(0, 1, -5)) == null) {
				var r = new dev.season.concerts.Packing.Report();
				dev.season.concerts.Packing.check(m.overworld(), l, a, 0, Studio.me(m).getUUID(), r);
				Studio.note("does not unfold: " + r.problems);
			}
		});
		s.wait(20);
		if (s.ask(m -> Shows.booth(m.overworld(), b.at(0, 1, -5)) == null)) return;
		s.server(m -> { Shows.play(m.overworld(), b.at(0, 1, -5), Booth.Lights.PARTY); s.a("Kai").holds(new ItemStack(Concerts.TRUCK)); Studio.me(m).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); });
		s.wait(5);
		s.deaf();
		s.wait(15);
		s.photo("truck-back");
	}
	/** Until every load is on the disk for sure. */
	private void settled() {
		for (int i = 0; i < 90; i++) {
			if (s.ask(m -> Depot.of(Studio.me(m).getUUID()).stream().noneMatch(Depot::busy))) return;
			if (i % 6 == 2) s.server(m -> m.saveEverything(true, true, true));
			s.wait(10);
		}
		Studio.note("a load is still busy");
	}
	/** The same place for all the steps, so that they can stand side by side. */
	private void view() { stand(-6.4, 2, 9.7, -1.2, 3.3, -2); s.fov(58); }
	private void face(String who, double x, double y, double z) { Vec3 v = b.vec(x, y, z); s.a(who).look(v.x, v.y, v.z); }
	/** Something small in the truck, for the list of loads. */
	private void load(int x, String name, String wool) {
		s.server(m -> { b.fill(x, 0, 8, x + 6, 0, 12, "spruce_planks"); b.fill(x, 1, 8, x + 6, 3, 8, wool); b.fill(x, 4, 8, x + 6, 4, 10, wool); });
		hold(new ItemStack(Concerts.TRUCK));
		s.wait(5);
		s.server(m -> Trucks.pack(new Msg.Pack(true, b.at(x, 0, 8), b.at(x + 6, 4, 12), name), Studio.me(m)));
		s.wait(10);
	}
	private void put(String who, double x, double z, float yaw) { Vec3 v = b.vec(x, 0, z); s.a(who).at(v.x, v.y, v.z, b.yaw(yaw)); }

	private static final long DAY = 24_000, HOUR = 1_000, MINUTE = 1_200;

	void apps() {
		if (b == null) small();
		s.still();
		// What the festival has announced is over.
		s.server(m -> Tours.BOOK.set(m, dev.season.concerts.Tour.Book.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, new net.minecraft.nbt.CompoundTag()).getOrThrow()));
		s.cmd("time set 5000");
		s.server(m -> {
			String[] spots = {"Milo", "Luna", "Rex", "Ivy", "Nora", "Zed", "Finn", "Kai"};
			for (int i = 0; i < 8; i++) { put(spots[i], -9 + i * 2.5, 6 + i % 3, 180); Money.earn(m, s.a(spots[i]).id(), 1500 + 210 * i, Money.Source.BANK, "Sold to the bank"); }
			Money.earn(m, Studio.me(m).getUUID(), 4_270, Money.Source.BANK, "Sold to the bank");
		});
		s.stand(b.vec(0, 0, 14), b.vec(0, 3.4, -6), false);
		load(-19, "Karaoke Corner", "cyan_wool");
		load(13, "Harbour Stage", "orange_wool");
		settled();
		hold(ItemStack.EMPTY);
		s.fov(70);
		s.wait(20);
		s.server(m -> {
			Player me = Studio.me(m);
			tour(m, "Milo", "Neon Nights", 0, new Object[][] {{"Meadow Stage", 0L, 30, 25}, {"Harbour", 2 * DAY + 5 * HOUR, 45, 30}, {"Nether Roof", 5 * DAY, 60, 80}});
			tour(m, "Luna", "Beats and Blocks", 1, new Object[][] {{"Cherry Hill", 20 * HOUR, 30, 40}, {"Old Quarry", 4 * DAY, 30, 40}});
			tour(m, "Rex", "Cave Rave", 2, new Object[][] {{"Lush Cave", DAY + 9 * HOUR, 60, 15}});
			tour(m, "Ivy", "Sunset Sessions", 3, new Object[][] {{"Lighthouse", 3 * DAY, 20, 0}});
			tour(m, null, "The Big Boom Tour", 2, new Object[][] {{"Town Square", 14 * HOUR, 30, 50}, {"Sky Island", 4 * DAY, 45, 60}, {"Desert Temple", 9 * DAY, 60, 75}});
			for (var t : Tours.BOOK.get(m).tours()) for (var stop : t.stops()) for (Actor a : s.who.values()) {
				boolean mine = t.host().equals(me.getUUID());
				if (t.host().equals(a.id()) || (a.id().hashCode() + stop.id() * 7) % 5 < (mine ? 1 : 3) && (a.id().hashCode() + stop.id() * 7) % 5 >= 0) continue;
				Tours.buy(m, a.p, stop.id(), stop.price(), 0);
			}
			for (var t : Tours.BOOK.get(m).tours()) if (t.host().equals(s.a("Luna").id()) || t.host().equals(s.a("Milo").id())) { String no = Tours.buy(m, Studio.me(m), t.stops().getFirst().id(), 1_000, 0); if (no != null) Studio.note("I buy: " + no); }
			Tours.here(m, Studio.me(m));
		});
		s.until("Milo is on stage", 200, m -> Tours.BOOK.get(m).tourOf(s.a("Milo").id()).map(t -> t.stops().getFirst().state() == dev.season.concerts.Tour.State.ON).orElse(false));
		app(() -> PhoneApps.get("concerts").open().get(), "app-concerts");
		int now = s.ask(m -> Tours.BOOK.get(m).tourOf(s.a("Milo").id()).orElseThrow().stops().getFirst().id()), next = s.ask(m -> Tours.BOOK.get(m).tourOf(s.a("Luna").id()).orElseThrow().stops().getFirst().id());
		Supplier<Screen> none = () -> null;
		app(() -> Shows.screen("concerts.StopScreen", now, none), "app-concert-now");
		app(() -> Shows.screen("concerts.StopScreen", next, none), "app-concert-next");
		app(() -> Shows.screen("concerts.ConcertsScreen", 1), "app-mytour");
		app(() -> Shows.screen("concerts.ConcertsScreen", 2), "app-truck");
		app(() -> {
			Screen x = Shows.screen("concerts.AnnounceScreen");
			String[][] f = {{"name", "Volcano Crater"}, {"days", "4"}, {"hours", "6"}, {"length", "45"}, {"price", "65"}};
			for (String[] v : f) Shows.field(x.getClass(), x, v[0], v[1]);
			return x;
		}, "app-announce");
	}
	private void app(Supplier<Screen> what, String name) { s.hush(); s.open(what); s.wait(10); s.hush(); s.menu(name); s.close(); }

	/** Everything as the app does it: name, mark the place, announce. */
	private void tour(MinecraftServer m, String who, String name, int design, Object[][] stops) {
		var p = who == null ? Studio.me(m) : s.a(who).p;
		String no = Tours.name(m, p, name, design);
		for (Object[] stop : stops) {
			if (no == null) no = Tours.here(m, p);
			if (no == null) no = Tours.announce(m, p, (String) stop[0], (Long) stop[1], (Integer) stop[2] * MINUTE, (Integer) stop[3]);
		}
		if (no != null) Studio.note(name + ": " + no);
	}
}
