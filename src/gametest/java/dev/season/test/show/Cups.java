package dev.season.test.show;

import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Store;
import dev.season.arena.Tournament;
import dev.season.client.phone.PhoneApps;
import dev.season.client.ui.Btn;
import dev.season.games.FallingFloor;
import dev.season.games.Floors;
import dev.season.games.MonsterWaves;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.phys.Vec3;

/** Photos of the tournaments. Real matches, started with Arena.start and joined with JOIN, played by test players. */
public class Cups extends CupsLand {
	@Override protected void scenes() {
		home();
		scene("scout", this::scout);
		scene("app", this::app);
		scene("hide", this::hide);
		scene("manhunt", this::hunt);
		scene("itemrace", this::items);
		scene("waves", this::waves);
		scene("floor", this::floor);
		scene("hunger", this::hunger);
		scene("myfight", this::town);
		scene("townfight", this::square);
		scene("last", this::last);
	}

	// ---- home

	private void home() {
		watchdog();
		cmd("difficulty normal");
		gui(3);
		// Not the presents that chests look like at Christmas.
		t.runOnClient(mc -> put(mc.getBlockEntityRenderDispatcher().getRenderer(new net.minecraft.world.level.block.entity.ChestBlockEntity(BlockPos.ZERO, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState())), "xmasTextures", false));
		bell = ask(s -> {
			ServerLevel l = s.overworld();
			var village = l.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_PLAINS);
			BlockPos at = l.getChunkSource().getGenerator().findNearestMapStructure(l, HolderSet.direct(village), BlockPos.ZERO, 100, false).getFirst();
			load(l, at, 5);
			BlockPos found = null;
			for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) for (BlockPos p : l.getChunk((at.getX() >> 4) + x, (at.getZ() >> 4) + z).getBlockEntitiesPos())
				if (l.getBlockEntity(p) instanceof BellBlockEntity && (found == null || p.distSqr(at) < found.distSqr(at))) found = p.immutable();
			return found == null ? top(l, at.getX(), at.getZ()) : found;
		});
		note("home " + bell);
		cmd("setworldspawn %d %d %d".formatted(bell.getX() + 3, ask(s -> floor(s.overworld(), bell.getX() + 3, bell.getZ() + 3)), bell.getZ() + 3));
		server(s -> { ServerPlayer p = me(s); p.setGameMode(GameType.SURVIVAL); p.teleportTo(s.overworld(), bell.getX() + 3.5, floor(s.overworld(), bell.getX() + 3, bell.getZ() + 4), bell.getZ() + 4.5, java.util.Set.of(), 0, 0, false); });
		wait(10);
		spot = ask(s -> me(s).position());
		crew();
		int[] money = { 1840, 960, 2310, 1275, 3120, 700, 1510, 420, 1650 };
		server(s -> {
			List<ServerPlayer> all = new ArrayList<>(all().stream().map(a -> a.p).toList());
			all.add(me(s));
			for (int i = 0; i < all.size(); i++) Money.earn(s, all.get(i).getUUID(), money[i], Money.Source.SHOP, "Sold at the shop");
			for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4; int x = (int) (bell.getX() + Math.cos(a) * 5), z = (int) (bell.getZ() + Math.sin(a) * 5); all().get(i).at(x + .5, floor(s.overworld(), x, z), z + .5, (float) Math.toDegrees(a) + 90); }
		});
		gear();
	}

	private static String shield(String colour, String pattern, String on) { return "shield[base_color=\"%s\",banner_patterns=[{pattern:\"minecraft:%s\",color:\"%s\"}]]".formatted(colour, pattern, on); }
	private static String trim(String item, String pattern, String material) { return "%s[trim={pattern:\"minecraft:%s\",material:\"minecraft:%s\"}]".formatted(item, pattern, material); }
	private void wear(String who, String head, String chest, String legs, String feet, String hand, String off) {
		String[] slots = { "armor.head", "armor.chest", "armor.legs", "armor.feet", "weapon.mainhand", "weapon.offhand" }, items = { head, chest, legs, feet, hand, off };
		for (int i = 0; i < 6; i++) cmd("item replace entity %s %s with %s".formatted(who, slots[i], items[i].isEmpty() ? "air" : items[i]));
	}
	/** Everybody has something else, as after a week on the server. In a tournament with own items they play with copies of it. */
	@Override void gear() {
		cmd("clear @a");
		String sharp = "[enchantments={\"minecraft:sharpness\":4}]";
		wear("Nora", "", trim("diamond_chestplate", "sentry", "gold"), "iron_leggings", "diamond_boots", "diamond_sword" + sharp, shield("light_blue", "cross", "white"));
		wear("Milo", "copper_helmet", "iron_chestplate", "copper_leggings", "copper_boots", "iron_sword", shield("orange", "stripe_center", "white"));
		wear("Zed", "iron_helmet", "chainmail_chestplate", "iron_leggings", "iron_boots", "mace", shield("purple", "rhombus", "yellow"));
		wear("Ivy", "", "leather_chestplate[dyed_color=4031043]", "chainmail_leggings", "leather_boots[dyed_color=5914656]", "bow", "");
		wear("Rex", "", trim("netherite_chestplate", "rib", "redstone"), trim("netherite_leggings", "rib", "redstone"), "netherite_boots", "netherite_axe", shield("red", "stripe_downright", "yellow"));
		wear("Luna", "", trim("golden_chestplate", "wild", "amethyst"), "diamond_leggings", "golden_boots", "golden_sword" + sharp, shield("magenta", "flower", "yellow"));
		wear("Finn", "turtle_helmet", trim("iron_chestplate", "coast", "copper"), "chainmail_leggings", "iron_boots", "iron_axe", shield("green", "creeper", "black"));
		wear("Kai", "", "leather_chestplate[dyed_color=11546150]", "iron_leggings", "iron_boots", "diamond_spear", shield("black", "bricks", "white"));
		wear("@p[name=L4oa]", "iron_helmet", "diamond_chestplate", "iron_leggings", "iron_boots", "diamond_sword" + sharp, shield("blue", "stripe_middle", "white"));
		cmd("give @a arrow 64", "give @a golden_apple 3", "give @a cooked_beef 16", "give @a bow");
	}

	private Tournament match() { return now(); }
	private Stage around(double up, double dx, double dz) { return ask(s -> new Stage(now().level(), Vec3.atBottomCenterOf(now().center()).add(0, up, 0), new Vec3(dx, 0, dz), 0)); }

	// ---- looking for places

	private void scout() {
		List<Land> small = ask(s -> lands(wild(s), 112, 500)), big = ask(s -> lands(wild(s), 160, 150));
		for (Land l : small.subList(0, 10)) note("land 112 " + l);
		for (Land l : big.subList(0, 6)) note("land 160 " + l);
		fov(60);
		for (Land l : small.subList(0, 3)) place("scout-112-" + l.n(), l);
		for (Land l : big.subList(0, 2)) place("scout-160-" + l.n(), l);
		camera(bell.getX() - 14, bell.getY() + 6, bell.getZ() + 14, bell.getX(), bell.getY(), bell.getZ());
		drawn();
		photo("scout-village-1");
		camera(bell.getX() + 24, bell.getY() + 14, bell.getZ() - 24, bell.getX(), bell.getY(), bell.getZ());
		drawn();
		photo("scout-village-2");
	}
	private void place(String name, Land land) {
		Stage st = ask(s -> { load(wild(s), land.mid(), 5); Stage f = find(wild(s), land.mid(), 40, 6, true); note(name + " " + land + " stage " + f); return f; });
		camera(st, -6, 1.7, 0, 4, 1.7, 0);
		drawn();
		photo(name);
	}

	// ---- the app

	private void record(List<Object> out, String game, long ago, long prize, int players, Actor... won) {
		server(s -> {
			try {
				var c = cls("dev.season.arena.Records$Result").getDeclaredConstructors()[0];
				c.setAccessible(true);
				out.add(c.newInstance(Clock.now(s) - ago, game, dev.season.arena.Games.get(game).title(), java.util.Arrays.stream(won).map(Actor::id).toList(), players, prize));
			} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
		});
	}
	/** What the app shows after some evenings: written into the same places where the arena keeps it. */
	@SuppressWarnings({ "unchecked", "rawtypes" }) private void records() {
		List<Object> out = new ArrayList<>();
		record(out, "last_alive", 26 * 1200, 1250, 9, nora);
		record(out, "falling_floor", 35 * 1200, 1150, 8, ivy);
		record(out, "monster_waves", 24000 * 2, 900, 9, rex, nora, finn);
		record(out, "hunger_games", 24000 * 3, 1700, 8, kai);
		record(out, "hide_and_seek", 24000 * 4, 700, 7, luna, milo);
		record(out, "manhunt", 24000 * 5, 600, 6, zed);
		record(out, "last_alive", 24000 * 6, 1350, 9, nora);
		record(out, "item_race", 24000 * 8, 650, 5, finn);
		server(s -> {
			((Store) get(cls("dev.season.arena.Records"), "RESULTS")).set(s, List.copyOf(out));
			Map<UUID, Object> best = new HashMap<>();
			Object[][] all = { { nora.id(), 7, 15, 5400L }, { rex.id(), 5, 14, 3250L }, { ivy.id(), 4, 12, 2900L }, { kai.id(), 3, 11, 2600L }, { finn.id(), 2, 13, 950L }, { luna.id(), 1, 9, 350L }, { milo.id(), 1, 10, 350L }, { zed.id(), 1, 8, 600L } };
			try {
				var c = cls("dev.season.arena.Records$Tally").getDeclaredConstructors()[0];
				c.setAccessible(true);
				for (Object[] a : all) best.put((UUID) a[0], c.newInstance(a[1], a[2], a[3]));
			} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
			((Store) get(cls("dev.season.arena.Records"), "TALLIES")).set(s, Map.copyOf(best));
		});
	}
	private void press(String label) {
		boolean done = t.computeOnClient(mc -> {
			for (var c : mc.screen.children()) if (c instanceof Btn b && b.getMessage().getString().equals(label)) { mc.screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(b.getX() + 2, b.getY() + 2, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false); return true; }
			return false;
		});
		if (!done) note("no button " + label);
		wait(10);
	}

	private void app() {
		records();
		open(() -> PhoneApps.get("tournaments").open().get());
		app("app-play");
		press("Winners");
		app("app-winners");
		press("Best");
		app("app-best");
		close();
		Stage p = plaza(new Vec3(-Math.sqrt(.5), 0, Math.sqrt(.5)), 11);
		fair(p);
		server(s -> { ServerPlayer me = me(s); Vec3 at = p.at(-5, 0); me.setGameMode(GameType.SURVIVAL); me.teleportTo(s.overworld(), at.x, at.y, at.z, java.util.Set.of(), p.yaw(0), 0, false); spot = at; });
		look(p.up(5, 3, 0));
		drawn();
		ask("last_alive", true, false, 100, nora);
		server(s -> { for (Actor a : List.of(rex, ivy, kai, milo, finn)) dev.season.arena.Arena.press(a.p, dev.season.arena.Talk.Click.JOIN, a.id()); });
		wait(40);
		app("join");
	}

	// ---- monster waves

	/** The next wave is this one, as if all before it were beaten. */
	private void wave(MonsterWaves.Run run, int n) {
		server(s -> {
			((Collection<?>) get(run, "coming")).clear();
			for (Mob m : List.copyOf(run.monsters())) m.discard();
			run.monsters().clear();
			for (var e : List.of("wave", "survived")) put(run.siege(), e, n - 1);
			put(run.siege(), "resting", true);
			put(run.siege(), "until", now().time() + 1);
		});
	}
	/** Lets the fight go on. The monsters stay on their feet, so that the arena is full when the photo is taken. */
	private void rages(MonsterWaves.Run run, int ticks, boolean tough) {
		for (int i = 0; i < ticks; i += 5) { server(s -> { if (tough) for (Mob m : run.monsters()) if (m.isAlive()) m.setHealth(m.getMaxHealth()); }); wait(5); }
	}

	private void waves() {
		ask("monster_waves", true, false, 0, nora);
		answers(true, nora, milo, ivy, rex, finn, kai);
		inside();
		begins();
		MonsterWaves.Run run = (MonsterWaves.Run) ask(s -> round());
		Stage c = around(1, 1, 0);
		// On the sand between the pillars and one of the gates.
		Stage o = new Stage(c.level(), c.up(9.5, 0, 0), c.d(), 0);
		wave(run, 10);
		fov(70);
		t.runOnClient(mc -> put(mc.getBlockEntityRenderDispatcher().getRenderer(new net.minecraft.world.level.block.entity.ChestBlockEntity(BlockPos.ZERO, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState())), "xmasTextures", false));
		for (int i = 0; i < 24; i++) { wait(6); server(s -> { me(s).setHealth(me(s).getMaxHealth()); for (Mob m : run.monsters()) m.setHealth(m.getMaxHealth()); }); }
		drawn();
		for (int i = 1; i <= 5; i++) {
			server(s -> { ServerPlayer p = me(s); p.setHealth(15); p.getFoodData().setFoodLevel(18); now().place(p, o.up(-3.6, 0, -.1), o.yaw(0)); });
			form(run, o);
			look(o.up(2.5, 1.5, .1));
			wait(5 + i);
			look(o.up(2.5, 1.5, .1));
			swing();
			seen("waves-play-" + i);
		}
		server(s -> me(s).hurtServer(now().level(), now().level().damageSources().generic(), 1000));
		wait(6);
		look(c.up(0, 0, 0));
		wait(3);
		seen("waves-seat");
		watch();
		if (ask(s -> run.monsters().size()) < 10) { wave(run, 10); rages(run, 150, true); }
		drawn();
		hud(false);
		// Far away, so that its stripes are not in the sky of the photos.
		server(s -> now().border(200, 0));
		Object[][] cams = { { "side", 50, .1, 1.2, 7.6, .9, 2.0, 0.0 }, { "big", 50, -.4, 1.7, 10.6, 1.1, 3.0, 0.0 }, { "faces", 52, 2.6, 1.3, 6.6, -1.0, 1.75, -.6 }, { "back", 54, -5.4, 2.0, 4.2, 1.6, 1.7, -.2 }, { "low", 56, -2.7, .8, 5.0, 1.0, 1.9, -.4 } };
		for (Object[] k : cams) for (int j = 0; j < 3; j++) {
			fov((int) k[1]);
			camera(o.level(), o.up((double) k[2], (double) k[3], (double) k[4]), o.up((double) k[5], (double) k[6], (double) k[7]));
			form(run, o);
			wait(3 + j);
			for (int i = 1; i <= 4; i++) { view("arena2-" + k[0] + "-" + (j * 4 + i)); wait(1); }
		}
	}

	/** Both sides take their places again: six players with shields and swords, and the big wave that comes at them out of the gate. */
	private void form(MonsterWaves.Run run, Stage o) {
		server(s -> {
			Object[][] places = { { rex, -.9, 1.5, 9, false }, { nora, -.7, -1.0, 1, true }, { finn, -1.8, -3.6, 17, false }, { kai, -2.7, .2, 26, false }, { milo, -3.3, -1.7, 34, false }, { ivy, -4.3, 1.3, 0, false } };
			for (Object[] p : places) {
				Actor a = (Actor) p[0];
				Vec3 h = o.up((double) p[1], 0, (double) p[2]);
				if (a.p.position().distanceTo(h) > .4) a.at(h.x, h.y, h.z, o.yaw(0));
				a.each = new CupsHero(h, .9, run::monsters).pause(30).first((int) p[3], (boolean) p[4]);
			}
			Map<net.minecraft.world.entity.EntityType<?>, double[][]> plan = Map.of(
				net.minecraft.world.entity.EntityType.RAVAGER, new double[][] { { 2.6, 1.3 }, { 6.8, -2.9 } },
				net.minecraft.world.entity.EntityType.WITHER_SKELETON, new double[][] { { 1.5, -1.3 }, { 3.6, -3.4 }, { 5.6, 3.0 }, { 5.2, -.3 } },
				net.minecraft.world.entity.EntityType.VINDICATOR, new double[][] { { .9, -4.1 }, { 3.4, -1.3 }, { 6.6, 1.3 }, { 2.4, -5.4 } },
				net.minecraft.world.entity.EntityType.PILLAGER, new double[][] { { 8.4, 3.6 }, { 8.6, -.8 }, { 7.6, -5.4 } },
				net.minecraft.world.entity.EntityType.EVOKER, new double[][] { { 9.6, .4 } });
			Map<net.minecraft.world.entity.EntityType<?>, Integer> next = new HashMap<>();
			for (Mob m : List.copyOf(run.monsters())) {
				double[][] at = plan.get(m.getType());
				int i = next.merge(m.getType(), 1, Integer::sum) - 1;
				if (at == null || i >= at.length) { m.discard(); continue; }
				Vec3 p = o.up(at[i][0], 0, at[i][1]);
				m.teleportTo(p.x, p.y, p.z);
				m.setDeltaMovement(Vec3.ZERO);
				m.setYRot(o.yaw(180)); m.setYHeadRot(o.yaw(180)); m.setYBodyRot(o.yaw(180));
				m.setHealth(m.getMaxHealth());
				all().stream().filter(a -> a.p.level() == m.level() && a.p.isAlive() && !a.p.isSpectator()).min(java.util.Comparator.comparingDouble(a -> a.p.distanceToSqr(m))).ifPresent(a -> m.setTarget(a.p));
			}
			for (var e : now().level().getAllEntities()) if (e instanceof net.minecraft.world.entity.monster.Vex || e instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow || e instanceof net.minecraft.world.entity.item.ItemEntity) e.discard();
		});
	}
	/** Monsters that stand right in front of the lens go to the other side of the group. */
	private void clears(MonsterWaves.Run run, Stage c, Vec3 from, Vec3 to) {
		server(s -> {
			Vec3 way = to.subtract(from).normalize();
			for (Mob m : run.monsters()) {
				Vec3 at = m.position().add(0, m.getBbHeight() * .6, 0), rel = at.subtract(from);
				double ahead = rel.dot(way), aside = rel.subtract(way.scale(ahead)).length();
				if (ahead > -3 && ahead < 5.2 && aside < 1.3 + m.getBbWidth()) { Vec3 far = to.add(way.multiply(1, 0, 1).normalize().scale(5 + m.getRandom().nextDouble() * 3)); m.teleportTo(far.x + (m.getRandom().nextDouble() - .5) * 7, c.o().y, far.z + (m.getRandom().nextDouble() - .5) * 7); }
			}
		});
	}

	// ---- falling floor

	private void floor() {
		ask("falling_floor", false, false, 50, finn);
		Actor[] who = { nora, milo, zed, ivy, rex, luna, finn, kai };
		answers(true, who);
		inside();
		fov(70);
		server(s -> clockTo(200 - 50));
		wait(3);
		for (int i = 0; i < 6; i++) { server(s -> clock(20)); wait(10); }
		drawn();
		look(around(Floors.height(0) + 1.8, 1, 0).o());
		server(s -> clock(200 - 56));
		wait(5);
		seen("floor-count");
		begins();
		Stage c = around(Floors.height(0) + 1, 1, 0);
		FallingFloor.Run run = (FallingFloor.Run) ask(s -> round());
		dash(c, who);
		server(s -> clock(Math.max(now().time(), Floors.GRACE + 1)));
		for (int i = 0; i < 4; i++) { int k = i; server(s -> now().place(me(s), c.up(-10 + k % 2 * 3, 0, k % 2 == 0 ? 9 : -9), c.yaw(0))); wait(8); }
		for (int i = 1; i <= 3; i++) {
			int k = i;
			server(s -> now().place(me(s), c.up(-9 - k * .9, 0, k % 2 * 1.6 - .8), c.yaw(0)));
			look(c.up(-1 - i, .9, 0));
			wait(2);
			look(c.up(-1 - i, .9, 0));
			seen("floor-play-" + i);
			wait(4);
		}
		server(s -> { ServerPlayer p = me(s); p.teleportTo(p.level(), c.o().x, now().center().getY() - 6.0, c.o().z, java.util.Set.of(), 0, 0, false); });
		wait(8);
		Stage u = c.turned(180);
		server(s -> now().border(200, 0));
		chaos(run, who, u);
		camera(u, -25, 9.5, 8, 1, -4.5, 0);
		fov(55);
		burst("floor-wide", 4, 12);
		camera(u, -17, 4.2, 3, -2, -2.2, 0);
		burst("floor-mid", 5, 8);
		stop();

		// The same game again, seen from in front of the runners.
		ask("falling_floor", false, false, 50, finn);
		answers(false, who);
		inside();
		begins();
		watch();
		server(s -> now().border(200, 0));
		Stage d = around(Floors.height(0) + 1, 1, 0);
		FallingFloor.Run again = (FallingFloor.Run) ask(s -> round());
		dash(d, who);
		server(s -> clock(Math.max(now().time(), Floors.GRACE + 1)));
		fov(52);
		camera(d, -8.6, 1.9, .4, 0, .55, 0);
		wait(24);
		burst("floor-dash", 8, 2);
		dash(d.turned(90), who);
		camera(d.turned(90), -7.6, 1.3, -2.6, 0, 1.15, .3);
		wait(26);
		burst("floor-low", 8, 2);
		dash(d.turned(180), who);
		camera(d.turned(180), -5.5, 4.4, 1.2, 2.5, -.4, 0);
		wait(28);
		burst("floor-gap", 7, 2);
		chaos(again, who, d.turned(180));
		camera(d.turned(180), -13, 3.4, 5, 0, -1, 0);
		burst("floor-chaos", 5, 8);
	}
	private static void clockTo(int tick) { clock(tick); }
	/** All of them run side by side towards the camera. */
	private void dash(Stage c, Actor... who) {
		double[][] lanes = { { 11, -1.6 }, { 12.5, 1.5 }, { 10, 4.4 }, { 11.5, -4.6 }, { 14.5, 0 }, { 14, 3.2 }, { 15, -3.1 }, { 13, 6.6 } };
		server(s -> { for (int i = 0; i < who.length; i++) { Vec3 at = c.up(lanes[i][0], 0, lanes[i][1]), to = c.up(-15, 0, lanes[i][1] * .8); who[i].each = null; who[i].at(at.x, at.y, at.z, c.yaw(180)).run(to.x, to.z); } });
	}
	private void chaos(FallingFloor.Run run, Actor[] who, Stage c) {
		server(s -> { for (int i = 0; i < who.length; i++) if (who[i].p.gameMode() == GameType.SURVIVAL) {
			double a = i * Math.PI / 4;
			Vec3 at = c.up(Math.cos(a) * 13, 0, Math.sin(a) * 13);
			who[i].at(at.x, at.y, at.z, 0);
			who[i].each = new CupsRunner(run, now().center(), Math.atan2(at.z - c.o().z, at.x - c.o().x) + Math.PI / 2);
		} });
		wait(110);
	}
}
