package dev.season.test.show;

import com.mojang.blaze3d.platform.InputConstants;
import dev.season.Season;
import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.client.phone.PhoneApps;
import dev.season.missions.Agency;
import dev.season.missions.Book;
import dev.season.missions.Kind;
import dev.season.missions.Missions;
import dev.season.missions.Places;
import dev.season.workers.Box;
import dev.season.workers.Crew;
import dev.season.workers.Job;
import dev.season.workers.Pace;
import dev.season.workers.Person;
import dev.season.workers.Plan;
import dev.season.workers.Survey;
import dev.season.workers.Talk;
import dev.season.workers.Trade;
import dev.season.workers.Worker;
import dev.season.workers.Workers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Workers, secret missions and the phone. */
public class Folk extends FolkBase {
	private final Map<String, Actor> cast = new HashMap<>();
	private static final Map<String, Integer> LOOKS = Map.of("Nora", 5, "Zed", 12, "Milo", 15, "Ivy", 0, "Luna", 8, "Finn", 10, "Rex", 16, "Kai", 2);
	private Actor who(String name) { return cast.computeIfAbsent(name, n -> actor(n, LOOKS.get(n))); }

	@Override protected void scenes() {
		hud();
		scene("house", this::house);
		scene("box", this::box);
		scene("village", this::village);
		scene("vista", this::vista);
	}

	private static Vec3 mid(BlockPos p) { return Vec3.atBottomCenterOf(p); }

	/** Puts something up the way a player does. */
	private static BlockPos place(ServerPlayer p, ItemStack what, BlockPos on, Direction side) {
		p.setItemInHand(InteractionHand.MAIN_HAND, what);
		what.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).relative(side, .5), side, on, false)));
		return on.relative(side);
	}

	// ---- 2. secret missions ----

	private BlockPos home;
	private void house() {
		BlockPos near = biome(Biomes.FLOWER_FOREST);
		BlockPos at = ask(s -> { List<Spot> all = plains(s.overworld(), near, 128, 8, b -> b.is(BiomeTags.IS_FOREST), 3); all.forEach(p -> note("flat " + p)); return top(s.overworld(), all.getFirst().at().getX(), all.getFirst().at().getZ()); });
		camera(at.getX() + 8, at.getY() + 14, at.getZ() + 26, at.getX() + 5, at.getY(), at.getZ());
		flat(at.offset(5, 0, 6), 22);
		home = at;
		server(s -> { FolkKit k = new FolkKit(s.overworld(), at); k.cottage(); k.garden(); k.square(9, 20); k.meadow(-18, -20, 28, 32, .22); });
		cmdAt(at, "place feature minecraft:fancy_oak ~-9 ~ ~-3", "place feature minecraft:birch ~21 ~ ~-13", "place feature minecraft:oak ~-7 ~ ~-15", "place feature minecraft:cherry ~-8 ~ ~9");
		Actor nora = who("Nora"), zed = who("Zed");
		server(s -> {
			nora.at(at.getX() + 4.5, at.getY() + 1, at.getZ() + 2.5, 180);
			BlockPos sign = place(nora.p, new ItemStack(Missions.HOME_SIGN), at.offset(4, 2, 0), Direction.SOUTH);
			note("sign " + s.overworld().getBlockState(sign) + " " + Homes.of(s, nora.id()));
			Places.name(nora.p, sign, "Duck House");
			nora.holds(Items.LANTERN).at(at.getX() + 12.4, at.getY(), at.getZ() + .4, 60);
			Agency.start(zed.p, Kind.DUCK, nora.id());
			zed.at(at.getX() + 9.5, at.getY(), at.getZ() + 2.8, 180);
			mow(s.overworld(), at.offset(13, 0, 6), 5);
			s.overworld().removeBlock(at.offset(9, 1, 1), false);
			BlockPos duck = place(zed.p, new ItemStack(Missions.DUCK), at.offset(9, 0, 1), Direction.UP);
			note("duck " + s.overworld().getBlockState(duck) + " planted " + Agency.planted(s, zed.id()));
			zed.holds(ItemStack.EMPTY).sneak(true).look(at.getX() + 9.5, at.getY() + 1.2, at.getZ() + 1.5);
			nora.watch(zed.p);
		});
		names(false);
		drawn();
		Vec3 o = Vec3.atLowerCornerOf(at);
		for (int time : new int[] { 12650, 12850 }) {
			time(time);
			server(s -> { zed.at(o.x + 9.5, o.y, o.z + 2.8, 180).look(o.x + 9.5, o.y + 1.2, o.z + 1.5); nora.at(o.x + 12.4, o.y, o.z + .4, 60).watch(zed.p); });
			wait(4);
			fov(50);
			camera(null, o.add(19, 2.4, 12), o.add(7, 4.2, 0));
			photo("house_wide_" + time);
			fov(55);
			camera(null, o.add(17, 1.7, 9), o.add(8.5, 4.2, 0));
			photo("house_big_" + time);
			fov(58);
			camera(null, o.add(15.2, 1.3, 7.4), o.add(8.2, 3.6, 0));
			photo("house_low_" + time);
			// They hear something.
			server(s -> { zed.at(o.x + 9.3, o.y, o.z + 2.7, -120).look(o.x + 12.4, o.y + 1.7, o.z + 2.6); nora.at(o.x + 12.5, o.y, o.z + 1.4, 60).watch(zed.p); });
			wait(4);
			camera(null, o.add(15, 1.4, 6.9), o.add(8.4, 3.5, .4));
			photo("house_heard_" + time);
			// They look the wrong way.
			server(s -> { zed.at(o.x + 9.4, o.y, o.z + 2.75, -100).look(o.x + 13.2, o.y + 1.5, o.z + 5.6); nora.at(o.x + 12.4, o.y, o.z + .5, 60).watch(zed.p); });
			wait(4);
			camera(null, o.add(15.2, 1.3, 7.4), o.add(8.2, 3.6, 0));
			photo("house_wrong_" + time);
			camera(null, o.add(14.2, 1.25, 7), o.add(8.8, 3.1, 0));
			photo("house_wrong_near_" + time);
			server(s -> { zed.at(o.x + 9.3, o.y, o.z + 2.7, -120).look(o.x + 12.4, o.y + 1.7, o.z + 2.6); nora.at(o.x + 12.5, o.y, o.z + 1.4, 60).watch(zed.p); });
			wait(4);
			fov(48);
			camera(null, o.add(11.2, 1.35, 7.4), o.add(10.7, 1.45, 1.5));
			burst("house_front_" + time, s -> nora.swing(), this::photo);
		}
		town(at, o);
		time(13300);
		// Inside: somebody sleeps in the wrong bed.
		server(s -> {
			Agency.start(zed.p, Kind.BED, nora.id());
			zed.sneak(false);
			zed.falls = false;
			zed.p.startSleeping(at.offset(8, 1, -7));
			nora.at(at.getX() + 5.5, at.getY() + 1, at.getZ() - .6, 180).look(at.getX() + 8.5, at.getY() + 1.6, at.getZ() - 6);
			s.overworld().setBlock(at.offset(5, 1, 0), FolkKit.state(s.overworld(), "spruce_door[facing=north,half=lower,hinge=left,open=true]"), 18);
			s.overworld().setBlock(at.offset(5, 2, 0), FolkKit.state(s.overworld(), "spruce_door[facing=north,half=upper,hinge=left,open=true]"), 18);
		});
		wait(10);
		fov(60);
		camera(null, o.add(9.6, 3.5, -7.6), o.add(6.2, 1.5, -1.6));
		photo("inside_head");
		camera(null, o.add(3.4, 2.6, -7.2), o.add(7.4, 1.8, -3.8));
		photo("inside_side");
		server(s -> nora.at(o.x + 6.1, o.y + 1, o.z - 3.4, 215).look(o.x + 8.5, o.y + 1.6, o.z - 6.5));
		wait(4);
		fov(55);
		camera(null, o.add(4.6, 3.1, -1.6), o.add(7.8, 1.7, -6));
		photo("inside_shoulder");
		camera(null, o.add(9.6, 2.6, -2.6), o.add(7.2, 1.7, -6));
		photo("inside_right");
		server(s -> nora.at(o.x + 6.3, o.y + 1, o.z - 4.3, 215).look(o.x + 8.5, o.y + 1.6, o.z - 6.6));
		wait(4);
		camera(null, o.add(9.7, 2.9, -2.9), o.add(7.2, 1.7, -5.9));
		photo("inside_right_b");
		fov(60);
		camera(null, o.add(9.7, 2.3, -3.2), o.add(7, 2, -5.7));
		photo("inside_right_c");
		camera(null, o.add(8.4, 2.4, -2.4), o.add(7.3, 1.7, -6));
		photo("inside_right_d");
		server(s -> { zed.p.stopSleeping(); zed.falls = true; zed.at(at.getX() + 7.5, at.getY() + 1, at.getZ() - 4.5, 0); });
		caught(at, o, nora, zed);
	}

	/** Somebody is caught: by the one at the PC, and the one at the PC. */
	private void caught(BlockPos at, Vec3 o, Actor nora, Actor zed) {
		BlockPos bed = at.offset(9, 0, 1);
		time(12950);
		server(s -> {
			s.overworld().removeBlock(bed.above(), false);
			Agency.start(zed.p, Kind.DUCK, nora.id());
			zed.at(o.x + 9.5, o.y, o.z + 2.8, 180);
			place(zed.p, new ItemStack(Missions.DUCK), bed, Direction.UP);
			zed.holds(ItemStack.EMPTY).sneak(true);
			nora.holds(ItemStack.EMPTY).at(o.x + 4.5, o.y + 1, o.z + 1.6, 0).watch(zed.p);
		});
		pockets(new ItemStack(Items.LANTERN), new ItemStack(Season.PHONE), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.TORCH, 18), new ItemStack(Items.BREAD, 9));
		names(true);
		fov(60);
		stand(o.x + 12.2, o.y, o.z + 4.7, o.add(9.7, 1.25, 2.6));
		server(s -> zed.watch(me(s)));
		sleep(5.5);
		quiet();
		clean();
		view("catch_before");
		t.getInput().pressKey(InputConstants.KEY_B);
		sleep(.8);
		clean();
		view("catch_mine");
		sleep(1);
		// And the other way round.
		server(s -> {
			ServerPlayer p = me(s);
			zed.sneak(false).at(o.x + 8, o.y, o.z + 20, 0);
			who("Milo").at(o.x + 5.3, o.y, o.z + 8.2, -140).watch(p);
			s.overworld().removeBlock(bed.above(), false);
			Agency.start(p, Kind.DUCK, nora.id());
			p.teleportTo(s.overworld(), o.x + 9.5, o.y, o.z + 3, java.util.Set.of(), 180, 20, false);
			place(p, new ItemStack(Missions.DUCK), bed, Direction.UP);
			p.getInventory().setItem(0, ItemStack.EMPTY);
			nora.at(o.x + 7.6, o.y, o.z + 5.1, -140).watch(p);
		});
		sleep(.4);
		quiet();
		look(o.add(9.5, 1.3, 1.5));
		wait(4);
		clean();
		view("duck_hidden");
		look(nora.p.getEyePosition().add(0, -.25, 0));
		sleep(6);
		quiet();
		server(s -> Agency.press(nora.p, me(s).getId(), Optional.empty()));
		sleep(.8);
		clean();
		view("busted_a");
		names(false);
		burst("busted_b", s -> nora.swing(), n -> { clean(); view(n); });
		BlockPos sign = at.offset(4, 2, 1);
		plate("home_sign_menu", sign);
		names(false);
		time(12700);
		fov(45);
		server(s -> { zed.at(o.x + 14, o.y, o.z - 12, 0); nora.at(o.x + 5.5, o.y + 1, o.z - .4, 0).look(o.x + 6, o.y + 2.4, o.z + 6); });
		wait(4);
		camera(null, o.add(6.2, 2.7, 4.1), o.add(4.9, 2.2, 1));
		photo("home_sign");
		// The menus near the town, so that the map shows it.
		cmd("gamerule locator_bar false");
		BlockPos far = ask(s -> top(s.overworld(), at.getX() - 60, at.getZ() - 40));
		pockets(new ItemStack(Season.PHONE), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.BREAD, 12), new ItemStack(Items.TORCH, 41));
		time(6000);
		stand(far.getX() + .5, far.getY(), far.getZ() + .5, o.add(5, 3, 0));
		story(at);
		stand(far.getX() + .5, far.getY(), far.getZ() + .5, o.add(5, 3, 0));
		drawn();
		quiet();
		for (String app : List.of("home", "missions")) { open(() -> PhoneApps.get(app).open().get()); t.waitTicks(10); clean(); menu("app_" + app); if (app.equals("missions")) { click("Before"); menu("app_missions_before"); click("The key"); menu("app_missions_key"); click("Now"); } close(); }
	}

	/** The town stone in the middle of a square, with the house behind it. */
	private void town(BlockPos at, Vec3 o) {
		Actor milo = who("Milo"), luna = who("Luna"), finn = who("Finn"), ivy = who("Ivy");
		BlockPos stone = at.offset(9, 1, 20);
		server(s -> {
			milo.at(o.x + 9.5, o.y, o.z + 24, 180);
			place(milo.p, new ItemStack(Missions.TOWN_STONE), stone.below(), Direction.UP);
			Places.name(milo.p, stone, "Ducktown");
			note("town stone " + s.overworld().getBlockState(stone));
			milo.at(o.x + 12.2, o.y, o.z + 22.4, 130).holds(Items.LANTERN);
			luna.at(o.x + 6.6, o.y, o.z + 21.6, -90).holds(Items.BREAD);
			finn.at(o.x + 5.4, o.y, o.z + 23, -60).holds(ItemStack.EMPTY);
			ivy.at(o.x + 13.4, o.y, o.z + 18.2, 90).holds(ItemStack.EMPTY).watch(milo.p);
			luna.watch(finn.p); finn.watch(luna.p); milo.look(o.x + 9.5, o.y + 1.5, o.z + 21);
		});
		wait(14);
		time(12700);
		fov(50);
		camera(null, o.add(11.4, 1.7, 26), o.add(9, 2.5, 19));
		photo("town_wide");
		fov(60);
		camera(null, o.add(10.8, 1.7, 27.4), o.add(9.2, 2.9, 19));
		photo("town_wider");
		fov(48);
		camera(null, o.add(10.4, 1.9, 23.9), o.add(9.3, 2, 20.5));
		photo("town_stone");
		stand(o.x + 9.5, o.y, o.z + 23, o.add(9.5, 1.5, 20.5));
		quiet();
		plate("town_stone_menu", stone);
		server(s -> { for (Actor a : List.of(milo, luna, finn, ivy)) a.at(o.x - 12, o.y, o.z + 22 + a.p.getRandom().nextInt(4), 0); });
	}

	/** The menu of a home sign or a town stone. */
	private void plate(String name, BlockPos pos) {
		t.runOnClient(mc -> Missions.openPlate.accept((dev.season.missions.PlateBlockEntity) mc.level.getBlockEntity(pos)));
		t.waitTicks(10);
		menu(name);
		close();
	}

	// ---- 3. the phone ----

	private void vista() {
		pockets(new ItemStack(Season.PHONE), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.BREAD, 12), new ItemStack(Items.TORCH, 41));
		names(false);
		server(s -> cast.values().forEach(a -> a.at(-440, 70, -2920, 0)));
		BlockPos at = ask(s -> top(s.overworld(), -459, -2923));
		server(s -> mow(s.overworld(), at.offset(-2, 0, 0), 3));
		fov(65);
		time(12500);
		stand(at.getX() + .5, at.getY(), at.getZ() + .5, mid(at).add(-20, 2.5, 0));
		drawn();
		double[][] ways = { { 90, 2.5 }, { 84, 4 }, { 98, 4 } };
		for (int i = 0; i < ways.length; i++) for (int time : new int[] { 12200, 12500, 12750 }) {
			double r = Math.toRadians(ways[i][0]);
			look(mid(at).add(-Math.sin(r) * 20, ways[i][1], Math.cos(r) * 20));
			time(time);
			bare("phone_" + i + "_" + time);
		}
		// A message comes in.
		story(null);
		sleep(.5);
		quiet();
		look(mid(at).add(-20, 2.5, 0));
		server(s -> Notify.send(me(s), "bank", "Milo sent you $200", "It is on your account."));
		sleep(1);
		clean();
		view("phone_message");
		sleep(5);
		quiet();
		t.getInput().pressKey(InputConstants.KEY_U);
		t.waitTicks(14);
		clean();
		menu("phone_home");
		close();
		// Somebody else with a phone, the evening behind them.
		Actor ivy = who("Ivy");
		Vec3 a = mid(ask(s -> top(s.overworld(), -463, -2923)));
		server(s -> { mow(s.overworld(), BlockPos.containing(a), 3); ivy.at(a.x, a.y, a.z, -70).holds(Season.PHONE).look(a.x + 1.3, a.y + .95, a.z + .35); });
		time(12600);
		int[][] eyes = { { 60, 25, 25 }, { 100, 22, 60 }, { 130, 20, 90 }, { 150, 18, 110 }, { 45, 20, 90 } };
		for (int[] c : eyes) {
			orbit(a.add(0, 1.3, 0), c[0], c[1] / 10.0, c[2] / 100.0, 50);
			burst("ivy_" + c[0], s -> ivy.swing(), this::photo);
		}
		// Two of them, and each one looks at their phone.
		Actor finn = who("Finn");
		server(s -> { ivy.at(a.x + .4, a.y, a.z + .8, -80).look(a.x + 1.7, a.y + .95, a.z + .9); finn.at(a.x + .2, a.y, a.z - .7, -80).holds(Season.PHONE).look(a.x + 1.5, a.y + 1, a.z - .4); });
		wait(5);
		orbit(a.add(.3, 1.35, 0), 78, 3, .3, 50);
		photo("two_phones");
		orbit(a.add(.3, 1.35, 0), 60, 2.8, .8, 50);
		photo("two_phones_above");
	}

	private boolean told;
	/** What the one at the PC has lived through before: people, homes, money, missions, messages. */
	private void story(BlockPos town) {
		if (told) return;
		told = true;
		for (String n : List.of("Nora", "Zed", "Milo", "Ivy", "Luna", "Finn")) who(n);
		server(s -> {
			ServerPlayer p = me(s);
			UUID me = p.getUUID();
			Money.earn(s, me, 6240, Money.Source.BANK, "Sold 192 Iron Ingot");
			Money.earn(s, me, 1500, Money.Source.MISSION, "Secret mission: The duck");
			Money.earn(s, me, 480, Money.Source.JOB, "Bank job");
			Map<UUID, String> houses = new HashMap<>();
			int[][] far = { { 40, 96 }, { -188, -92 }, { 142, -174 }, { -96, 168 }, { 236, 74 } };
			String[] names = { "Nora", "Zed", "Milo", "Ivy", "Luna" }, called = { "Duck House", "The Cave", "Milo's Farm", "Treetop", "Sky Tower" };
			BlockPos here = town == null ? p.blockPosition() : town;
			Homes.set(s, me, GlobalPos.of(s.overworld().dimension(), here.offset(-86, 0, -62)));
			houses.put(me, "Hilltop");
			for (int i = 0; i < far.length; i++) { UUID id = who(names[i]).id(); if (Homes.of(s, id).isEmpty()) Homes.set(s, id, GlobalPos.of(s.overworld().dimension(), here.offset(far[i][0], 0, far[i][1]))); houses.put(id, called[i]); }
			store(Places.class, "HOUSES", s, houses);
			long now = Clock.now(s);
			String[][] past = { { "duck", "Nora", "DONE", "" }, { "cookies", "Milo", "DONE", "" }, { "pumpkin", "Zed", "BUSTED", "Zed" }, { "golem", "Ivy", "DONE", "" }, { "shadow", "Luna", "BUSTED", "Luna" }, { "stare", "Milo", "DONE", "" }, { "boat", "Nora", "LATE", "" } };
			List<Book.Past> list = new ArrayList<>();
			long earned = 0;
			int done = 0, busted = 0;
			for (int i = 0; i < past.length; i++) {
				Kind k = Kind.of(past[i][0]);
				Book.End end = Book.End.valueOf(past[i][2]);
				long pay = end == Book.End.DONE ? k.pay : 0;
				earned += pay; if (end == Book.End.DONE) done++; if (end == Book.End.BUSTED) busted++;
				list.add(new Book.Past(k.id(), past[i][1], now - (i * 3 + 2) * Clock.DAY, end, pay, past[i][3]));
			}
			// Two friends were caught with it: half of a pumpkin and half of a bell.
			call(Book.class, null, "page", s, me, new Book.Page(List.copyOf(list), done, busted, 2, earned + 300 + 300));
			Notify.send(p, "bank", "The bank needs Iron Ingots", "Double price for 1 game day.");
			Notify.send(p, "events", "The moon is full tonight", "More monsters than usual, and they carry money. Take a sword, or stay in bed.");
			Notify.send(p, "bounties", "Wanted: Zed", "There is $1,200 on their head.");
			Notify.send(p, "workers", "Hilda is done", "1,260 blocks dug. 4 ores glow for you.");
			Agency.start(p, Kind.DUCK, who("Nora").id());
		});
	}
	@SuppressWarnings("unchecked") private static void store(Class<?> in, String field, MinecraftServer s, Object value) {
		try { var f = in.getDeclaredField(field); f.setAccessible(true); ((dev.season.api.Store<Object>) f.get(null)).set(s, value); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}

	// ---- 1. workers ----

	private static Person worker(MinecraftServer s, String name, Trade trade, int patience, BlockPos home) {
		Person p = new Person(UUID.nameUUIDFromBytes(name.getBytes()), name, trade, patience, 720, GlobalPos.of(s.overworld().dimension(), home), Map.of(), Optional.empty(), 0);
		Crew.save(s, p);
		return p;
	}

	private void box() {
		BlockPos at = ask(s -> top(s.overworld(), 312, 180));
		int dx = 0, dz = -1, sx = 1, sz = 0;
		time(11300);
		names(false);
		var world = net.minecraft.world.level.Level.OVERWORLD;
		Vec3 m = mid(at);
		BlockPos chest = ask(s -> top(s.overworld(), at.getX() - 4, at.getZ() - 3));
		ItemStack stick = FolkWork.stick("Bruno", at.offset(-6, 0, -5), at.offset(5, 8, -14), chest);
		Plan plan = stick.get(Workers.PLAN);
		Actor nora = who("Nora");
		camera(null, m.add(4.5, 2.6, 6.5), m.add(-1, 3.4, -8));
		pockets(stick.copy());
		server(s -> {
			ServerLevel l = s.overworld();
			l.setBlock(chest, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH), 3);
			Vec3 a = mid(top(l, at.getX() - 2, at.getZ()));
			nora.at(a.x, a.y, a.z, 180).holds(stick.copy()).look(m.x - 1, m.y + 5, m.z - 9);
			worker(s, "Bruno", Trade.MINER, 4, top(l, at.getX() + 1, at.getZ() + 1));
		});
		fov(55);
		drawn();
		until("Bruno is there", 100, s -> FolkWork.body("Bruno") != null);
		server(s -> { Worker b = FolkWork.body("Bruno"); if (b != null) Talk.open(nora.p, b); });
		wait(20);
		double[][] eyes = { { 4.5, 2.6, 6.5, -1, 3.4, -8, 55 }, { 2.5, 2, 5.5, -.8, 3, -4, 60 }, { 10, 7, 6, 0, 3, -8, 55 } };
		for (int i = 0; i < eyes.length; i++) {
			double[] e = eyes[i];
			eye(m, e[0], e[1], e[2], m.add(e[3], e[4], e[5]), (int) e[6]);
			glowing("box_" + i);
		}
		// Nearer, and in the evening.
		Vec3 n = ask(s -> mid(top(s.overworld(), at.getX() - 1, at.getZ() + 2))), k = ask(s -> mid(top(s.overworld(), at.getX() + 2, at.getZ() + 2)));
		server(s -> {
			mow(s.overworld(), at.offset(1, 0, 4), 6);
			nora.at(n.x, n.y, n.z, 180);
			Crew.remove(s, FolkWork.id("Bruno"));
			worker(s, "Bruno", Trade.MINER, 4, BlockPos.containing(k));
		});
		until("Bruno is there again", 100, s -> FolkWork.body("Bruno") != null);
		server(s -> { Worker b = FolkWork.body("Bruno"); if (b != null) Talk.open(nora.p, b); });
		wait(16);
		double[][] near = { { 3, 1.9, 6.2, -.6, 3.2, -4, 58 }, { 6, 2, 7, -3, 3.5, -3, 64 }, { 6.6, 2.1, 5.6, -4, 3.4, -3, 64 }, { 5, 1.9, 6.6, -2.4, 3.4, -4, 60 } };
		for (int time : new int[] { 11300, 12050, 12250 }) {
			time(time);
			for (int i = 0; i < near.length; i++) {
				double[] e = near[i];
				eye(m, e[0], e[1], e[2], m.add(e[3], e[4], e[5]), (int) e[6]);
				server(s -> nora.look(m.x - .5, m.y + 4.5, m.z - 9));
				for (int k2 = 1; k2 < 3; k2++) glowing("near_" + time + "_" + i + "_" + k2, s -> nora.swing(), k2);
			}
		}
		time(11300);
		// Through the eyes of the one who marks it.
		BlockPos g = ask(s -> top(s.overworld(), at.getX() + 2, at.getZ() + 5));
		server(s -> nora.at(m.x - 14, m.y + 4, m.z + 3, 0));
		stand(g.getX() + .5, g.getY(), g.getZ() + .5, m.add(-1.5, 3.4, -9));
		quiet();
		fov(70);
		glowing("box_mine");
		glow();
		view("box_mine_hud");
		talk(m, dx, dz, plan);
		hole(at, chest, plan);
		server(s -> Crew.remove(s, FolkWork.id("Bruno")));
	}

	private void eye(Vec3 m, double x, double y, double z, Vec3 to, int fov) {
		double low = ask(s -> top(s.overworld(), (int) Math.floor(m.x + x), (int) Math.floor(m.z + z)).getY() + 1.4);
		fov(fov);
		camera(null, new Vec3(m.x + x, Math.max(low, m.y + y), m.z + z), to);
	}

	/** The real talk, with the one at the PC. */
	private void talk(Vec3 m, int dx, int dz, Plan plan) {
		server(s -> {
			ServerPlayer p = me(s);
			FolkWork.rich(s, p.getUUID(), 2350);
			Person old = Crew.person(s, FolkWork.id("Bruno"));
			Crew.save(s, new Person(old.id(), old.name(), old.trade(), 4, 700, old.home(), Map.of(p.getUUID(), new Person.Customer(3, Optional.empty(), 0)), Optional.empty(), 0));
			Worker b = FolkWork.body("Bruno");
			p.teleportTo(s.overworld(), b.getX() - dx * 2.6, b.getY(), b.getZ() - dz * 2.6, java.util.Set.of(), 0, 0, false);
			Talk.open(p, b);
		});
		quiet();
		sleep(2.4);
		menu("talk_start");
		wish(new Talk.Wish(Talk.Kind.GOODS, 5, 3, Pace.NORMAL, -1, -1));
		menu("talk_goods");
		wish(new Talk.Wish(Talk.Kind.DIG, 0, 1, Pace.NORMAL, -1, -1));
		menu("talk_dig");
		for (int i = 1; i <= 5; i++) { click(i == 3 ? "Half!" : "A little less"); sleep(2); menu("talk_haggle_" + i); }
		close();
	}
	private void wish(Talk.Wish w) { t.runOnClient(mc -> call(mc.screen.getClass(), mc.screen, "ask", w)); sleep(2.2); }

	/** Bruno digs, and brings the full sack to the chest. */
	private void hole(BlockPos at, BlockPos chest, Plan plan) {
		Vec3 m = mid(at);
		Box b = plan.corners().orElseThrow();
		Actor nora = who("Nora");
		time(6000);
		server(s -> {
			ServerLevel l = s.overworld();
			Vec3 a = mid(top(l, at.getX() + 7, at.getZ() - 3));
			nora.at(a.x, a.y, a.z, 100).holds(ItemStack.EMPTY);
			mow(l, chest, 5);
			FolkWork.ores(l, b, new java.util.Random(5), 9);
			FolkWork.halfDone(l, "Bruno", b, b.h() - 3, .45, me(s).getUUID(), chest);
		});
		pockets(new ItemStack(Season.PHONE));
		camera(null, m.add(7, 8, 1), m.add(-1, 1, -10));
		until("Bruno digs", 400, s -> { Worker w = FolkWork.body("Bruno"); return w != null && w.act() == Worker.Act.WORK; });
		wait(30);
		server(s -> nora.watch(FolkWork.body("Bruno")));
		fov(55);
		drawn();
		bare("dig_above");
		camera(null, m.add(3, 6.5, 3), m.add(-1.5, 1.5, -11));
		bare("dig_front");
		int n = 0;
		for (int angle : new int[] { 0, 60, 120, 180, 240, 300 }) {
			Vec3 w = ask(s -> FolkWork.body("Bruno").position());
			double free = ask(s -> clear(s.overworld(), w.add(0, 1.2, 0), 3.6, .7, angle));
			if (free < 0) continue;
			orbit(w.add(0, 1.1, 0), angle, 3.6, .7, 55);
			bare("dig_near_" + angle);
			wait(5 + n++ * 3 % 7);
			bare("dig_near_" + angle + "_b");
		}
		server(s -> FolkWork.full(s, "Bruno"));
		until("the sack is full", 60, s -> FolkWork.body("Bruno").loaded());
		Vec3 c = mid(chest);
		fov(50);
		eye(c, 3.6, 1.5, .6, c.add(.5, .9, -.5), 55);
		until("Bruno is nearly there", 400, s -> FolkWork.body("Bruno").position().distanceTo(c) < 3.6);
		photo("sack_walk");
		until("the chest is open", 300, s -> Crew.person(s, FolkWork.id("Bruno")).job().filter(j -> j.pack().isEmpty()).isPresent());
		wait(3);
		photo("sack_chest");
		eye(c, -2.4, 1.6, 2.2, c.add(.7, 1, -.8), 55);
		photo("sack_chest_left");
	}

	private void village() {
		BlockPos bell = new BlockPos(-464, 63, -2928);
		camera(bell.getX(), bell.getY() + 12, bell.getZ() - 1, bell.getX(), bell.getY() + 6, bell.getZ() + 12);
		time(11800);
		Actor nora = who("Nora");
		server(s -> { ServerLevel l = s.overworld(); load(l, bell, 5); BlockPos b = BlockPos.findClosestMatch(bell, 44, 20, q -> l.getBlockState(q).is(net.minecraft.world.level.block.Blocks.BELL)).orElse(bell); note("bell " + b); BlockPos g = top(l, b.getX() + 3, b.getZ() + 3); nora.at(g.getX() + .5, g.getY(), g.getZ() + .5, 0); });
		drawn();
		names(false);
		BlockPos home = new BlockPos(-487, 63, -2942);
		server(s -> {
			for (Person p : Crew.people(s.overworld(), bell, 3)) Crew.remove(s, p.id());
			worker(s, "Tibor", Trade.MINER, 4, home);
			worker(s, "Hilda", Trade.LUMBERJACK, 4, top(s.overworld(), -484, -2936));
			mow(s.overworld(), home.offset(1, 0, 0), 3);
			nora.at(home.getX() + .9, home.getY(), home.getZ() - 1.7, 0).holds(ItemStack.EMPTY);
			nora.p.setItemInHand(InteractionHand.OFF_HAND, FolkWork.stick("Tibor", home.offset(30, 0, 0), home.offset(38, 4, 8), null));
		});
		if (!until("Tibor is there", 200, s -> FolkWork.body("Tibor") != null && FolkWork.body("Hilda") != null)) return;
		wait(10);
		server(s -> { Worker w = FolkWork.body("Tibor"); note("Tibor at " + w.position() + ", Hilda at " + FolkWork.body("Hilda").position()); nora.watch(w); Talk.open(nora.p, w); });
		wait(16);
		time(12500);
		Vec3 h = ask(s -> FolkWork.body("Tibor").position().add(nora.p.position()).scale(.5));
		double[][] eyes = { { 90, 4.6, .1, 50 }, { 80, 3.9, 0, 52 }, { 100, 4.2, .3, 50 }, { 75, 6, .7, 45 } };
		for (int i = 0; i < eyes.length; i++) { double[] e = eyes[i]; orbit(h.add(0, 1.3, 0), e[0], e[1], e[2], (int) e[3]); photo("evening_" + i); }
		burst("evening_deal", s -> nora.swing(), this::photo);
		server(s -> nora.p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY));
	}

	/** -1 when something stands between the camera and them. */
	private static double clear(ServerLevel l, Vec3 p, double far, double up, double angle) { double r = Math.toRadians(angle); return hit(l, p, p.add(Math.sin(r) * far, up, Math.cos(r) * far)) < far * .95 ? -1 : 1; }

	/** Angles from which a point can be seen, those with the widest view behind it first. */
	private static List<Double> clear(ServerLevel l, Vec3 p, double far, double up) {
		Map<Double, Double> all = new HashMap<>();
		for (double a = 0; a < 360; a += 30) {
			double r = Math.toRadians(a);
			Vec3 eye = p.add(Math.sin(r) * far, up, Math.cos(r) * far), behind = p.add(-Math.sin(r) * 40, 2, -Math.cos(r) * 40);
			if (hit(l, p, eye) < far - .1) continue;
			all.put(a, hit(l, p, behind));
		}
		return all.entrySet().stream().sorted(Map.Entry.<Double, Double>comparingByValue().reversed()).map(Map.Entry::getKey).toList();
	}
	private static double hit(ServerLevel l, Vec3 from, Vec3 to) { return l.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty())).getLocation().distanceTo(from); }
}
