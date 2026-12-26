package dev.season.test.show;

import dev.season.api.Money;
import dev.season.arena.Arena;
import dev.season.arena.Talk;
import dev.season.arena.Tournament;
import dev.season.races.Heats;
import dev.season.races.Races;
import dev.season.races.RacesNet;
import dev.season.races.Route;
import dev.season.races.Time;
import dev.season.races.Track;
import dev.season.races.Tracks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Races on tracks of their own, spleef, build battle and pig race. */
public class Speed extends Studio {
	private static final String[] NAMES = { "Nora", "Milo", "Zed", "Ivy", "Rex", "Luna", "Finn", "Kai" };
	private static final int[] LOOKS = { 5, 15, 12, 4, 16, 8, 10, 11 };
	/** Moves whoever sits on something, once per tick. */
	private static volatile Consumer<MinecraftServer> driver;
	private volatile double pace = .3;

	@Override protected void scenes() {
		ServerTickEvents.END_SERVER_TICK.register(s -> { Consumer<MinecraftServer> d = driver; if (d != null) d.accept(s); });
		scene("a_race_ice", this::ice);
		driver = null;
		scene("a_race_jump", this::jump);
		scene("a_race_menus", this::menus);
		scene("a_cup_spleef", this::spleef);
		scene("a_cup_pigs", this::pigs);
		driver = null;
		scene("a_cup_build", this::build);
		scene("a_cup_menus", () -> {
			open(() -> dev.season.client.phone.PhoneApps.get("tournaments").open().get());
			wait(25);
			menu("cups_play");
			tab(1); menu("cups_winners");
			tab(2); menu("cups_best");
		});
		scene("cup_vote", this::vote);
	}

	/** The wall around an arena is drawn as blue stripes over the whole sky. For the camera it is moved out of the picture, like the hearts and the hand. */
	@Override protected void photo(String name) { t.runOnClient(mc -> mc.level.getWorldBorder().setSize(5.9e7)); super.photo(name); }

	// ---- people

	private Actor who(String name) { return actors.stream().filter(a -> a.profile.name().equals(name)).findFirst().orElseThrow(); }
	private Actor who(int i) { return who(NAMES[i]); }
	private void friends() {
		for (int i = 0; i < NAMES.length; i++) { String n = NAMES[i]; if (actors.stream().noneMatch(a -> a.profile.name().equals(n))) { Actor a = actor(n, LOOKS[i]); server(s -> Money.earn(s, a.id(), 1500, Money.Source.GIFT, "Pocket money")); } }
		cmd("recipe give @a *");
		server(s -> { if (Money.balance(s, me(s).getUUID()) < 1000) Money.earn(s, me(s).getUUID(), 2400, Money.Source.GIFT, "Pocket money"); });
	}
	/** The one at the PC becomes a normal player again, on the ground. */
	private void onFoot(double x, double z) {
		server(s -> { ServerPlayer p = me(s); BlockPos g = top(s.overworld(), (int) Math.floor(x), (int) Math.floor(z)); p.setGameMode(GameType.SURVIVAL); p.teleportTo(s.overworld(), x, g.getY(), z, java.util.Set.of(), 0, 0, false); });
		wait(20);
	}

	private static Vec3 by(BlockPos c, double x, double y, double z) { return new Vec3(c.getX() + .5 + x, c.getY() + y, c.getZ() + .5 + z); }
	private void shot(BlockPos c, double x, double y, double z, double tx, double ty, double tz) { camera(ask(s -> Arena.running() == null ? null : Arena.running().level()), by(c, x, y, z), by(c, tx, ty, tz)); }

	// ---- tracks

	private UUID iceTrack, jumpTrack;

	/** Somebody builds a track the way players do: the book in the other hand, plate by plate. */
	private static UUID track(ServerPlayer p, String name, boolean boats, int laps, int reach, BlockPos start, Direction to, Object[][] plates, BlockPos finish, Direction last) {
		ServerLevel l = p.level();
		ItemStack old = p.getOffhandItem(), book = new ItemStack(Races.BOOK);
		p.setItemInHand(InteractionHand.OFF_HAND, book);
		plate(p, Races.START, start, to);
		for (Object[] c : plates) plate(p, Races.CHECKPOINT, (BlockPos) c[0], (Direction) c[1]);
		if (finish != null) plate(p, Races.FINISH, finish, last);
		Track t = Tracks.all(l.getServer()).values().stream().filter(q -> q.route().start().pos().equals(start)).findFirst().orElseThrow();
		if (boats) edit(p, t.id(), RacesNet.Change.BOATS, 0, 1, "");
		if (laps > 1) edit(p, t.id(), RacesNet.Change.LAPS, 0, laps, "");
		for (int i = -1; i < plates.length + (finish == null ? 0 : 1); i++) edit(p, t.id(), RacesNet.Change.REACH, i, reach, "");
		edit(p, t.id(), RacesNet.Change.NAME, 0, 0, name);
		edit(p, t.id(), RacesNet.Change.OPEN, 0, 1, "");
		note("track " + Tracks.get(l.getServer(), t.id()));
		p.setItemInHand(InteractionHand.OFF_HAND, old);
		p.getInventory().add(book);
		return t.id();
	}
	private static void plate(ServerPlayer p, Block kind, BlockPos pos, Direction to) {
		BlockState s = kind.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, to);
		p.level().setBlock(pos, s, 3);
		kind.setPlacedBy(p.level(), pos, s, p, ItemStack.EMPTY);
	}
	private static void edit(ServerPlayer p, UUID track, RacesNet.Change what, int index, long number, String text) { Tracks.edit(p, new RacesNet.Edit(track, what, index, number, text)); }
	private static void board(ServerPlayer p, BlockPos pos, Direction to) {
		BlockState s = Races.BOARD.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, to);
		p.level().setBlock(pos, s, 18);
		Races.BOARD.setPlacedBy(p.level(), pos, s, p, ItemStack.EMPTY);
	}
	private void meTo(double x, double y, double z, float yaw) {
		server(s -> { ServerPlayer p = me(s); p.setGameMode(GameType.SURVIVAL); p.getAbilities().flying = false; p.onUpdateAbilities(); p.teleportTo(s.overworld(), x, y, z, java.util.Set.of(), yaw, 0, false); });
		wait(5);
	}

	// ---- the ice race

	private static final double[][] FORM = { { 1.9, -1.1 }, { 1.2, 1.4 }, { .5, -3.5 }, { 0, 3.7 }, { -3.3, .1 }, { -3.9, -2.5 }, { -4.6, 2.7 }, { -7.4, .9 } };
	private final double[] way = new double[8], side = new double[8];
	private volatile double lead;
	private volatile int goAt;
	/** Boats of the test players do not move by themselves. They stay close together, and still overtake each other all the time. */
	private void rowers(int n) {
		goAt = -1;
		pace = .8;
		SpeedTrack t = SpeedIce.T;
		driver = s -> {
			int now = s.getTickCount();
			boolean ready = who(0).p.getVehicle() instanceof AbstractBoat;
			if (goAt < 0) { if (!ready) return; goAt = now + 72; }
			double most = -1e9;
			for (int i = 0; i < n; i++) {
				ServerPlayer p = who(i).p;
				if (!(p.getVehicle() instanceof AbstractBoat b)) continue;
				if (now < goAt) {
					double at = t.along(b.getX(), b.getZ());
					if (at > t.length / 2) at -= t.length;
					way[i] = at;
					Vec3 w = t.way(at), off = b.position().subtract(t.at(at, 0));
					side[i] = off.x * -w.z + off.z * w.x;
					lead = -.5;
					b.setPaddleState(false, false);
					p.setYHeadRot(b.getYRot() + (i % 2 == 0 ? 24 : -24) * (now / 25 % 3 - 1));
					continue;
				}
				double wish = lead + FORM[i][0] + 1.0 * Math.sin(now / 60.0 + i * 2.1), run = Math.min(pace, (now - goAt) * .03 + .05);
				way[i] += Math.clamp(run + (wish - way[i]) * .05, 0, run * 1.8);
				double aside = Math.clamp(FORM[i][1] + .4 * Math.sin(now / 31.0 + i * 1.7), -4.1, 4.1);
				side[i] += Math.clamp(aside - side[i], -.07, .07);
				double turn = t.turn(way[i] + 2);
				Vec3 at = t.at(way[i], side[i]);
				float yaw = t.yaw(way[i]) + (float) Math.clamp(turn * 6, -26, 26);
				b.setPos(at.x, at.y, at.z);
				b.setYRot(yaw);
				b.setPaddleState(turn > -2.5, turn < 2.5);
				p.setYRot(yaw);
				p.setYHeadRot(yaw + (float) (16 * Math.sin(now / 23.0 + i * 3)));
				p.setXRot(4);
				most = Math.max(most, way[i]);
			}
			if (now >= goAt) lead += Math.min(pace, (now - goAt) * .03 + .05);
		};
	}
	/** The camera stands ready on or beside the ice, and the photo is taken when they are there. All places count along the way, plus is to the right of it. */
	private void passes(String name, double at, double cs, double cside, double ch, double ts, double tside, double th, int fov) {
		pace = .9;
		fov(fov);
		Vec3 from = SpeedIce.T.at(cs, cside).add(0, ch, 0), to = SpeedIce.T.at(ts, tside).add(0, th, 0);
		camera(null, from, to);
		until(name + " near", 900, s -> lead > at - 8);
		pace = .3;
		until(name, 200, s -> lead > at - .9);
		photo(name);
	}

	private void ice() {
		friends();
		cmd("time set 4000");
		SpeedTrack t = SpeedIce.T;
		// Built while nobody is near. Whoever sees such a big change happen keeps dark places where there is light.
		server(s -> { load(s.overworld(), SpeedIce.MIDDLE, 7); SpeedIce.build(s.overworld()); });
		wait(200);
		camera(-752, 80, 664, -730, 66, 700);
		drawn();
		meTo(-742.5, 64, 688.5, 180);
		server(s -> {
			Direction[] to = { Direction.SOUTH, Direction.EAST, Direction.NORTH, Direction.WEST };
			Object[][] c = new Object[4][];
			for (int i = 0; i < 4; i++) c[i] = new Object[] { BlockPos.containing(t.at(SpeedIce.POINTS[i], 0)), to[i] };
			iceTrack = track(me(s), "Snowball Speedway", true, 2, 5, new BlockPos(-744, 64, 683), Direction.WEST, c, null, null);
			board(me(s), SpeedIce.BOARD, Direction.SOUTH);
		});
		camera(-752, 80, 664, -730, 66, 700);
		wait(60);
		fov(65);
		photo("ice_land");
		Runnable line = () -> server(s -> { for (int i = 0; i < 8; i++) { Actor a = who(i); if (a.p.isPassenger()) a.p.stopRiding(); a.at(-742.5 + i % 4 * .9, 64.1, 681.5 + i / 4 * 2.5, 90); a.holds(ItemStack.EMPTY); } });
		line.run();
		wait(10);
		rowers(8);
		server(s -> { Heats.act(who(0).p, "RACE", iceTrack, 0); for (int i = 1; i < 8; i++) Heats.act(who(i).p, "JOIN", iceTrack, 0); Heats.act(who(0).p, "NOW", iceTrack, 0); });
		until("in the boats", 60, s -> goAt > 0);
		fov(60);
		Vec3 a = t.at(8.5, -2.4).add(0, 1.5, 0), b = t.at(-2, .3).add(0, 1.6, 0);
		camera(null, a, b);
		wait(24);
		photo("ice_grid");
		a = t.at(12, 3).add(0, 1.2, 0); b = t.at(0, 0).add(0, 1.5, 0);
		camera(null, a, b);
		until("off they go", 200, s -> lead > 4.2);
		photo("ice_start");
		double L = t.length;
		passes("ice_west", 42, 48.5, 2.6, 1.5, 38, -.4, 1.2, 55);
		passes("ice_hero1", 107, 113.2, 3.6, 2.0, 101, -.6, 2.0, 60);
		photo("ice_hero1b");
		passes("ice_tunnel", 182, 188.5, -.8, 1.5, 178, .3, 1.6, 62);
		passes("ice_mouth1", 207, 215.5, -3.4, 1.6, 203, .4, 2.6, 58);
		passes("ice_big1", 220, 225.7, 1.2, 1.35, 215, .4, 1.3, 58);
		photo("ice_big1b");
		pace = .5;
		fov(68);
		camera(-755, 77, 668, -734, 65, 692);
		until("wide", 900, s -> lead > L + 1);
		pace = .3;
		photo("ice_wide");
		passes("ice_side", L + 74, L + 73, -8.4, 3.0, L + 73.4, 2, .2, 54);
		passes("ice_hero2", L + 112, L + 119, 6.4, 2.6, L + 105, -.6, 1.4, 58);
		photo("ice_hero2b");
		passes("ice_mouth2", L + 208.5, L + 214.5, 1.6, 1.5, L + 203, -.6, 2.4, 62);
		pace = .12;
		fov(58);
		camera(null, t.at(L + 224.6, 3).add(0, 1.2, 0), t.at(L + 214, -.4).add(0, 1.2, 0));
		until("big2", 200, s -> lead > L + 218);
		pace = .25;
		photo("ice_big2");
		fov(64);
		camera(null, t.at(L + 229.5, -3).add(0, 3.2, 0), t.at(L + 217, .8).add(0, 1.1, 0));
		until("big3", 200, s -> lead > L + 222.8);
		photo("ice_big3");
		photo("ice_big3b");
		pace = .5;
		// The line itself lies five blocks in front of the plate: whoever reaches it is through and loses the boat.
		fov(62);
		camera(null, t.at(2 * L + .6, -2.6).add(0, 1.35, 0), t.at(2 * L - 9, .6).add(0, 1.9, 0));
		until("line", 300, s -> lead > 2 * L - 7.2);
		photo("ice_line");
		photo("ice_line2");
		camera(null, t.at(2 * L + 8.2, -3.6).add(0, 1.35, 0), t.at(2 * L - 2, 1).add(0, 2.4, 0));
		until("finish", 300, s -> lead > 2 * L - .5);
		server(s -> { for (int i = 0; i < 8; i++) if (!(who(i).p.getVehicle() instanceof AbstractBoat)) { who(i).jump(); who(i).swing(); } });
		photo("ice_finish");
		pace = .9;
		until("all are there", 400, s -> { for (int i = 0; i < 8; i++) if (Heats.passed(who(i).id()) >= 0) return false; return true; });
		wait(5);
		// Everybody wants to see the times.
		server(s -> {
			double[][] at = { { -746.7, 675.2 }, { -743.0, 674.5 }, { -748.3, 674.6 } };
			for (int i = 0; i < 3; i++) { Actor x = who(i); x.at(at[i][0], 64.1, at[i][1], 180); x.look(-745, 66.2, 673.1); x.p.setYBodyRot(x.p.getYRot()); }
			who(0).swing();
			for (int i = 3; i < 8; i++) who(i).at(-752 + i, 64.1, 688.5, 0);
		});
		fov(60);
		camera(null, new Vec3(-742.4, 66.2, 678.0), new Vec3(-745.4, 65.75, 673));
		wait(30);
		server(s -> who(0).swing());
		photo("ice_board_people");
		fov(50);
		camera(null, new Vec3(-744.4, 66.3, 676.2), new Vec3(-745, 66.05, 673));
		server(s -> { for (int i = 0; i < 5; i++) who(i).at(-752 + i, 64.1, 689, 0); });
		wait(5);
		photo("ice_board");
		mine(line);
	}

	/** An empty hand in the picture instead of the phone. */
	private void t2(int slot) { t.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slot)); wait(2); }

	/** The second race, as the one at the PC sees it. Their boat obeys only their own game. */
	private void mine(Runnable line) {
		SpeedTrack t = SpeedIce.T;
		line.run();
		server(s -> { Actor kai = who(7); kai.at(-744.5, 64.1, 689.4, 180); });
		meTo(-739.5, 64.1, 684.5, 90);
		rowers(7);
		server(s -> { Heats.act(who(0).p, "RACE", iceTrack, 0); for (int i = 1; i < 7; i++) Heats.act(who(i).p, "JOIN", iceTrack, 0); Heats.act(who(7).p, "LEAVE", iceTrack, 0); Heats.act(me(s), "JOIN", iceTrack, 0); });
		wait(14);
		fov(70);
		t2(8);
		look(new Vec3(-748, 65, 683));
		view("ice_me_gather");
		server(s -> Heats.act(who(0).p, "NOW", iceTrack, 0));
		until("in the boats", 60, s -> goAt > 0);
		wait(17);
		look(t.at(9, -.5).add(0, 4.2, 0));
		view("ice_me_three");
		int[] shots = { 6, 36, 70, 180, 219, (int) t.length + 34 };
		String[] names = { "ice_me_go", "ice_me_west", "ice_me_flags", "ice_me_tunnel", "ice_me_curve", "ice_me_lap2" };
		until("go", 100, s -> s.getTickCount() >= goAt);
		double[] my = { ask(s -> t.along(me(s).getX(), me(s).getZ())) - t.length, 1.9 };
		if (my[0] < -t.length / 2) my[0] += t.length;
		int next = 0;
		for (int i = 0; i < 1500; i++) {
			double wish = lead - 9.5 + (lead > t.length + 50 ? Math.min(15, (lead - t.length - 50) * .12) : 0);
			my[0] += Math.clamp(pace + (wish - my[0]) * .1, 0, 1.6);
			pace = next < shots.length && lead > shots[next] - 5 ? .35 : 1.0;
			double at = my[0], sd = 1.2 + 1.2 * Math.sin(at / 25);
			t.turn(at);
			this.t.runOnClient(mc -> {
				if (!(mc.player.getVehicle() instanceof AbstractBoat b)) return;
				Vec3 v = t.at(at, sd);
				b.setPos(v.x, v.y, v.z);
				b.setDeltaMovement(Vec3.ZERO);
				float yaw = t.yaw(at) + (float) Math.clamp(t.turn(at + 2) * 4, -18, 18);
				b.setYRot(yaw);
				mc.player.setYRot(t.yaw(at + 5));
				mc.player.setXRot(6);
			});
			this.t.waitTick();
			if (next < shots.length && lead > shots[next]) view(names[next++]);
			if (i % 10 == 0 && ask(s -> goAt > 0 && Heats.passed(me(s).getUUID()) < 0 || !(me(s).getVehicle() instanceof AbstractBoat) && lead > 1.5 * t.length)) break;
		}
		pace = 1;
		for (int i = 0; i < 200 && !this.t.computeOnClient(mc -> mc.screen instanceof dev.season.client.ui.SeasonScreen); i++) this.t.waitTick();
		wait(10);
		menu("ice_result");
		close();
		driver = null;
	}

	// ---- the jumping race

	private final int[] to = new int[8];
	private volatile int slips = -1;
	/** Runs from pad to pad and jumps where the ground ends. */
	private void runner(int i, int late) {
		Actor a = who(i);
		to[i] = 0;
		a.each = x -> {
			ServerPlayer p = x.p;
			int now = p.level().getServer().getTickCount();
			if (goAt < 0 || now < goAt + late || Heats.passed(x.id()) < 0) { if (Heats.passed(x.id()) < 0 && to[i] > 0) x.stop(); return; }
			int last = SpeedJump.PADS.length - 1;
			Vec3 me = p.position();
			// Fallen: wait until the race has put it back onto the last checkpoint, then go on from there.
			if (to[i] < 0) {
				if (!p.onGround() || me.y < 111.5) return;
				int best = 0;
				for (int k = 0; k <= last; k++) if (SpeedJump.pad(k).distanceTo(me) < SpeedJump.pad(best).distanceTo(me)) best = k;
				if (SpeedJump.pad(best).distanceTo(me) < 3) to[i] = Math.min(last, best + 1);
				return;
			}
			Vec3 pad = SpeedJump.pad(to[i]);
			if (me.y < SpeedJump.pad(Math.max(0, to[i] - 1)).y - 2.2) { x.stop(); if (slips == i) slips = -2; to[i] = -1; return; }
			double off = (i % 3 - 1) * .55;
			Vec3 goal = pad.add(to[i] >= 9 ? off : 0, 0, to[i] >= 9 ? 0 : off);
			if (Math.hypot(goal.x - me.x, goal.z - me.z) < .9 && to[i] < last) { to[i]++; return; }
			x.run(goal.x, goal.z);
			Vec3 d = new Vec3(goal.x - me.x, 0, goal.z - me.z).normalize();
			if (p.onGround()) {
				x.speed = .281;
				BlockPos under = BlockPos.containing(me.x + d.x * .32, me.y - .2, me.z + d.z * .32);
				if (p.level().getBlockState(under).getCollisionShape(p.level(), under).isEmpty() && !(slips == i && to[i] == 6)) { x.jump(); x.speed = .33; }
			} else if (slips != i || to[i] != 6) x.speed = .33;
		};
	}
	private void feet(int n, Runnable photos) {
		goAt = -1;
		server(s -> { for (int i = 0; i < 8; i++) { who(i).at(689.5 + i % 4 * .8, 112, 155.5 + i / 4 * 2, 90); who(i).holds(ItemStack.EMPTY); } });
		wait(10);
		server(s -> { Heats.act(who(0).p, "RACE", jumpTrack, 0); for (int i = 1; i < 8; i++) Heats.act(who(i).p, i < n ? "JOIN" : "LEAVE", jumpTrack, 0); });
		photos.run();
		until("all have jumped", 900, s -> { for (int i = 0; i < 8; i++) if (Heats.passed(who(i).id()) >= 0) return false; return true; });
		for (Actor a : actors) a.each = null;
	}
	private void go() { server(s -> { Heats.act(who(0).p, "NOW", jumpTrack, 0); goAt = s.getTickCount() + 73; }); }
	private void to(double x, double y, double z, double tx, double ty, double tz, int fov) { fov(fov); camera(null, new Vec3(x, y, z), new Vec3(tx, ty, tz)); }
	/** Waits until somebody is in the air on the way to this pad, and high. */
	private void leaps(String name, int pad) { until(name, 260, s -> { for (int i = 0; i < 8; i++) { ServerPlayer p = who(i).p; if (to[i] == pad && !p.onGround() && p.getY() > SpeedJump.PADS[pad][1] + .25 && Heats.passed(who(i).id()) >= 0) return true; } return false; }); photo(name); }

	/** The third time the one at the PC runs too, behind three others. Pads are far apart, so the way in between is an arc. */
	private void andMe() {
		Vec3[] pads = new Vec3[SpeedJump.PADS.length + 2];
		double[] half = new double[pads.length];
		pads[0] = new Vec3(691.5, 112, 157.5); pads[1] = new Vec3(685.5, 112, 157.5); half[1] = 2.3;
		for (int i = 0; i < SpeedJump.PADS.length; i++) { pads[i + 2] = SpeedJump.pad(i); half[i + 2] = SpeedJump.PADS[i][3] + .5; }
		for (int i = 0; i < 7; i++) { int n = i; server(s -> runner(n, n < 3 ? n * 13 : 110 + n * 14)); }
		server(s -> { goAt = -1; for (int i = 0; i < 7; i++) who(i).at(688.6 + i % 3 * .9, 112, 155.6 + i / 3 * 1.7, 90); who(7).at(676.5, 112, 148.5, 0); });
		meTo(691.5, 112, 157.5, 90);
		t2(8);
		server(s -> { Heats.act(who(0).p, "RACE", jumpTrack, 0); for (int i = 1; i < 7; i++) Heats.act(who(i).p, "JOIN", jumpTrack, 0); Heats.act(me(s), "JOIN", jumpTrack, 0); });
		wait(5);
		go();
		fov(70);
		wait(16);
		look(new Vec3(680, 113.4, 157.6));
		view("jump_me_three");
		until("go", 100, s -> s.getTickCount() >= goAt + 44);
		Vec3 from = ask(s -> me(s).position());
		pads[0] = from;
		String[] names = { "jump_me1", "jump_me2", "jump_me3", "jump_me4" };
		int[] in = { 3, 5, 7, 9 };
		int next = 0;
		for (int k = 0; k + 1 < pads.length; k++) {
			Vec3 a = pads[k], b = pads[k + 1];
			double len = Math.hypot(b.x - a.x, b.z - a.z), u0 = (half[k] + .25) / len, u1 = 1 - (half[k + 1] + .25) / len;
			boolean gap = k > 0;
			for (double d = 0; d < len; d += .29) {
				double u = d / len, w = gap ? Math.clamp((u - u0) / (u1 - u0), 0, 1) : u;
				Vec3 at = new Vec3(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * w + (gap ? 3.6 * w * (1 - w) : 0), a.z + (b.z - a.z) * u), ahead = pads[Math.min(pads.length - 1, k + 2)];
				t.runOnClient(mc -> {
					mc.player.setPos(at.x, at.y, at.z);
					mc.player.setDeltaMovement(Vec3.ZERO);
					Vec3 v = ahead.add(0, .9, 0).subtract(mc.player.getEyePosition());
					mc.player.setYRot(net.minecraft.util.Mth.rotLerp(.25f, mc.player.getYRot(), (float) Math.toDegrees(Math.atan2(-v.x, v.z))));
					mc.player.setXRot(14);
				});
				t.waitTick();
				if (next < in.length && k == in[next] && w > .35 && w < .8) { t.takeScreenshot(net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions.of(names[next++]).disableCounterPrefix().withDestinationDir(java.nio.file.Path.of(System.getProperty("season.shots")))); }
			}
		}
		for (int i = 0; i < 700 && !this.t.computeOnClient(mc -> mc.screen instanceof dev.season.client.ui.SeasonScreen); i++) this.t.waitTick();
		wait(10);
		menu("jump_result");
		close();
		until("all are there", 600, s -> { for (int i = 0; i < 7; i++) if (Heats.passed(who(i).id()) >= 0) return false; return true; });
		for (Actor x : actors) x.each = null;
	}

	private void jump() {
		friends();
		cmd("time set 3000", "team add runners", "team modify runners collisionRule never", "team modify runners nametagVisibility never", "team join runners @a");
		server(s -> { load(s.overworld(), SpeedJump.MIDDLE, 7); SpeedJump.build(s.overworld()); });
		wait(200);
		to(655, 116, 176, 662, 112, 158, 60);
		drawn();
		server(s -> {
			ServerPlayer nora = who(0).p;
			who(0).at(690.5, 112, 157.5, 90);
			jumpTrack = track(nora, "Don't Look Down", false, 1, 2, SpeedJump.START, Direction.WEST, new Object[][] { { SpeedJump.ONE, Direction.WEST }, { SpeedJump.TWO, Direction.NORTH } }, SpeedJump.FINISH, Direction.NORTH);
			board(nora, SpeedJump.BOARD, Direction.SOUTH);
			for (int i = 1; i < 8; i++) who(i).at(690.5, 112, 157.5, 90);
		});
		wait(60);
		photo("jump_land");
		to(640, 124, 176, 662, 110, 156, 65); wait(20); photo("jump_land2");
		for (int i = 0; i < 8; i++) { int n = i; server(s -> runner(n, n * 16)); }
		feet(8, () -> {
			to(677.5, 114.4, 161.5, 688, 113.9, 156.6, 55);
			wait(10); go(); wait(26);
			photo("jump_grid");
			to(657.4, 114.5, 168.6, 660.4, 114.5, 158.5, 62);
			until("on the way", 400, s -> to[0] >= 4);
			leaps("jump_big1", 4);
			to(648.8, 115.9, 162.4, 660, 113.8, 160.2, 58);
			leaps("jump_front", 5);
			to(650.5, 109, 166.5, 654.6, 114.6, 158.4, 60);
			leaps("jump_below", 5);
			to(661, 118.2, 164.5, 652, 111, 157, 65);
			leaps("jump_down", 6);
			to(640.6, 118.2, 150.5, 635.8, 116.2, 140, 58);
			until("somebody is there", 300, s -> Heats.passed(who(2).id()) < 0 || to[2] >= 10);
			photo("jump_finish");
		});
		slips = 3;
		for (int i = 0; i < 8; i++) { int n = i; server(s -> runner(n, n * 16)); }
		feet(8, () -> {
			go();
			to(649.4, 112.9, 164.4, 649.9, 113.5, 157.6, 62);
			until("a slip", 500, s -> to[3] == 6 && who(3).p.getY() < 113.4);
			photo("jump_slip");
			photo("jump_slip2");
			to(664.5, 115.2, 167.8, 658.4, 114.2, 159, 62);
			leaps("jump_big2", 4);
			to(654.6, 115.4, 164.4, 664, 113.9, 160.2, 62);
			leaps("jump_big3", 4);
			to(637.5, 118.4, 162.5, 647.5, 114.8, 156, 60);
			leaps("jump_big4", 7);
		});
		cmd("team modify runners nametagVisibility always");
		andMe();
		cmd("team leave @a");
		slips = -1;
		server(s -> {
			double[][] at = { { 634.3, 138.4 }, { 637.6, 138.2 }, { 636.2, 139.8 }, { 638.4, 140.2 } };
			for (int i = 0; i < 4; i++) { Actor x = who(i); x.at(at[i][0], 115.1, at[i][1], 180); x.look(636, 117, 136); x.p.setYBodyRot(x.p.getYRot()); }
			for (int i = 4; i < 8; i++) who(i).at(690, 112, 157, 90);
		});
		to(639.8, 117.6, 142.2, 635.8, 116.8, 136.4, 60);
		wait(30);
		server(s -> who(1).swing());
		photo("jump_board_people");
		to(636, 117.2, 139.6, 636, 117.05, 136.4, 50);
		server(s -> { for (int i = 0; i < 4; i++) who(i).at(690, 112, 155, 90); });
		wait(5);
		photo("jump_board");
	}

	// ---- menus of the races

	/** Tracks of other friends, so that the list looks as it does after some days of playing. */
	private void others() {
		server(s -> {
			UUID me = me(s).getUUID();
			other(s, "River Rapids", 6, true, 1, 700, 210, 9, 23, true, new int[] { 6, 3, 1 }, new int[] { 1284, 1337, 1420 }, 20);
			other(s, "Treetop Trail", 3, false, 1, 560, 60, 12, 17, true, new int[] { 0, 3, 5 }, new int[] { 1711, 1744, 1902 }, 0);
			other(s, "Old Mine Escape", 4, false, 2, 760, -40, 6, 11, true, new int[] { 2, 4 }, new int[] { 2235, 2410 }, 50);
			other(s, "Lighthouse Loop", 2, true, 3, 420, 330, 7, 31, true, new int[] { 2, 7, 0, 5 }, new int[] { 2960, 2971, 3055, 3190 }, 10);
			note("tracks " + Tracks.all(s).size() + " me " + me);
		});
	}
	private void other(MinecraftServer s, String name, int owner, boolean boats, int laps, int x, int z, int checkpoints, int runs, boolean open, int[] who, int[] ticks, long fee) {
		List<Route.Plate> all = new ArrayList<>();
		java.util.Random r = new java.util.Random(name.hashCode());
		double a = r.nextDouble() * 6, px = x, pz = z;
		for (int i = 0; i < checkpoints; i++) { a += r.nextDouble() - .3; px += Math.cos(a) * 42; pz += Math.sin(a) * 42; all.add(new Route.Plate(BlockPos.containing(px, 70, pz), Direction.NORTH, boats ? 4 : 1)); }
		List<Time> best = new ArrayList<>();
		for (int i = 0; i < who.length; i++) best.add(new Time(who(who[i]).id(), ticks[i], List.of(), 0));
		Map<UUID, Long> pot = fee == 0 ? Map.of() : Map.of(who(1).id(), fee * 2, who(5).id(), fee);
		Track t = new Track(UUID.nameUUIDFromBytes(name.getBytes()), name, who(owner).id(), new Route(net.minecraft.world.level.Level.OVERWORLD, boats, laps, new Route.Plate(new BlockPos(x, 70, z), Direction.NORTH, 2), List.copyOf(all), java.util.Optional.empty()), fee, 6, open, true, List.copyOf(best), pot, runs, fee * runs / 5);
		try { var put = Tracks.class.getDeclaredMethod("put", MinecraftServer.class, Track.class); put.setAccessible(true); put.invoke(null, s, t); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	private void tab(int n) {
		t.runOnClient(mc -> {
			Class<?> c = mc.screen.getClass();
			try {
				try { var m = c.getDeclaredMethod("tab", int.class); m.setAccessible(true); m.invoke(mc.screen, n); }
				catch (NoSuchMethodException none) { var f = c.getDeclaredField("tab"); f.setAccessible(true); f.setInt(mc.screen, n); var r = dev.season.client.ui.SeasonScreen.class.getDeclaredMethod("refresh"); r.setAccessible(true); r.invoke(mc.screen); }
			} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		});
		wait(6);
	}
	private void menus() {
		friends();
		others();
		if (iceTrack != null) {
			meTo(-742.5, 64.1, 688.5, 90);
			server(s -> edit(me(s), iceTrack, RacesNet.Change.FEE, 0, 25, ""));
			wait(20);
			open(() -> dev.season.client.phone.PhoneApps.get("races").open().get());
			wait(25);
			menu("races_open");
			tab(1); menu("races_mine");
			tab(2); menu("races_howto");
			close();
			server(s -> Heats.act(me(s), "LOOK", iceTrack, 0));
			wait(16);
			menu("races_start");
			close();
			server(s -> { ServerPlayer p = me(s); for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).getItem() == Races.BOOK) { ItemStack b = p.getInventory().getItem(i); p.getInventory().setItem(i, ItemStack.EMPTY); p.setItemInHand(InteractionHand.MAIN_HAND, b); } Races.BOOK.use(p.level(), p, InteractionHand.MAIN_HAND); });
			wait(16);
			menu("races_book_track");
			tab(1); menu("races_book_way");
			tab(2); menu("races_book_more");
			close();
			server(s -> me(s).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		}
		if (jumpTrack != null) {
			meTo(689.5, 112.1, 157.5, 90);
			wait(30);
			server(s -> Heats.act(me(s), "LOOK", jumpTrack, 0));
			wait(16);
			menu("races_start_jump");
			close();
		}
	}

	// ---- tournaments

	/** Nora starts it, everybody in the list says yes. Returns the middle of the arena, when all are inside and wait for the countdown. */
	private BlockPos tournament(String game, long fee, int players, boolean meToo, String join) {
		BlockPos home = ask(s -> s.getRespawnData().pos());
		onFoot(home.getX() + .5, home.getZ() + .5);
		server(s -> {
			for (int i = 0; i < NAMES.length; i++) if (Arena.holds(who(i).p)) note(NAMES[i] + " is still away");
			String why = Arena.start(who(0).p, game, false, false, fee);
			if (!why.isEmpty()) note("cannot start: " + why);
			for (int i = 1; i < NAMES.length; i++) Arena.press(who(i).p, i < players ? Talk.Click.JOIN : Talk.Click.NOT_NOW, who(i).id());
		});
		if (join != null) { wait(50); menu(join); }
		server(s -> Arena.press(me(s), meToo ? Talk.Click.JOIN : Talk.Click.NOT_NOW, me(s).getUUID()));
		wait(2);
		close();
		until("everybody is inside", 3000, s -> Arena.running() != null && Arena.running().phase() == Tournament.Phase.COUNTDOWN);
		return ask(s -> Arena.running().center());
	}
	private void begins() { until("it begins", 400, s -> Arena.running() != null && Arena.running().phase() == Tournament.Phase.PLAY); }
	private void watch() { server(s -> Arena.press(me(s), Talk.Click.WATCH, me(s).getUUID())); until("I am inside", 100, s -> Arena.running() != null && Arena.holds(me(s))); wait(10); }
	private void allHome() {
		server(s -> { for (Actor a : actors) Arena.press(a.p, Talk.Click.LEAVE, a.id()); Arena.press(me(s), Talk.Click.LEAVE, me(s).getUUID()); });
		until("it is over", 600, s -> Arena.running() == null && !Arena.deciding());
		wait(5);
	}

	// ---- spleef

	private static void dig(BlockPos c, Actor a, double x, double z, double r) {
		for (int dx = (int) Math.floor(x - r); dx <= x + r; dx++) for (int dz = (int) Math.floor(z - r); dz <= z + r; dz++) if (Math.hypot(dx - x, dz - z) <= r) a.p.gameMode.destroyBlock(c.offset(dx, 0, dz));
		a.swing();
	}
	private static Actor put(BlockPos c, Actor a, double x, double y, double z, double tx, double ty, double tz) { Vec3 v = by(c, x, y, z), to = by(c, tx, ty, tz); a.at(v.x, v.y, v.z, 0); a.look(to.x, to.y, to.z); a.p.setYBodyRot(a.p.getYRot()); return a; }

	private void spleef() {
		friends();
		fov(70);
		BlockPos c = tournament("races_spleef", 100, 8, true, "spleef_join");
		look(by(c, 0, 1, 0));
		wait(148);
		view("spleef_countdown");
		begins();
		Actor nora = who(0), milo = who(1), zed = who(2), ivy = who(3), rex = who(4), luna = who(5), finn = who(6), kai = who(7);
		server(s -> {
			ServerPlayer p = me(s);
			Vec3 v = by(c, 0, 1, 13);
			p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), 180, 8, false);
			put(c, nora, -2.2, 1, 8.4, 0, 1, 5);
			put(c, milo, 2.6, 1, 6.6, .5, 0, 5.5);
			put(c, zed, -5.5, 1, 3, -2, 1, 6);
			put(c, ivy, 5.5, 1, 1.5, 2, 1, 6);
			put(c, rex, 0, 1, 3.4, 0, 1, 8);
			put(c, luna, -9, 1, -2, -6, 0, 0);
			put(c, finn, 8.5, 1, 5, 6, 0, 4);
			put(c, kai, 1.5, 1, -6, 0, 1, 0);
		});
		look(by(c, 0, 1.2, 4));
		wait(14);
		server(s -> { dig(c, milo, .5, 6, 1.6); dig(c, nora, -3, 6, 1.4); dig(c, ivy, 5, -.5, 1.5); dig(c, luna, -6.5, 0, 1.7); dig(c, finn, 6, 4, 1.2); });
		wait(8);
		server(s -> { dig(c, milo, 1, 4.5, 1.2); dig(c, nora, -1.4, 7, .9); dig(c, zed, -4, 4.4, 1); dig(c, kai, 1, -4, 1.3); });
		wait(60);
		server(s -> { put(c, rex, -.4, -1.1, 5.6, 0, 3, 9).falls = false; dig(c, nora, -2, 5, 1); dig(c, milo, 2, 5, .9); dig(c, finn, 5, 6, 1); zed.swing(); });
		wait(1);
		view("spleef_player");
		// From here on the one at the PC has fallen and may fly around as a camera.
		server(s -> { ServerPlayer p = me(s); Vec3 v = by(c, 0, -20, 0); p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), 0, 0, false); });
		until("I am out", 60, s -> me(s).isSpectator());
		wait(5);
		server(s -> { dig(c, luna, -5, -3, 1.6); dig(c, ivy, 3.5, .5, 1.5); dig(c, kai, 2, -8, 1.6); dig(c, finn, 8, 8, 1.4); dig(c, zed, -8, 4.5, 1.5); dig(c, milo, 3, 9, 1.2); });
		fov(55);
		Runnable action = () -> {
			server(s -> {
				put(c, nora, -2.6, 1, 8.1, -.5, 0, 6.5); put(c, milo, 3.4, 1, 6.4, 1, .5, 5.5); put(c, zed, -6, 1, 2.6, -1, 0, 5); put(c, ivy, 6.2, 1, 2, 3, 0, 3); put(c, luna, -8.6, 1, -2, -5, 0, -2); put(c, finn, 8.6, 1, 5.4, 6, 0, 5); put(c, kai, .6, 1, -5.8, 1, 0, -3.6);
				put(c, rex, -.4, -1.3, 5.4, -2, 3, 9);
				rex.falls = false;
			});
			wait(4);
		};
		int[] n = { 0 };
		Runnable sparks = () -> server(s -> {
			int k = n[0]++;
			dig(c, nora, -6.4 - k * .3, 7.6 + k * .4, 1.1); dig(c, milo, 6.2 + k * .4, 4.6, 1.1); dig(c, zed, -5.4, .2 - k * .4, 1); dig(c, ivy, 5.4 + k * .4, 8.4, .9);
			finn.p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SNOWBALL, 8));
			finn.p.gameMode.useItem(finn.p, finn.p.level(), finn.p.getMainHandItem(), InteractionHand.MAIN_HAND);
			finn.swing();
		});
		// A big hole in the middle; two dig at its edge, and somebody has just lost the ground.
		action.run();
		server(s -> { dig(c, milo, 0, 5, 2.4); dig(c, nora, .4, 4.4, 2.2); });
		Runnable round = () -> server(s -> {
			// Snow below those who only dig, whatever has been dug there before.
			ServerLevel l = nora.p.level();
			for (double[] f : new double[][] { { -3.2, 6.7 }, { 3.1, 4.3 }, { -2.6, 1.5 }, { 3, 7.6 }, { -7.6, 2 }, { 7.4, 1.4 }, { .4, -1.6 } }) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
				int bx = (int) Math.round(f[0] + x), bz = (int) Math.round(f[1] + z);
				if (Math.hypot(bx, bz - 5) > 2.4 && l.getBlockState(c.offset(bx, 0, bz)).isAir()) l.setBlock(c.offset(bx, 0, bz), net.minecraft.world.level.block.Blocks.SNOW_BLOCK.defaultBlockState(), 2);
			}
			put(c, nora, -3.2, 1, 6.7, -.2, -.6, 5.2); put(c, milo, 3.1, 1, 4.3, .2, -.4, 5); put(c, zed, -2.6, 1, 1.5, 0, 0, 5); put(c, ivy, 3, 1, 7.6, 0, 0, 5); put(c, luna, -7.6, 1, 2, -3, 1, 5); put(c, finn, 7.4, 1, 1.4, 0, 1.4, 5.4); put(c, kai, .4, 1, -1.6, 0, 1, 4);
			nora.swing(); milo.swing();
		});
		// Falls for real, from the edge into the hole, and is caught on the way.
		java.util.function.DoubleConsumer drop = y -> server(s -> { put(c, rex, 0, y, 5.2, -1.4, y + 4, 9); rex.falls = true; });
		round.run();
		shot(c, -.9, 4.7, 11.4, .1, -.5, 4.7); fov(60); wait(6); round.run(); drop.accept(.6); wait(3); sparks.run(); photo("spleef_drop");
		shot(c, 0, 5.6, 14.4, 0, .5, 3.6); fov(55); wait(6); round.run(); drop.accept(1.0); wait(3); sparks.run(); photo("spleef_drop2");
		shot(c, -1.6, 2.5, 12.6, .3, 1.7, 4.4); fov(60); wait(6); round.run(); drop.accept(1.7); wait(2); sparks.run(); photo("spleef_low");
		shot(c, -4.4, 2.3, 11.2, .7, .9, 4.4); fov(58); wait(6); round.run(); drop.accept(1.4); wait(2); sparks.run(); photo("spleef_edge");
		shot(c, 5.8, 3.2, 10.6, -.4, .2, 4.6); fov(56); wait(6); round.run(); drop.accept(1); wait(3); sparks.run(); photo("spleef_edge2");
		server(s -> { put(c, luna, 2.8, -6, 2.6, 0, -2.4, 5); put(c, finn, -1.4, -6, 1.6, 0, -2.4, 5); });
		shot(c, -2.9, -5.0, 8.4, .4, -1.3, 4.6); fov(72); wait(6); drop.accept(0); wait(4); sparks.run(); photo("spleef_below");
		shot(c, -4.6, -4.7, 1.2, .6, -1.6, 5.6); fov(66); wait(6); drop.accept(.2); wait(4); sparks.run(); photo("spleef_below2");
		server(s -> { put(c, luna, 3, -6, 3, 0, -3, 5); rex.falls = false; put(c, rex, -.4, -3, 5.4, -2, 3, 9); });
		shot(c, -21, 3.6, 24, -1, -6, 1); fov(50); wait(6); photo("spleef_floors");
		// Down to the last one.
		server(s -> { rex.falls = true; for (Actor a : List.of(rex, luna, ivy, finn, kai, zed, milo)) { Vec3 v = by(c, 0, -19, 0); a.at(v.x, v.y, v.z, 0); } });
		server(s -> put(c, nora, -2.6, 1, 9.6, -1, 2.4, 13));
		shot(c, -1, 2.6, 14.5, -2.6, 2.2, 9.6);
		wait(40);
		view("spleef_winner");
		until("it is over", 400, s -> Arena.running() == null);
	}

	// ---- pig race

	/** The same numbers as in PigTrack, which only its own part can see. */
	private static final double HALF = 22, MID = 8.5, BEND = Math.PI * MID, LAP = 4 * HALF + 2 * BEND;
	private static double[] pigPoint(double s, double side) {
		double r = MID + side, t = ((s % LAP) + LAP) % LAP;
		if (t < HALF) return new double[] { t, -r };
		if (t < HALF + BEND) { double a = (t - HALF) / MID - Math.PI / 2; return new double[] { HALF + Math.cos(a) * r, Math.sin(a) * r }; }
		if (t < 3 * HALF + BEND) return new double[] { HALF - (t - HALF - BEND), r };
		if (t < LAP - HALF) { double a = (t - 3 * HALF - BEND) / MID - Math.PI / 2; return new double[] { -HALF - Math.cos(a) * r, -Math.sin(a) * r }; }
		return new double[] { t - LAP, -r };
	}
	private static float pigYaw(double s) { double[] a = pigPoint(s - .5, 0), b = pigPoint(s + .5, 0); return (float) Math.toDegrees(Math.atan2(-(b[0] - a[0]), b[1] - a[1])); }

	private void pigs() {
		friends();
		fov(70);
		BlockPos c = tournament("races_pigs", 50, 8, true, "pigs_join");
		double[] way = new double[8], side = { -2.6, -.6, 1.4, 3.3, -1.7, .4, 2.4, -3.1 };
		for (int i = 0; i < 8; i++) way[i] = -4 - 3.2 * (i / 4) - (i % 4) * .5;
		driver = s -> {
			if (Arena.running() == null || Arena.running().phase() != Tournament.Phase.PLAY) return;
			double mean = 0;
			for (double d : way) mean += d / 8;
			for (int i = 0; i < 8; i++) {
				ServerPlayer p = who(i).p;
				if (p == null || !(p.getVehicle() instanceof Pig pig)) continue;
				// They stay together, and still overtake each other all the time.
				double wish = mean + 2.6 * Math.sin(s.getTickCount() / 90.0 + i * 2.1) + (i == 2 ? 1.2 : 0);
				way[i] += Math.clamp(pace + (wish - way[i]) * .02, pace * .6, pace * 1.5);
				double sd = side[i] + .5 * Math.sin(s.getTickCount() / 40.0 + i);
				double[] at = pigPoint(way[i], Math.clamp(sd, -3.5, 3.6));
				float yaw = pigYaw(way[i]);
				pig.setPos(by(c, at[0], 1, at[1]));
				pig.setYRot(yaw); pig.setYBodyRot(yaw); pig.setYHeadRot(yaw);
				p.setYRot(yaw); p.setYHeadRot(yaw); p.setYBodyRot(yaw); p.setXRot(8);
				if (s.getTickCount() % 230 == i * 27) p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
			}
		};
		look(by(c, 6, 1.6, -8.5));
		wait(140);
		view("pigs_countdown");
		shotFromMe(c, "pigs_player", way);
		server(s -> Arena.press(me(s), Talk.Click.LEAVE, me(s).getUUID()));
		wait(5);
		watch();
		// The camera stands ready, and the photo is taken when they come.
		pass(c, way, LAP + 9.5, "pigs_big1", 3.9, -1.3, 1.7, -2.5, .3, 1.55, 62);
		pass(c, way, LAP + 31, "pigs_bend", 3.7, 2.6, 1.6, -2, .3, 1.5, 64);
		pass(c, way, LAP + 78, "pigs_side", 1.6, 5.9, 2.5, -1.8, 0, 1.2, 62);
		pass(c, way, 2 * LAP - 33, "pigs_bend2", 4.0, -2.0, 1.5, -2, .5, 1.6, 60);
		pass(c, way, 2 * LAP + 7, "pigs_big2", 3.8, .2, 1.45, -3, -.1, 1.9, 66);
		pass(c, way, 2 * LAP + 52, "pigs_low", 3.3, -.4, 1.25, -2, .2, 1.7, 68);
		pace = .45;
		until("they are nearly there", 900, s -> way[2] > 3 * LAP - 9 || Arena.running() == null || Arena.running().phase() != Tournament.Phase.PLAY);
		fov(60);
		camera(ask(s -> Arena.running().level()), pig(c, 3 * LAP + 6.4, 2.6, 2.1), pig(c, 3 * LAP - 1.5, -.3, 2.2));
		pace = .3;
		until("somebody wins", 300, s -> Arena.running() == null || Arena.running().phase() == Tournament.Phase.END);
		wait(3);
		photo("pigs_finish");
		wait(30);
		view("pigs_winner");
		driver = null;
		allHome();
	}
	private static Vec3 pig(BlockPos c, double s, double side, double y) { double[] p = pigPoint(s, side); return by(c, p[0], y, p[1]); }
	/** Camera and target count along the way from where the first pig is then. */
	private void pass(BlockPos c, double[] way, double at, String name, double cs, double cside, double ch, double ts, double tside, double th, int fov) {
		pace = .5;
		fov(fov);
		camera(ask(s -> Arena.running() == null ? null : Arena.running().level()), pig(c, at + cs, cside, ch), pig(c, at + ts, tside, th));
		until(name + " near", 700, s -> max(way) > at - 7);
		pace = .3;
		until(name, 200, s -> max(way) > at - 1);
		photo(name);
	}
	private static double max(double[] all) { double m = -1e9; for (double d : all) m = Math.max(m, d); return m; }
	/** The one at the PC rides in the middle of them and looks along the way; their own game steers the pig. */
	private void shotFromMe(BlockPos c, String name, double[] way) {
		begins();
		pace = .27;
		for (int i = 0; i < 150; i++) {
			t.runOnClient(mc -> {
				double x = mc.player.getX() - c.getX() - .5, z = mc.player.getZ() - c.getZ() - .5, s = 0, best = 1e9;
				for (double d = -20; d < 60; d += .5) { double[] q = pigPoint(d, 0); double far = Math.hypot(q[0] - x, q[1] - z); if (far < best) { best = far; s = d; } }
				double[] to = pigPoint(s + 7, 0);
				Vec3 v = by(c, to[0], 1.4, to[1]).subtract(mc.player.getEyePosition());
				mc.player.setYRot((float) Math.toDegrees(Math.atan2(-v.x, v.z)));
				mc.player.setXRot(9);
			});
			t.waitTick();
			if (i == 45) view(name + "1");
			if (i == 85) view(name + "2");
			if (i == 125) view(name + "3");
		}
	}

	// ---- build battle

	private static final int[] STYLE = { SpeedBalloon.HEART, SpeedBalloon.CIRCUS, SpeedBalloon.CREEPER, SpeedBalloon.RAINBOW, SpeedBalloon.CUBE, SpeedBalloon.NIGHT };
	private static final Item[] WOOL = { Items.PINK_WOOL, Items.RED_WOOL, Items.LIME_WOOL, Items.YELLOW_WOOL, Items.HAY_BLOCK, Items.PURPLE_CONCRETE };

	/** One of the themes from the mod's own list, so that all photos show the same. */
	private static void theme(String theme) {
		try {
			var play = Class.forName("dev.season.races.BuildBattle$Play");
			var now = play.getDeclaredField("now"); now.setAccessible(true);
			var field = play.getDeclaredField("theme"); field.setAccessible(true);
			field.set(now.get(null), theme);
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	/** The lawn of whoever stands there at the beginning. */
	private static BlockPos lawn(ServerPlayer p) { return BlockPos.containing(p.position()).offset(0, -1, -6); }

	private void hover(Actor a, BlockPos lawn, double x, double y, double z, double tx, double ty, double tz, Item in) {
		a.falls = false;
		a.p.getAbilities().flying = true;
		put(lawn, a, x, y, z, tx, ty, tz);
		a.holds(in);
	}

	private void build() {
		friends();
		BlockPos c = tournament("races_build", 0, 6, false, "build_join");
		BlockPos[] at = new BlockPos[6];
		server(s -> { theme("Hot-air balloon"); for (int i = 0; i < 6; i++) at[i] = lawn(who(i).p); });
		begins();
		watch();
		// Half done: everybody at work.
		int[] to = { 17, 15, 20, 14, 13, 18 };
		server(s -> { for (int i = 0; i < 6; i++) SpeedBalloon.build(s.getLevel(who(i).p.level().dimension()), at[i], STYLE[i], to[i]); });
		Runnable work = () -> server(s -> {
			hover(who(0), at[0], -4.5, 16, 5.8, -3, 17.5, 4.5, WOOL[0]);
			hover(who(1), at[1], 5.6, 13.4, 5.4, 3.5, 14.8, 4, WOOL[1]);
			hover(who(2), at[2], 1.5, 18.2, 8.2, 1, 20, 5, WOOL[2]);
			hover(who(3), at[3], -5.2, 12, 5, -3.4, 14, 3.5, WOOL[3]);
			hover(who(4), at[4], 3, 12.4, 7.4, 2, 13.4, 5, WOOL[4]);
			hover(who(5), at[5], -3.2, 16.6, 7.6, -2, 18, 5, WOOL[5]);
			for (int i = 0; i < 6; i++) who(i).swing();
		});
		work.run();
		note("plots " + java.util.Arrays.toString(at) + " middle " + c);
		fov(50);
		shot(at[0], -8.6, 17.4, 11.6, -2.6, 16.7, 3.4); drawn(); work.run(); photo("build_work_heart");
		shot(at[2], 5.6, 19, 13.2, .7, 18.6, 4); wait(10); work.run(); photo("build_work_creeper");
		shot(at[5], -8, 17.6, 13, -1.8, 16.8, 4); wait(10); work.run(); photo("build_work_night");
		shot(c, -30, 25, 66, 0, 10, 0); wait(20); work.run(); photo("build_half");
		server(s -> { for (int i = 0; i < 6; i++) SpeedBalloon.build(s.getLevel(who(i).p.level().dimension()), at[i], STYLE[i], 99); });
		server(s -> {
			hover(who(0), at[0], 7.5, 12, 7, 2, 18, 4, WOOL[0]);
			hover(who(1), at[1], -6, 8, 9.5, -1, 16, 4, WOOL[1]);
			hover(who(2), at[2], -7, 14, 8.5, 0, 18, 4, WOOL[2]);
			who(3).falls = true; put(at[3], who(3), 0, 6, 0, 3, 6, 10).holds(Items.SPYGLASS); who(3).falls = false;
			hover(who(4), at[4], 5, 1, 7, 0, 14, 2, Items.GOLDEN_CARROT);
			hover(who(5), at[5], 6.5, 15, 8, 1, 18, 3, Items.AMETHYST_CLUSTER);
		});
		fov(50);
		shot(c, -34, 20, 72, -2, 12, 0); drawn(); photo("build_big1");
		shot(c, 0, 15, 74, 0, 14, 0); wait(20); photo("build_big2");
		shot(c, 40, 13, 62, 4, 14, 0); wait(20); photo("build_big3");
		shot(c, -58, 17, 46, 0, 13, -4); wait(20); photo("build_big4");
		// One of them in front of the camera, with their own balloon and all the others behind it.
		server(s -> hover(who(3), c, -42.6, 14.4, 25.8, -34, 17, 17, WOOL[3]));
		fov(58);
		shot(c, -48, 16.2, 34.6, -16, 14, 0); wait(20); server(s -> who(3).swing()); photo("build_big5");
		server(s -> hover(who(5), c, 26.4, 15, 26, 33, 18, 18, WOOL[5]));
		shot(c, 21, 16.2, 35.5, 30, 15.4, 8); wait(20); server(s -> who(5).swing()); photo("build_big6");
		fov(60);
		shot(at[3], 4, 6.4, 13, 0, 8.5, 0); wait(20); photo("build_basket");
		for (Actor a : actors) a.falls = true;
		allHome();
	}

	private void vote() {
		friends();
		BlockPos c = tournament("races_build", 0, 5, true, null);
		// The night balloon is Kai's plot this time, the one at the PC has built a duck.
		BlockPos[] at = new BlockPos[5], mine = new BlockPos[1];
		server(s -> { theme("Hot-air balloon"); for (int i = 0; i < 5; i++) at[i] = lawn(who(i).p); mine[0] = lawn(me(s)); });
		begins();
		look(by(mine[0], 0, 7, 0));
		server(s -> {
			ServerLevel l = me(s).level();
			for (int i = 0; i < 5; i++) SpeedBalloon.build(l, at[i], STYLE[i == 4 ? 5 : i], 99);
			SpeedBalloon.build(l, mine[0], SpeedBalloon.DUCK, 16);
			ServerPlayer p = me(s);
			Item[] bar = { Items.YELLOW_WOOL, Items.ORANGE_CONCRETE, Items.BLACK_CONCRETE, Items.SPRUCE_PLANKS, Items.SPRUCE_FENCE, Items.LANTERN, Items.HAY_BLOCK, Items.SHROOMLIGHT };
			for (int i = 0; i < 8; i++) p.getInventory().setItem(i, new ItemStack(bar[i]));
			p.getInventory().setSelectedSlot(0);
			Vec3 v = by(mine[0], 3.5, 9, 9.8);
			p.getAbilities().flying = true; p.onUpdateAbilities();
			p.teleportTo(l, v.x, v.y, v.z, java.util.Set.of(), 160, 0, false);
			for (int i = 0; i < 5; i++) { Actor a = who(i); a.falls = false; a.p.getAbilities().flying = true; }
		});
		t.runOnClient(mc -> { mc.player.getAbilities().flying = true; mc.player.getInventory().setSelectedSlot(0); });
		fov(70);
		wait(8);
		look(by(mine[0], -1.5, 13, 0));
		view("build_player");
		server(s -> {
			SpeedBalloon.build(me(s).level(), mine[0], SpeedBalloon.DUCK, 99);
			for (int i = 0; i < 5; i++) Races.DONE.use(who(i).p.level(), who(i).p, InteractionHand.MAIN_HAND);
			Races.DONE.use(me(s).level(), me(s), InteractionHand.MAIN_HAND);
		});
		List<BlockPos> plots = new ArrayList<>(List.of(at)); plots.add(mine[0]);
		List<ServerPlayer> owners = new ArrayList<>();
		server(s -> { for (int i = 0; i < 5; i++) owners.add(who(i).p); owners.add(me(s)); });
		java.util.Random r = new java.util.Random(5);
		until("looking", 200, s -> who(0).p.getInventory().countItem(Races.VOTES.getFirst()) > 0 || who(1).p.getInventory().countItem(Races.VOTES.getFirst()) > 0);
		for (int plot = 0; plot < 6; plot++) {
			int[] shown = { -1 };
			server(s -> { for (int i = 0; i < 6; i++) if (owners.get(i).getInventory().countItem(Races.VOTES.getFirst()) == 0) shown[0] = i; });
			if (shown[0] < 0) { note("no plot is shown"); break; }
			BlockPos p = plots.get(shown[0]);
			int own = shown[0];
			// To the side where its face is, all of them, as people do.
			server(s -> {
				for (int i = 0; i < 5; i++) { double a = -1.0 + i * .38; put(p, who(i), Math.sin(a) * 15, 6 + (i * 3 % 5) * 1.6, Math.cos(a) * 15, 0, 14, 0); }
				ServerPlayer q = me(s);
				Vec3 v = by(p, -5, 12.5, 20.5);
				q.teleportTo(q.level(), v.x, v.y, v.z, java.util.Set.of(), 0, 0, false);
				q.getAbilities().flying = true; q.onUpdateAbilities();
			});
			wait(3);
			look(by(p, 0, 14, 0));
			t.runOnClient(mc -> mc.player.getAbilities().flying = true);
			wait(12);
			view("vote_" + plot + "_before");
			server(s -> {
				for (int i = 0; i < 6; i++) if (i != own) {
					int stars = i == 5 ? (own == 2 ? 4 : own == 3 ? 5 : 3) : Math.min(4, (own == 5 ? 4 : own == 1 ? 1 : 2) + r.nextInt(2));
					ServerPlayer q = owners.get(i);
					q.getInventory().setSelectedSlot(stars);
					Races.VOTES.get(Math.min(4, stars)).use(q.level(), q, InteractionHand.MAIN_HAND);
					if (i < 5) who(i).swing();
				}
			});
			t.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(own == 2 ? 4 : own == 3 ? 4 : 3));
			wait(8);
			view("vote_" + plot + "_stars");
			if (plot < 2) {
				server(s -> { Vec3 v = by(p, -13, 10, 21); me(s).teleportTo(me(s).level(), v.x, v.y, v.z, java.util.Set.of(), 0, 0, false); });
				wait(3); look(by(p, 1.5, 11, 6)); wait(3);
				photo("vote_" + plot + "_people");
			}
			until("the next plot", 700, s -> { if (Arena.running() == null || Arena.running().phase() != Tournament.Phase.PLAY) return true; int now = -1, none = 0; for (int i = 0; i < 6; i++) if (owners.get(i).getInventory().countItem(Races.VOTES.getFirst()) == 0) { now = i; none++; } return none > 1 || now != own; });
			wait(3);
		}
		wait(12);
		view("vote_result");
		server(s -> {
			for (int i = 0; i < 5; i++) { double a = -1.0 + i * .38; put(mine[0], who(i), Math.sin(a) * 15, 6 + (i * 3 % 5) * 1.6, Math.cos(a) * 15, 0, 14, 0); }
			ServerPlayer q = me(s);
			Vec3 v = by(mine[0], -6, 9, 21);
			q.teleportTo(q.level(), v.x, v.y, v.z, java.util.Set.of(), 0, 0, false);
		});
		wait(4);
		look(by(mine[0], 0, 15, 0));
		wait(26);
		photo("vote_party");
		until("the end", 400, s -> Arena.running() == null || Arena.running().phase() == Tournament.Phase.END);
		wait(24);
		view("vote_winner");
		for (Actor a : actors) a.falls = true;
		until("it is over", 400, s -> Arena.running() == null);
	}
}
