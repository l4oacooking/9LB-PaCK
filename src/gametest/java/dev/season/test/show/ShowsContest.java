package dev.season.test.show;

import dev.groovebox.Groovebox;
import dev.groovebox.camera.Camera;
import dev.groovebox.camera.Photo;
import dev.groovebox.camera.PhotoImage;
import dev.groovebox.dance.Move;
import dev.groovebox.voice.MicrophoneItem;
import dev.groovebox.voice.Voices;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.client.phone.PhoneApps;
import dev.season.contests.Backstage;
import dev.season.contests.Contest;
import dev.season.contests.Contests;
import dev.season.contests.Engraving;
import dev.season.contests.Msg;
import dev.season.contests.Script.Beat;
import dev.season.contests.Stages;
import dev.season.contests.TrophyBlockEntity;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

/** An open-air theatre with an awards day and a karaoke contest, and the menus of both. */
final class ShowsContest {
	private final Shows s;
	private ShowsBuild b;
	private BlockPos plate;

	ShowsContest(Shows s) { this.s = s; }

	private void theatre() {
		if (b != null) return;
		BlockPos middle = s.flat(s.land(Biomes.CHERRY_GROVE, Biomes.MEADOW, Biomes.PLAINS), 26);
		s.people();
		s.server(m -> {
			b = new ShowsBuild(m.overworld(), middle, 1);
			grounds();
			house();
			b.join();
			Studio.me(m).getInventory().clearContent();
			plate = stagePlate(m, b.at(0, 2, -6), "Cherry Theatre");
			crowd();
			s.dressed();
			for (Actor a : s.who.values()) { a.p.setInvulnerable(true); Money.earn(m, a.id(), 700 + 330 * Math.floorMod(a.id().hashCode(), 9), Money.Source.BANK, "Sold to the bank"); }
		});
	}
	private BlockPos stagePlate(MinecraftServer m, BlockPos at, String name) {
		var l = m.overworld();
		var state = Contests.STAGE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, b.b("furnace[facing=south]").getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING));
		l.setBlock(at, state, 3);
		Contests.STAGE.setPlacedBy(l, at, state, s.a("Nora").p, new ItemStack(Contests.STAGE));
		String no = Stages.change(l, new Msg.Block(at, Msg.Block.What.NAME, name), Studio.me(m));
		Studio.note("plate " + name + " " + no);
		return at.immutable();
	}

	private void grounds() {
		for (int x = -14; x <= 14; x++) for (int z = -5; z <= 24; z++) if (Math.abs(x) <= 11 && z <= 14 || Math.abs(x) <= 2) b.any(x, -1, z, "stone_bricks", "stone_bricks", "cobblestone", "mossy_stone_bricks", "andesite", "stone_bricks");
		for (int z = 1; z <= 21; z += 5) b.two(12, 0, z, "dark_oak_fence");
		for (int z = 1; z <= 21; z += 5) for (int y = 1; y <= 3; y++) b.two(12, y, z, y == 3 ? "lantern" : "dark_oak_fence");
		for (int i = 0; i < 70; i++) { int x = 13 + b.random.nextInt(12), z = b.random.nextInt(32) - 6; b.set(b.random.nextBoolean() ? x : -x, 0, z, new String[] {"pink_petals[flower_amount=4]", "pink_petals[flower_amount=3]", "short_grass", "allium", "pink_tulip"}[b.random.nextInt(5)]); }
		for (int z = -20; z <= 22; z += 8) for (int k = -1; k <= 1; k += 2) b.feature(k * (17 + b.random.nextInt(4)), z + b.random.nextInt(3), "cherry");
		for (int x = -16; x <= 16; x += 8) b.feature(x, -21 - b.random.nextInt(3), "cherry");
	}

	private void house() {
		// The stage, with lights along its edge.
		b.fill(-11, 0, -14, 11, 0, -4, "stone_bricks");
		b.fill(-11, 1, -14, 11, 1, -4, "spruce_planks");
		b.fill(-11, 0, -3, 11, 0, -3, "dark_oak_planks");
		for (int x = -11; x <= 11; x++) b.set(x, 1, -3, Math.floorMod(x, 3) == 0 ? "ochre_froglight" : "stripped_dark_oak_log[axis=x]");
		b.fill(-1, 1, -11, 1, 1, -3, "red_wool");
		// Walls and a roof.
		b.fill(-11, 2, -14, 11, 12, -14, "dark_oak_planks");
		b.both(11, 2, -13, 11, 12, -5, "dark_oak_planks");
		b.fill(-11, 13, -14, 11, 13, -5, "dark_oak_planks");
		// Curtains with folds, and the screen in a golden frame.
		for (int x = -10; x <= 10; x++) b.fill(x, Math.abs(x) >= 6 ? 2 : 11, x % 2 == 0 ? -12 : -13, x, 12, -13, "red_wool");
		b.fill(-5, 3, -13, 5, 10, -13, "gold_block");
		b.fill(-5, 2, -13, 5, 2, -13, "dark_oak_planks");
		b.fill(-4, 4, -12, 4, 9, -12, "season:contests_screen[facing=south]");
		// The front: white columns, a beam with gold and a curtain that is drawn up.
		for (int y = 0; y <= 12; y++) b.both(10, y, -5, 11, y, -4, y < 2 ? "chiseled_quartz_block" : y == 12 ? "gold_block" : "quartz_pillar[axis=y]");
		b.fill(-12, 13, -6, 12, 13, -3, "smooth_quartz");
		b.fill(-12, 14, -6, 12, 14, -3, "gold_block");
		b.fill(-13, 15, -7, 13, 15, -2, "smooth_quartz_slab");
		for (int x = -9; x <= 9; x++) {
			int deep = (int) Math.round(3 * Math.pow(Math.abs(x) / 9.0, 2)) + (Math.floorMod(x, 3) == 0 ? 0 : 1), z = x % 2 == 0 ? -5 : -4;
			b.fill(x, 12 - deep, z, x, 12, z, "red_wool");
			b.set(x, 11 - deep, z, "yellow_wool");
		}
		for (int y = 2; y <= 10; y++) { int w = y > 7 ? 2 : y > 3 ? 1 : 2; for (int i = 0; i < w; i++) b.two(9 - i, y, (i + y / 3) % 2 == 0 ? -5 : -6, y == 5 ? "yellow_wool" : "red_wool"); }
		for (int x : new int[] {-7, -4, 4, 7}) b.set(x, 12, -8, "lantern[hanging=true]");
		for (int x : new int[] {-8, -5, -2, 2, 5, 8}) for (int z : new int[] {-10, -7, -4}) b.glow(x, z == -4 ? 6 : 5, z, 15);
		for (int x = -1; x <= 1; x += 2) { b.glow(x, 4, -5, 15); b.glow(x, 4, -7, 15); }
		b.glow(-3, 4, -6, 15);
		for (int x = -10; x <= 10; x += 5) for (int z = 0; z <= 15; z += 5) b.glow(x, 4, z, 13);
		// Steps up to it, flowers beside.
		for (int k = -1; k <= 1; k += 2) { b.fill(k * 9, 0, -2, k * 8, 0, -2, "dark_oak_stairs[facing=north]"); b.set(k * 6, 0, -2, "flowering_azalea"); b.set(k * 5, 0, -2, "potted_pink_tulip"); }
		// The table of the jury.
		b.fill(-4, 0, 1, 4, 0, 1, "red_wool");
		b.two(5, 0, 1, "gold_block");
		b.two(5, 1, 1, "lantern");
	}

	private void crowd() {
		String[] hats = {"", "", "", "", "{id:\"minecraft:leather_helmet\",components:{\"minecraft:dyed_color\":16761856}}", "{id:\"minecraft:leather_helmet\",components:{\"minecraft:dyed_color\":3911515}}", "{id:\"minecraft:golden_helmet\"}", "{id:\"minecraft:carved_pumpkin\"}"};
		Move[] all = {Move.HANDS_UP, Move.HANDS_UP, Move.HYPE, Move.HANDS_UP, Move.FRESH};
		for (double z = 6.4; z <= 11; z += 1.8) for (double x = -9.4; x <= 9.4; x += 1.8) {
			if (b.random.nextInt(8) == 0) continue;
			b.fan(x + b.random.nextDouble() * .6 - .3, 0, z + b.random.nextDouble() * .6 - .3, 180 + b.random.nextInt(20) - 10, b.random.nextInt(18), "m" + all[b.random.nextInt(all.length)].ordinal(), hats[b.random.nextInt(hats.length)]);
		}
	}

	private void put(String who, double x, double y, double z, float yaw) { Vec3 v = b.vec(x, y, z); s.a(who).at(v.x, v.y, v.z, b.yaw(yaw)); }
	private void look(String who, double x, double y, double z) { Vec3 v = b.vec(x, y, z); s.a(who).look(v.x, v.y, v.z); }
	private GlobalPos here(BlockPos p) { return GlobalPos.of(Level.OVERWORLD, p); }
	private static Contest contest(MinecraftServer m, int id) { return Backstage.get(m, id); }
	private void said(String what, Msg.Said x) { if (x.bad()) Studio.note(what + ": " + x.text()); }
	private Beat beat(int id) { return s.ask(m -> { Contest c = contest(m, id); return c == null ? Beat.END : c.step().beat(); }); }
	private void next(int id) {
		s.server(m -> { Contest c = contest(m, id); if (c != null) said("next", Backstage.act(m.getPlayerList().getPlayer(c.host()), new Msg.Do(id, c.on() ? Msg.Act.NEXT : Msg.Act.START, c.on() ? Backstage.stamp(c.step()) : 0, ""))); });
		s.wait(4);
	}
	/** Everybody here gives a vote: karaoke 1 to 10 points, awards one of the candidates. */
	private void votes(int id) {
		s.server(m -> {
			Contest c = contest(m, id);
			int n = 0;
			for (Actor a : s.who.values()) { n++; Msg.Said x = Backstage.act(a.p, new Msg.Do(id, Msg.Act.VOTE, c.karaoke() ? 10 - Math.floorMod(a.id().hashCode() + c.step().round() * 5, 4 + c.step().round()) : n % 4 == 0 ? 1 : 0, "")); if (x.bad()) Backstage.act(a.p, new Msg.Do(id, Msg.Act.VOTE, 1, "")); }
		});
	}
	private void until(int id, Beat what, int most) {
		for (int i = 0; i < most; i++) { if (beat(id) == what) return; s.wait(2); }
		Studio.note("never came to " + what + ", is at " + beat(id));
	}
	/** Goes on until this moment of the show, and lets everybody vote on the way. */
	private void on(int id, Beat what, int round) {
		for (int i = 0; i < 60; i++) {
			Beat now = beat(id);
			int r = s.ask(m -> { Contest c = contest(m, id); return c == null ? 99 : c.step().round(); });
			if (now == what && r >= round || now == Beat.END) return;
			if (now == Beat.VOTE) { votes(id); for (int k = 0; k < 320 && beat(id) == Beat.VOTE; k++) s.wait(2); }
			else if (now == Beat.DRUM || now == Beat.OPEN) s.wait(5);
			else next(id);
		}
	}

	/** A real photo of this world as an item, like the polaroid camera makes it. */
	private ItemStack picture(String shot, String caption, String by) {
		try {
			Path from = Path.of(System.getProperty("season.shots"), shot + ".png");
			if (!Files.exists(from)) { Studio.note("no picture " + shot); return ItemStack.EMPTY; }
			BufferedImage i = ImageIO.read(from.toFile());
			int side = Math.min(i.getWidth(), i.getHeight());
			byte[] png = PhotoImage.encode(PhotoImage.shrink(i.getRGB(0, 0, i.getWidth(), i.getHeight(), null, 0, i.getWidth()), i.getWidth(), (i.getWidth() - side) / 2, 0, side));
			String id = "p_" + "%024x".formatted(new java.math.BigInteger(1, (shot + caption).getBytes()).mod(java.math.BigInteger.TWO.pow(96)));
			Path to = Groovebox.library().cover(id);
			Files.createDirectories(to.getParent());
			Files.write(to, png);
			ItemStack out = new ItemStack(Camera.PHOTO);
			out.set(Camera.PHOTO_DATA, new Photo(id, caption, by, System.currentTimeMillis() - 86_400_000L));
			return out;
		} catch (IOException e) { throw new java.io.UncheckedIOException(e); }
	}
	private void hand(MinecraftServer m, String who, int id, int category, ItemStack thing, String about, String text) {
		if (thing != null && thing.isEmpty()) thing = new ItemStack(Items.PAINTING);
		int slot = Msg.HandIn.NONE;
		if (thing != null) { slot = 20; s.a(who).p.getInventory().setItem(20, thing); }
		said(who + " hands in", Backstage.handIn(s.a(who).p, id, category, about == null ? s.a(who).id() : s.a(about).id(), text, slot));
	}

	/** An awards day with three categories. Best building is the last one. */
	private int awards(BlockPos stage, String title, boolean best) {
		ItemStack one = picture("pic-1", "Cherry Theatre", "Finn"), two = picture("pic-2", "My tree house", "Kai"), three = picture("pic-3", "Sunset", "Zed");
		return s.ask(m -> {
			Msg.Said x = Backstage.open(s.a("Nora").p, Contest.Kind.AWARDS, title, here(stage), 0, List.of(new Msg.Wish("Most helpful", Contest.Mode.PERSON), new Msg.Wish("Richest player", Contest.Mode.RICHEST), new Msg.Wish(best ? "Best building" : "Best photo", Contest.Mode.THING)));
			said("awards", x);
			int id = x.open();
			hand(m, "Rex", id, 1, null, "Ivy", "Gave me armour after the lava");
			hand(m, "Zed", id, 1, null, "Luna", "Built the bridge for everybody");
			hand(m, "Kai", id, 1, null, "Ivy", "Always has bread");
			hand(m, "Finn", id, 3, one, null, "Cherry Theatre");
			hand(m, "Kai", id, 3, two, null, "View from the hill");
			hand(m, "Zed", id, 3, three, null, "Stage at sunset");
			return id;
		});
	}
	private int karaoke(BlockPos stage, String title, long fee, String... singers) {
		String[] songs = {"Creeper Love", "Minecart to Nowhere", "Diamonds at Midnight", "Lost in the Nether", "Rainy Village"};
		return s.ask(m -> {
			Msg.Said x = Backstage.open(s.a("Nora").p, Contest.Kind.KARAOKE, title, here(stage), fee, List.of());
			said("karaoke", x);
			int n = 0;
			for (String who : singers) said(who + " signs up", Backstage.act(s.a(who).p, new Msg.Do(x.open(), Msg.Act.SIGN_UP, 0, songs[n++ % songs.length])));
			return x.open();
		});
	}
	private String name(UUID id) { return s.who.values().stream().filter(a -> a.id().equals(id)).findFirst().map(a -> a.profile.name()).orElse(null); }

	/** The jury at its table, the host beside the stage, the others in front of the crowd. */
	private void places(String star) {
		s.server(m -> {
			String[] jury = {"Zed", "Finn", "Kai"};
			int k = 0, side = 0;
			for (Actor a : s.who.values()) {
				String n = a.profile.name();
				if (n.equals(star)) continue;
				if (n.equals("Nora")) { put(n, -3.6, 2, -6.6, 300); look(n, 0, 3.4, -6); a.holds(Items.PAPER); }
				else if (k < 3 && List.of(jury).contains(n)) { put(n, -2.6 + 2.6 * k++, 0, 2.4, 180); look(n, 0, 3.5, -6); a.holds(ItemStack.EMPTY); }
				else { put(n, side % 2 == 0 ? 6.8 : -6.8, 0, 2.6 + side * .3, 180); look(n, 0, 3.5, -6); a.holds(ItemStack.EMPTY); side++; }
			}
		});
	}
	private void sings(String who) {
		s.server(m -> {
			put(who, 0, 2.0625, -5.8, 0);
			look(who, 1.5, 2.8, 4);
			s.a(who).holds(MicrophoneItem.MICROPHONE);
			long[] n = {0};
			// As if they were singing: Groovebox then lifts the microphone.
			s.a(who).each = a -> { if (n[0]++ % 10 == 0) ServerPlayNetworking.send(Studio.me(m), new Voices.Voice(a.p.getId(), new Voices.Sung(a.p.blockPosition(), false, n[0] * 2400, 0, new byte[0]))); };
		});
	}
	private void quiet() { for (Actor a : s.who.values()) a.each = null; }

	void show() {
		theatre();
		// The sun goes down behind the theatre.
		s.cmd("time set 12300");
		s.cam(b, 0, 3, 17, 0, 7, -10);
		s.fov(50);
		s.wait(30);
		s.drawn();
		s.photo("pic-1");
		s.cam(b, -17, 13, 20, 0, 5, -8);
		s.photo("pic-2");
		s.cam(b, 10, 2.2, 5, 0, 7, -10);
		s.photo("pic-3");

		// Karaoke
		int id = karaoke(plate, "Voices of the Valley", 50, "Luna", "Rex", "Ivy");
		places(null);
		on(id, Beat.SING, 0);
		String first = name(s.ask(m -> contest(m, id).singers().getFirst().who()));
		places(first);
		sings(first);
		s.cam(b, 0, 2.7, 14.4, 0, 6.6, -8);
		s.wait(12);
		s.photo("sing-wide");
		s.cam(b, 0, 2.7, 12, 0, 6, -10);
		s.fov(36);
		s.wait(4);
		s.photo("sing-zoom");
		s.cam(b, .5, 3, -1.9, .1, 4.1, -7);
		s.fov(52);
		s.wait(4);
		s.photo("sing-front");
		s.cam(b, 1.9, 3.1, -1.6, .2, 4.2, -7);
		s.fov(52);
		s.wait(8);
		s.photo("sing-close");
		s.cam(b, -1.9, 2.9, -2, .1, 4.1, -7);
		s.wait(4);
		s.photo("sing-close-2");
		s.cam(b, -1.4, 2.6, 5.6, .1, 3.6, -6);
		s.fov(45);
		s.wait(4);
		s.photo("sing-jury");
		s.cam(b, 1.4, 4, -8.6, -.6, 3, 3);
		s.fov(58);
		s.dance();
		s.wait(20);
		for (int i = 1; i <= 4; i++) { s.photo("sing-back-" + i); s.wait(1); }
		s.rest();
		next(id);
		s.server(m -> { for (Actor a : s.who.values()) if (!a.profile.name().equals(first) && !a.profile.name().equals("Nora")) a.holds(dev.season.Season.PHONE); });
		s.cam(b, .4, 5.7, 1.6, 0, 5.5, -11);
		s.fov(50);
		s.wait(30);
		s.photo("karaoke-vote");
		s.cam(b, .9, 2.6, -1.2, -.2, 1.35, 2.8);
		s.fov(52);
		s.wait(5);
		s.photo("jury-faces");
		votes(id);
		until(id, Beat.SCORE, 400);
		s.wait(20);
		s.cam(b, .4, 5.7, 1.6, 0, 5.5, -11);
		s.fov(50);
		s.wait(3);
		s.photo("karaoke-score");
		quiet();
		on(id, Beat.TABLE, 1);
		s.wait(10);
		s.photo("karaoke-table");
		on(id, Beat.DRUM, 0);
		until(id, Beat.WINNER, 200);
		String best = name(s.ask(m -> contest(m, id).wins().getFirst().who().getFirst()));
		s.server(m -> { put(best, 0, 2.0625, -5.8, 0); look(best, -1.5, 3.3, 0); trophy(best, Contests.MICROPHONE.asItem()); });
		places(best);
		party("karaoke-winner", best);
		winner("karaoke-winner-close");
		hero("karaoke-hero", best);
		over(id);

		// Awards
		int gold = awards(plate, "Golden Night", true);
		on(gold, Beat.CANDIDATE, 0);
		places(null);
		s.cam(b, .4, 5.7, 1.6, 0, 5.5, -11);
		s.fov(50);
		on(gold, Beat.WINNER, 1);
		s.wait(12);
		s.photo("awards-richest");
		on(gold, Beat.CANDIDATE, 2);
		s.wait(30);
		s.photo("awards-photo");
		on(gold, Beat.VOTE, 2);
		s.wait(12);
		s.photo("awards-vote");
		on(gold, Beat.WINNER, 2);
		String star = name(s.ask(m -> contest(m, gold).wins().getLast().who().getFirst()));
		s.server(m -> { put(star, 0, 2.0625, -5.8, 0); look(star, -1.5, 3.3, 0); trophy(star, Contests.CUP.asItem()); });
		places(star);
		party("awards-winner", star);
		winner("awards-winner-close");
		hero("awards-hero", star);
		cups();
		over(gold);
	}
	private void winner(String name) {
		s.cam(b, -1.5, 3, -2.2, .25, 4, -7);
		s.fov(52);
		s.server(m -> Net.send(Studio.me(m), new Msg.Party(plate)));
		for (int i = 1; i <= 3; i++) { s.wait(16); s.photo(name + "-" + i); }
	}
	/** The winner turns to the screen, and behind them everybody cheers. */
	private void hero(String name, String star) {
		int n = 0;
		for (Actor a : s.who.values()) if (!a.profile.name().equals(star) && !a.profile.name().equals("Nora")) s.moves.put(a, n++ % 3 == 1 ? Move.HYPE : Move.HANDS_UP);
		s.server(m -> { put(star, 0, 2.0625, -5.8, 180); look(star, -.9, 3.3, -9.2); look("Nora", 0, 3.4, -6); });
		double[][] cams = {{-1.1, 3, -9.3, .5, 3.9, 2, 60}, {-1.3, 2.7, -8.6, .3, 4.3, 0, 60}, {1.5, 3.3, -9.6, -.4, 3.7, 2, 55}};
		for (int c = 0; c < cams.length; c++) {
			double[] v = cams[c];
			s.cam(b, v[0], v[1], v[2], v[3], v[4], v[5]);
			s.fov((int) v[6]);
			s.wait(4);
			s.dance();
			s.server(m -> { look(star, v[0], v[1] + .2, v[2]); Net.send(Studio.me(m), new Msg.Party(plate)); });
			s.wait(24);
			for (int i = 1; i <= 4; i++) { s.wait(9); s.photo(name + "-" + (c + 1) + "-" + i); }
		}
		s.still();
		s.rest();
	}
	/** Everybody jumps, and the fireworks that everybody in the hall sees. */
	private void party(String name, String star) {
		int n = 0;
		for (Actor a : s.who.values()) if (!a.profile.name().equals(star)) s.moves.put(a, n++ % 3 == 1 ? Move.HYPE : Move.HANDS_UP);
		s.cam(b, 0, 2.6, 14.6, 0, 7.4, -7);
		s.fov(55);
		s.wait(10);
		s.dance();
		s.wait(10);
		s.server(m -> Net.send(Studio.me(m), new Msg.Party(plate)));
		for (int i = 1; i <= 9; i++) { s.wait(7); s.photo(name + "-" + i); }
		s.cam(b, -4.6, 2.5, 4.6, .3, 4.9, -8);
		s.fov(55);
		s.server(m -> Net.send(Studio.me(m), new Msg.Party(plate)));
		s.wait(20);
		for (int i = 1; i <= 5; i++) { s.wait(10); s.photo(name + "-side-" + i); }
		s.still();
		s.rest();
	}
	/** The trophy that the contest has given them, from the bag into the hand. */
	private void trophy(String who, Item what) {
		var bag = s.a(who).p.getInventory();
		for (int i = 0; i < bag.getContainerSize(); i++) if (bag.getItem(i).is(what)) { ItemStack k = bag.getItem(i).copy(); bag.setItem(i, ItemStack.EMPTY); s.a(who).holds(k); return; }
		Studio.note(who + " has no trophy");
	}
	private void over(int id) {
		for (int i = 0; i < 20 && s.ask(m -> contest(m, id) != null); i++) { if (beat(id) != Beat.END) next(id); else s.wait(80); }
		s.server(m -> m.overworld().getEntities(net.minecraft.world.entity.EntityType.ITEM, e -> true).forEach(net.minecraft.world.entity.Entity::discard));
	}

	private void cups() {
		s.server(m -> {
			var l = m.overworld();
			for (int k = -1; k <= 1; k += 2) {
				BlockPos at = b.at(-7 + k, 3, -9);
				b.set(-7 + k, 2, -9, "smooth_quartz");
				var state = (k < 0 ? Contests.CUP : Contests.MICROPHONE).defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, b.b("furnace[facing=south]").getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING));
				ItemStack item = new ItemStack(k < 0 ? Contests.CUP : Contests.MICROPHONE);
				item.set(Contests.ENGRAVING, k < 0 ? new Engraving("Best building", "Finn", "Golden Night", 9) : new Engraving("Best singer", "Luna", "Voices of the Valley", 9));
				l.setBlock(at, state, 3);
				state.getBlock().setPlacedBy(l, at, state, s.a("Finn").p, item);
			}
		});
		s.server(m -> { b.glow(-7, 4, -8, 15); b.glow(-8, 4, -8, 15); b.glow(-6, 4, -8, 15); });
		s.cam(b, -6.6, 4, -6.4, -7, 3.35, -9);
		s.fov(42);
		s.wait(6);
		s.photo("cups");
		s.cam(b, -7.6, 3.7, -7.2, -8, 3.4, -9);
		s.wait(3);
		s.photo("cup");
	}

	void apps() {
		theatre();
		s.cmd("time set 12200");
		s.server(m -> Studio.me(m).getInventory().clearContent());
		BlockPos[] more = s.ask(m -> new BlockPos[] {stagePlate(m, b.at(18, 0, 14), "Harbour Stage"), stagePlate(m, b.at(-18, 0, 14), "Old Mine Club"), stagePlate(m, b.at(18, 0, 22), "Town Square")});
		places(null);
		int day = awards(more[0], "Golden Night 2", false);
		int sing = karaoke(more[1], "Miners Got Talent", 75, "Luna", "Rex", "Ivy", "Kai");
		// The one at the PC takes part as well.
		s.stand(b.vec(0, 5.6, 1), b.vec(0, 5.3, -12), true);
		s.fov(70);
		s.server(m -> { Money.earn(m, Studio.me(m).getUUID(), 1_850, Money.Source.BANK, "Sold to the bank"); });
		int live = awards(plate, "Friday Awards", true);
		on(live, Beat.CANDIDATE, 0);
		s.wait(20);
		app(() -> PhoneApps.get("contests").open().get(), "app-contests");
		app(() -> Shows.screen("contests.ContestPage", day), "app-awards");
		app(() -> Shows.screen("contests.ContestPage", sing), "app-karaoke");
		app(() -> Shows.screen("contests.HandInScreen", day, 3), "app-handin");
		on(live, Beat.VOTE, 0);
		s.server(m -> Studio.me(m).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.season.Season.PHONE)));
		s.wait(10);
		app(() -> Shows.screen("contests.VoteScreen", live, (Object) null), "app-vote");
		s.server(m -> Backstage.act(Studio.me(m), new Msg.Do(live, Msg.Act.VOTE, 0, "")));
		votes(live);
		app(() -> { form("Night of the Stars"); return Shows.screen("contests.ContestsScreen", 1); }, "app-new");
		app(() -> Shows.screen("contests.ContestsScreen", 2), "app-winners");
		// A karaoke vote on the large stage: the panel is small, the show stays in view.
		s.server(m -> said("off", Backstage.act(s.a("Nora").p, new Msg.Do(live, Msg.Act.CALL_OFF))));
		s.wait(10);
		int k = karaoke(plate, "Voices of the Valley", 50, "Luna", "Rex");
		on(k, Beat.SING, 0);
		String first = name(s.ask(m -> contest(m, k).singers().getFirst().who()));
		places(first);
		sings(first);
		s.stand(b.vec(0, 5.6, 1), b.vec(0, 5.3, -12), true);
		s.wait(6);
		next(k);
		s.wait(12);
		app(() -> Shows.screen("contests.VoteScreen", k, (Object) null), "app-points");
		quiet();
	}
	private void form(String title) {
		try { Class<?> c = Class.forName("dev.season.client.contests.ContestsScreen"); Shows.field(c, null, "title", title); Shows.field(c, null, "stage", here(plate)); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); }
	}
	private void app(Supplier<Screen> what, String name) { s.hush(); s.open(what); s.wait(12); s.hush(); s.menu(name); s.close(); }
}
