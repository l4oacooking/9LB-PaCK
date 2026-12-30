package dev.season.test.arena;

import dev.season.Season;
import dev.season.arena.Arena;
import dev.season.arena.Game;
import dev.season.arena.Games;
import dev.season.arena.Mirror;
import dev.season.arena.Talk;
import dev.season.arena.Wings;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Manhunt and last one alive happen in the world everybody plays in, and afterwards nothing of it has happened (the user, 2026-12-27: "without anything affected"). So these tests compare everything and not only what somebody thought of.
 * {@link Friend#tick} looks at the whole player file of everybody in every test.
 */
public class HereTest {
	private static final Duel HERE = new Duel("test_here", Game.Field.HERE);

	private static final Duel FIGHT = new Duel("test_fight", Game.Field.HERE) { @Override public boolean noFlying() { return true; } };

	public HereTest() {
		Worlds.init();
		Script.init();
		for (Duel d : List.of(HERE, FIGHT)) if (Games.get(d.id()) == null) Games.add(d);
	}

	private static House house(GameTestHelper t) { return new House(t.getLevel(), t.absolutePos(BlockPos.ZERO)); }

	/** One of everything stands at home; in the copy the same stands at the same place with the same in it. */
	@GameTest(maxTicks = Script.LONG) public void everythingIsThereAtTheSamePlace(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaSame", 2.5, -2.5), ben = s.friend("BenSame", 5.5, -2.5);
		House h = house(t);
		int[] n = new int[2];
		// The land Anna has seen before it starts.
		Set<ChunkPos> has = new HashSet<>();
		s.sees().joins(anna, ben).run(() -> {
			anna.listens = true;
			h.stays();
			Map<BlockPos, Block> all = h.shelves(House.kinds());
			n[0] = all.size();
			n[1] = h.creatures(anna.p).size();
			s.check(n[0] < 8 * 8 * 7, "too many kinds of blocks for this place: " + n[0]);
			Season.LOG.info("One of everything: {} kinds of blocks and {} creatures and things", n[0], n[1]);
		}).idle(20).run(() -> { anna.p.setYRot(77); anna.p.setXRot(-12); s.equal(Arena.start(anna.p, "test_here", true, 0), "", "the answer to the start"); }).until("just before", 60_000, () -> {
			if (phaseIs()) return true;
			for (var c : anna.got(ClientboundForgetLevelChunkPacket.class)) has.remove(c.pos());
			for (var c : anna.got(ClientboundLevelChunkWithLightPacket.class)) has.add(new ChunkPos(c.getX(), c.getZ()));
			anna.sent.clear();
			return false;
		}).startsHere(anna, ben).run(() -> {
			ServerLevel in = Arena.running().level();
			s.check(in != h.home, "another world");
			for (Friend f : List.of(anna, ben)) s.equal(f.p.position(), f.at, "where " + f.profile.name() + " stands");
			s.check(anna.p.getYRot() == 77 && anna.p.getXRot() == -12, "looks the same way: " + anna.p.getYRot() + ", " + anna.p.getXRot());
			List<String> other = House.changes(h.blocks(h.home), h.blocks(in));
			s.check(other.isEmpty(), other.size() + " blocks are different: " + String.join("\n", other.stream().limit(12).toList()));
			List<String> alive = House.changes(h.around(h.home), h.around(in));
			s.check(alive.isEmpty(), alive.size() + " creatures are different: " + String.join("\n", alive.stream().limit(12).toList()));
			s.check(h.around(in).size() >= n[1], "all are there: " + h.around(in).size());
		}).idle(10).run(() -> {
			s.equal(anna.got(ClientboundRespawnPacket.class).size(), 0, "loading screens");
			long pieces = anna.got(ClientboundLevelChunkWithLightPacket.class).stream().filter(c -> has.contains(new ChunkPos(c.getX(), c.getZ()))).count();
			Season.LOG.info("Sent again at the change-over: {} of {} pieces of land, {} taken away", pieces, has.size(), anna.got(ClientboundForgetLevelChunkPacket.class).size());
			s.check(has.size() > 20 && pieces <= 12, has.size() + " pieces of land were there, pieces of land that had to be sent again: " + pieces);
			anna.sent.clear();
			// For a moment nobody can hurt somebody who changes the world.
		}).idle(2).run(() -> s.check(Script.kills(anna.p, ben.p), "Ben is hit")).ends().run(() -> {
			s.equal(anna.got(ClientboundRespawnPacket.class).size(), 0, "loading screens on the way back");
			s.equal(anna.back + "/" + ben.back, "1/1", "came back");
		}).go();
	}

	private static boolean phaseIs() { return Script.phaseIs(dev.season.arena.Tournament.Phase.PLAY); }

	private enum Ending { WON, LEFT, CLOSED, CRASH }

	@GameTest(maxTicks = Script.LONG) public void nothingOfItReachesTheRealWorld(GameTestHelper t) { wreck(t, Ending.WON, "Won"); }
	@GameTest(maxTicks = Script.LONG) public void nothingOfItIsLeftForWhoeverLosesTheConnection(GameTestHelper t) { wreck(t, Ending.LEFT, "Gone"); }
	@GameTest(maxTicks = Script.LONG) public void nothingOfItIsLeftWhenTheServerCloses(GameTestHelper t) { wreck(t, Ending.CLOSED, "Shut"); }
	@GameTest(maxTicks = Script.LONG) public void nothingOfItIsLeftAfterACrash(GameTestHelper t) { wreck(t, Ending.CRASH, "Bang"); }

	/**
	 * What people really do: they empty every chest they find, also those of others and their own ender chest, put their own things in, die with it, blow up the house with TNT, burn the rest and flood it.
	 * Afterwards every block, every chest, every creature, everybody's pockets and ender chests are as they were, and so is what is saved on the disk.
	 */
	private void wreck(GameTestHelper t, Ending ending, String name) {
		Script s = new Script(t);
		Friend anna = s.friend("Anna" + name, 2.5, 3.5), ben = s.friend("Ben" + name, 5.5, 3.5), cleo = s.friend("Cleo" + name, 3.5, -2.5);
		List<Friend> all = List.of(anna, ben, cleo);
		House h = house(t);
		ServerLevel home = h.home;
		Map<BlockPos, String> blocks = new LinkedHashMap<>();
		Map<String, String> alive = new LinkedHashMap<>();
		Map<String, String> disk = new LinkedHashMap<>();
		Map<Path, byte[]> files = new LinkedHashMap<>();
		Map<Friend, CompoundTag> had = new LinkedHashMap<>();
		// Another thread makes it, and the ticks of a test go by much faster than usual.
		List<java.util.concurrent.CompletableFuture<?>> light = new ArrayList<>();
		Runnable same = () -> {
			List<String> wrong = House.changes(blocks, h.blocks(home));
			s.check(wrong.isEmpty(), wrong.size() + " blocks of the real house are not the same: " + String.join("\n", wrong.stream().limit(6).toList()));
			wrong = House.changes(alive, h.around(home));
			s.check(wrong.isEmpty(), wrong.size() + " real creatures are not the same: " + String.join("\n", wrong.stream().limit(6).toList()));
		};
		s.sees().joins(anna, ben, cleo).run(() -> {
			h.stays();
			h.build(anna.p);
			s.equal(h.creatures(anna.p).size(), 17, "creatures and things in the house");
			for (Friend f : all) {
				f.p.getInventory().setItem(4, new ItemStack(Items.IRON_AXE));
				f.p.getInventory().setItem(9, new ItemStack(Items.LAPIS_LAZULI, 33));
				f.p.getInventory().setItem(10, House.box(home));
				f.p.getEnderChestInventory().setItem(3, new ItemStack(Items.NETHERITE_SCRAP, 11));
				f.p.getEnderChestInventory().setItem(8, House.box(home));
				f.p.getInventory().setSelectedSlot(0);
				f.p.giveExperienceLevels(12);
			}
		}).idle(120).run(() -> ChunkPos.rangeClosed(new ChunkPos(h.at(-1, 0, -1)), new ChunkPos(h.at(8, 0, 8))).forEach(c -> light.add(((net.minecraft.server.level.ThreadedLevelLightEngine) home.getChunkSource().getLightEngine()).waitForPendingTasks(c.x, c.z)))).until("the light is ready", 60_000, () -> { if (light.stream().allMatch(java.util.concurrent.CompletableFuture::isDone)) return true; pause(); return false; }).idle(5).run(() -> {
			// What other tests have left lying around is not ours and goes away by itself.
			home.getEntitiesOfClass(ItemEntity.class, new AABB(h.corner).inflate(30), i -> !i.hasPickUpDelay()).forEach(Entity::discard);
			blocks.putAll(h.blocks(home));
			alive.putAll(h.around(home));
			disk.putAll(saved(h));
			s.check(!disk.isEmpty(), "the house is on the disk");
		}).playHere("test_here", anna, ben, cleo).run(() -> { for (Friend f : all) had.put(f, f.home); }).idle(3).run(() -> {
			ServerLevel in = anna.p.level();
			// Everything out of the chests, some of it with one hand, and what is in a box as well.
			for (BlockPos p : List.of(House.CHEST, House.LEFT, House.BARREL, House.BOX, House.DRAWER)) {
				if (!(in.getBlockEntity(h.at(p)) instanceof Container c)) { s.check(p == House.DRAWER, "no chest at " + p); continue; }
				String what = in.getBlockState(h.at(p)).getBlock().getName().getString();
				s.check(!c.isEmpty(), what + " is full in the copy");
				House.clicks(anna.p, h.at(p));
				AbstractContainerMenu menu = anna.p.containerMenu;
				s.check(menu != anna.p.inventoryMenu, what + " opens");
				int before = anna.count(Items.EMERALD);
				if (p == House.LEFT) s.equal(menu.slots.size(), 54 + 36, "places in the double chest");
				anna.p.getInventory().clearContent();
				for (int i = 0; i < menu.slots.size() - 36; i++) menu.quickMoveStack(anna.p, i);
				s.check(anna.count(Items.EMERALD) > 0 || anna.count(Items.DIAMOND_SWORD) > 0, "Anna has something out of " + what + ", before " + before);
				if (p != House.BOX) { anna.p.getInventory().setItem(30, new ItemStack(Items.DIRT, 5)); menu.quickMoveStack(anna.p, menu.slots.size() - 36 + 21); }
				anna.p.closeContainer();
			}
			// A box out of the chest goes on the floor and is emptied.
			House.clicks(ben.p, h.at(House.CHEST));
			ben.p.closeContainer();
			// The ender chest is the own one, and only a copy of it.
			House.clicks(ben.p, h.at(House.ENDER));
			s.check(ben.p.containerMenu != ben.p.inventoryMenu, "the ender chest opens");
			s.equal(ben.p.containerMenu.getSlot(3).getItem().getCount(), 11, "scrap in the ender chest");
			ben.p.containerMenu.quickMoveStack(ben.p, 3);
			ben.p.containerMenu.quickMoveStack(ben.p, 8);
			ben.p.containerMenu.quickMoveStack(ben.p, 27);
			ben.p.closeContainer();
			s.equal(ben.count(Items.NETHERITE_SCRAP), 11, "scrap Ben has taken out");
			s.check(ben.p.getEnderChestInventory().getItem(3).isEmpty(), "and the place is empty");
			s.check(anna.p.getEnderChestInventory().getItem(3).getCount() == 11, "Anna's is not touched");
			for (Friend f : all) f.p.connection.teleport(f.at.x, f.at.y, f.at.z, 0, 0);
		}).idle(3).run(() -> {
			ServerLevel in = anna.p.level();
			same.run();
			// The animals and the villager.
			for (Entity e : in.getEntities((Entity) null, new AABB(h.corner).expandTowards(8, 6, 8), e -> e instanceof LivingEntity && !(e instanceof net.minecraft.world.entity.player.Player))) e.kill(in);
			// The trap at home is there in the copy as well, and another one is put down and lit.
			anna.p.connection.teleport(h.at(House.TNT).getX() + 1.5, h.at(House.TNT).getY(), h.at(House.TNT).getZ() + 0.5, 0, 0);
			House.holds(anna.p, new ItemStack(Items.TNT, 3));
			BlockPos more = h.at(House.TNT).above();
			House.clicks(anna.p, h.at(House.TNT), 1.2);
			s.check(in.getBlockState(more).is(Blocks.TNT), "TNT stands in the house, not " + in.getBlockState(more));
			House.holds(anna.p, new ItemStack(Items.FLINT_AND_STEEL));
			House.clicks(anna.p, more, 1.2);
			s.check(!in.getEntities(EntityType.TNT, e -> true).isEmpty(), "and burns");
			for (Friend f : all) f.p.connection.teleport(f.at.x, f.at.y + 40, f.at.z, 0, 0);
		}).until("the TNT has gone off", 400, () -> !anna.p.level().getBlockState(h.at(House.TNT)).is(Blocks.TNT) && anna.p.level().getEntities(EntityType.TNT, e -> true).isEmpty()).run(() -> {
			ServerLevel in = anna.p.level();
			same.run();
			in.explode(anna.p, h.at(6, 2, 2).getX(), h.at(6, 2, 2).getY(), h.at(6, 2, 2).getZ(), 9, true, Level.ExplosionInteraction.TNT);
			for (BlockPos p : BlockPos.betweenClosed(h.at(0, 1, 0), h.at(7, 1, 7))) if (in.getBlockState(p).isAir()) in.setBlockAndUpdate(p, (p.getX() % 2 == 0 ? Blocks.FIRE : Blocks.LAVA).defaultBlockState());
			in.setBlockAndUpdate(h.at(3, 5, 3), Blocks.WATER.defaultBlockState());
			int gone = House.changes(blocks, h.blocks(in)).size();
			Season.LOG.info("{} of {} blocks of the house are gone in the copy", gone, blocks.size());
			s.check(gone > 150, "the house is a ruin: " + gone);
			// Cleo dies with everything they carry.
			Script.kills(anna.p, cleo.p);
			s.check(cleo.p.isSpectator(), "Cleo is out");
			s.check(held(in) > 0, "the places where people come back are held in the copy, so the count works");
		}).idle(60).run(() -> {
			same.run();
			switch (ending) {
				case WON -> Script.kills(anna.p, ben.p);
				case LEFT -> { ben.loses(); cleo.loses(); }
				case CLOSED -> { Arena.stop(s.server); s.check(Arena.running() == null && !Arena.isInside(anna.p), "everybody is home"); }
				case CRASH -> {
					// Ben sits in a boat with a chest full of things, and Minecraft writes that into the player's file.
					var boat = EntityType.OAK_CHEST_BOAT.create(in(ben), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
					boat.setPos(ben.p.position());
					in(ben).addFreshEntity(boat);
					((Container) boat).setItem(0, new ItemStack(Items.DRAGON_EGG));
					s.check(ben.p.startRiding(boat, true, true), "Ben sits in a boat");
					// What is on the disk when somebody pulls the plug: the files of the players say that they are inside, and beside them lies what they really have.
					s.server.getPlayerList().saveAll();
					Path world = s.server.getWorldPath(LevelResource.ROOT);
					try (var kept = Files.list(world.resolve("season_arena"))) { kept.filter(Files::isRegularFile).forEach(p -> files.put(p, read(p))); } catch (IOException e) { throw new UncheckedIOException(e); }
					for (Friend f : all) { Path p = s.server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(f.id() + ".dat"); files.put(p, read(p)); }
					for (Friend f : all) f.loses();
				}
			}
		}).ends();
		if (ending == Ending.LEFT) s.comesAgain(ben).comesAgain(cleo);
		if (ending == Ending.CRASH) s.run(() -> {
			files.forEach((p, b) -> { try { Files.write(p, b); } catch (IOException e) { throw new UncheckedIOException(e); } });
			Arena.open(s.server);
			for (Friend f : all) s.check(Arena.vault().holds(f.id()), "the things of " + f.profile.name() + " are found again");
			// Anna's file says that they stand in the copy, and they press "Join" in the last moment before it goes.
			s.check(s.server.getLevel(Mirror.key()) != null, "the copy is still there");
			anna.knocks(s.server);
		}).until("the copy goes", 60_000, () -> { if (s.server.getLevel(Mirror.key()) == null) return true; pause(); return false; }).comesAgain(anna).comesAgain(ben).comesAgain(cleo);
		s.idle(2).run(() -> {
			s.check(home.getEntities(EntityType.OAK_CHEST_BOAT, b -> ((Container) b).getItem(0).is(Items.DRAGON_EGG)).isEmpty(), "the boat from inside is not in the real world");
			for (Friend f : all) {
				s.check(!f.p.isPassenger(), f.profile.name() + " sits on nothing from inside");
				s.check(f.p.level() == home && f.p.position().distanceTo(f.at) < 0.01, f.profile.name() + " is where they were, not at " + f.p.position() + " in " + f.p.level().dimension().identifier());
				List<String> wrong = Friend.differences(had.get(f), f.everything());
				s.check(wrong.isEmpty(), f.profile.name() + " did not get everything back: " + String.join("; ", wrong));
				s.equal(f.count(Items.EMERALD) + f.count(Items.DIRT) + f.count(Items.NETHERITE_SCRAP), 0, "things from inside in the pockets of " + f.profile.name());
			}
			same.run();
			List<String> wrong = House.changes(disk, saved(h));
			s.check(wrong.isEmpty(), wrong.size() + " saved pieces of the real world are not the same: " + String.join("\n", wrong.stream().map(HereTest::difference).toList()));
		}).until("the copy is gone", 60_000, () -> { if (s.server.getLevel(Mirror.key()) == null) return true; pause(); return false; }).idle(40).run(same).run(() -> s.equal(held(home), 0, "pieces of the real land that a match still holds")).go();
	}
	/** Land that is never let go would fill the memory match by match. */
	private static int held(ServerLevel level) {
		int[] n = { 0 };
		level.getDataStorage().computeIfAbsent(net.minecraft.world.level.TicketStorage.TYPE).removeTicketIf((ticket, at) -> {
			if (Season.id("arena").equals(net.minecraft.core.registries.BuiltInRegistries.TICKET_TYPE.getKey(ticket.getType()))) n[0]++;
			return false;
		}, null);
		return n[0];
	}
	private static ServerLevel in(Friend f) { return f.p.level(); }
	private static void pause() { try { Thread.sleep(5); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
	private static byte[] read(Path p) { try { return Files.readAllBytes(p); } catch (IOException e) { throw new UncheckedIOException(e); } }

	/** Only the first place where two long texts are not the same. */
	private static String difference(String w) {
		int a = w.indexOf(" was "), b = w.indexOf(" and is ");
		String was = w.substring(a + 5, b), is = w.substring(b + 8);
		int i = 0;
		while (i < Math.min(was.length(), is.length()) && was.charAt(i) == is.charAt(i)) i++;
		return w.substring(0, a) + " after " + i + " letters: " + was.substring(Math.max(0, i - 40), Math.min(was.length(), i + 120)) + " / " + is.substring(Math.max(0, i - 40), Math.min(is.length(), i + 120));
	}

	/** What is on the disk of the land the house stands on: blocks, chests and creatures. */
	private static Map<String, String> saved(House h) {
		Arena.saveNow(h.home.getServer());
		Map<String, String> all = new LinkedHashMap<>();
		Path folder = h.home.getServer().getWorldPath(LevelResource.ROOT);
		AABB mine = new AABB(h.corner).expandTowards(8, 14, 8).inflate(2);
		ChunkPos.rangeClosed(new ChunkPos(h.at(-1, 0, -1)), new ChunkPos(h.at(8, 0, 8))).forEach(c -> {
			for (String kind : List.of("region", "entities")) try (RegionFile file = new RegionFile(new RegionStorageInfo("test", h.home.dimension(), kind), folder.resolve(kind).resolve("r." + c.getRegionX() + "." + c.getRegionZ() + ".mca"), folder.resolve(kind), true); DataInputStream in = file.getChunkDataInputStream(c)) {
				if (in == null) continue;
				CompoundTag tag = NbtIo.read(in);
				for (String k : List.of("LastUpdate", "InhabitedTime", "Heightmaps", "block_ticks", "fluid_ticks", "PostProcessing", "isLightOn")) tag.remove(k);
				// Minecraft has creatures that count something every tick. The next test has a house in the same piece of land.
				if (kind.equals("entities")) all.put(kind + c, String.valueOf(tag.getListOrEmpty("Entities").stream().map(e -> (CompoundTag) e).filter(e -> mine.contains(new Vec3(e.getListOrEmpty("Pos").getDoubleOr(0, 0), e.getListOrEmpty("Pos").getDoubleOr(1, 0), e.getListOrEmpty("Pos").getDoubleOr(2, 0)))).map(e -> e.getStringOr("id", "?")).sorted().toList()));
				else {
					// Piece by piece, so that a message can say what it is.
					for (var e : tag.getListOrEmpty("sections")) if (e instanceof CompoundTag part) for (String k : part.keySet()) all.put(kind + c + " height " + part.getIntOr("Y", 0) * 16 + " " + k, String.valueOf(part.get(k)));
					tag.remove("sections");
					// A vault writes down when it looks for players the next time, and a DJ booth what time it is.
					for (String k : tag.keySet()) all.put(kind + c + " " + k, String.valueOf(tag.get(k)).replaceAll("state_updating_resumes_at:[0-9]+L|\\bnow:[0-9]+L", ""));
				}
			} catch (IOException e) { throw new UncheckedIOException(e); }
		});
		return all;
	}

	// ---- what everybody hears and where they come from

	private static <T> List<T> told(Friend f, Class<T> kind) { return f.got(ClientboundCustomPayloadPacket.class).stream().map(ClientboundCustomPayloadPacket::payload).filter(kind::isInstance).map(kind::cast).toList(); }
	private static List<String> titles(Friend f) { return told(f, Talk.Title.class).stream().map(Talk.Title::title).toList(); }

	/** From the Nether, from the End and from far away; and nobody and nothing leaves through a portal. */
	@GameTest(maxTicks = Script.LONG) public void fromEveryWorldToTheSpawnPoint(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaWorlds", 2.5, 2.5), ben = s.friend("BenNether", 5.5, 2.5), cleo = s.friend("CleoEnd", 2.5, 5.5);
		ServerLevel nether = t.getLevel().getServer().getLevel(Level.NETHER), end = t.getLevel().getServer().getLevel(Level.END);
		Vec3 inNether = new Vec3(8000.5, 90, -4000.5), inEnd = new Vec3(-3000.5, 100, 2000.5);
		House h = house(t);
		s.sees().joins(anna, ben, cleo).run(() -> {
			h.stays();
			for (Friend f : List.of(ben, cleo)) {
				Vec3 to = f == ben ? inNether : inEnd;
				ServerLevel level = f == ben ? nether : end;
				BlockPos under = BlockPos.containing(to).below();
				for (BlockPos p : BlockPos.betweenClosed(under.offset(-1, 0, -1), under.offset(1, 3, 1))) level.setBlockAndUpdate(p, (p.getY() == under.getY() ? Blocks.OBSIDIAN : Blocks.AIR).defaultBlockState());
				f.p.teleport(new TeleportTransition(level, to, Vec3.ZERO, 45, 5, TeleportTransition.DO_NOTHING));
				f.listens = true;
			}
		}).idle(5).run(() -> { for (Friend f : List.of(ben, cleo)) s.check(f.p.position().equals(f == ben ? inNether : inEnd), f.profile.name() + " is at " + f.p.position()); }).playHere("test_here", anna, ben, cleo).run(() -> {
			Vec3 spawn = Vec3.atBottomCenterOf(s.server.getRespawnData().pos());
			for (Friend f : List.of(ben, cleo)) {
				ServerLevel in = f.p.level();
				double far = Math.hypot(f.p.getX() - spawn.x, f.p.getZ() - spawn.z);
				s.check(far <= 62, f.profile.name() + " is near the spawn point: " + far);
				BlockPos feet = f.p.blockPosition();
				s.check(in.getBlockState(feet).isAir() && in.getBlockState(feet.above()).isAir() && in.getBlockState(feet.below()).isSolid(), f.profile.name() + " stands on the ground");
				s.check(told(f, Talk.Call.class).stream().anyMatch(c -> c.note().contains("near the spawn point")), f.profile.name() + " was told so before");
			}
			ServerLevel in = anna.p.level();
			for (int i = 0; i < 3; i++) {
				BlockPos p = h.at(1 + i * 2, 1, 6);
				in.setBlock(p, List.of(Blocks.NETHER_PORTAL, Blocks.END_PORTAL, Blocks.END_GATEWAY).get(i).defaultBlockState(), 2 | 16);
				ItemEntity item = new ItemEntity(in, p.getX() + .5, p.getY() + .2, p.getZ() + .5, new ItemStack(Items.DRAGON_EGG));
				item.setDeltaMovement(Vec3.ZERO);
				in.addFreshEntity(item);
				Entity cow = EntityType.COW.create(in, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
				cow.setPos(Vec3.atBottomCenterOf(p));
				cow.setCustomName(net.minecraft.network.chat.Component.literal("Portal cow"));
				((net.minecraft.world.entity.Mob) cow).setNoAi(true);
				in.addFreshEntity(cow);
			}
			anna.p.connection.teleport(h.at(1, 1, 6).getX() + .5, h.at(1, 1, 6).getY(), h.at(1, 1, 6).getZ() + .5, 0, 0);
		}).idle(200).run(() -> {
			s.check(Mirror.is(anna.p.level()), "Anna is still there, in a portal");
			for (ServerLevel l : s.server.getAllLevels()) if (!Mirror.is(l)) for (Entity e : l.getAllEntities()) s.check(!(e instanceof ItemEntity i && i.getItem().is(Items.DRAGON_EGG)) && !e.getName().getString().equals("Portal cow"), e + " came out in " + l.dimension().identifier());
			Script.kills(anna.p, ben.p);
			Script.kills(anna.p, cleo.p);
		}).ends().run(() -> {
			s.check(ben.p.level() == nether && ben.p.position().equals(inNether), "Ben is back in the Nether: " + ben.p.position());
			s.check(cleo.p.level() == end && cleo.p.position().equals(inEnd), "Cleo is back in the End: " + cleo.p.position());
			s.equal(anna.back + "/" + ben.back + "/" + cleo.back, "1/1/1", "came back");
		}).go();
	}

	/** Nobody flies in a game in which people fight, and nobody falls to death because of that. */
	@GameTest(maxTicks = Script.LONG, skyAccess = true) public void nobodyFliesInside(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaGlides", 2.5, 2.5), ben = s.friend("BenGhast", 5.5, 2.5), cleo = s.friend("CleoWalks", 2.5, 5.5), dora = s.friend("DoraHome", 5.5, 5.5);
		House h = house(t);
		ItemStack[] wings = new ItemStack[1];
		List<Entity> ghast = new ArrayList<>();
		s.sees().joins(anna, ben, cleo, dora).run(() -> {
			h.stays();
			for (Friend f : List.of(anna, ben, cleo, dora)) f.listens = true;
			wings[0] = new ItemStack(Items.ELYTRA);
			wings[0].setDamageValue(200);
			for (Friend f : List.of(anna, cleo, dora)) f.p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, wings[0].copy());
			s.equal(Arena.start(anna.p, FIGHT.id(), true, 0), "", "the answer to the start");
			Arena.press(dora.p, Talk.Click.NOT_NOW, dora.id());
		}).idle(2).run(() -> {
			s.check(told(anna, Talk.Call.class).getLast().note().contains(Wings.CHESTPLATE), "Anna is told about the elytra");
			s.check(!told(ben, Talk.Call.class).getLast().note().contains(Wings.CHESTPLATE), "Ben wears none and hears nothing about it");
		}).until("nearly there", 7000, () -> Arena.bar() == null || Arena.bar().getProgress() < .01F).run(() -> {
			s.check(Arena.running() == null, "still at home");
			for (Friend f : List.of(anna, dora)) { f.p.connection.teleport(f.at.x, f.at.y + 40, f.at.z, 0, 0); f.p.setOnGround(false); s.check(f.p.tryToStartFallFlying(), f.profile.name() + " glides at home"); }
			Entity g = EntityType.HAPPY_GHAST.create(h.home, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
			g.setPos(ben.at.x, ben.at.y + 20, ben.at.z);
			((net.minecraft.world.entity.Mob) g).setNoAi(true);
			((net.minecraft.world.entity.Mob) g).setItemSlot(net.minecraft.world.entity.EquipmentSlot.BODY, new ItemStack(Items.WHITE_HARNESS));
			h.home.addFreshEntity(g);
			ghast.add(g);
			s.check(ben.p.startRiding(g, true, true), "Ben sits on a happy ghast");
			anna.same = ben.same = false;
		}).startsHere(anna, ben, cleo).run(() -> {
			for (Friend f : List.of(anna, ben)) {
				s.check(!f.p.isFallFlying() && !f.p.isPassenger(), f.profile.name() + " does not fly any more");
				s.check(f.p.position().distanceTo(f.at) < (f == ben ? 5 : 1), f.profile.name() + " stands on the ground: " + f.p.position() + ", not " + f.at);
			}
		}).idle(5).run(() -> {
			s.check(told(anna, Talk.Wings.class).getLast().clipped(), "Anna's own game knows it");
			s.check(told(dora, Talk.Wings.class).stream().noneMatch(Talk.Wings::clipped), "Dora's knows nothing of it");
			s.check(ItemStack.matches(anna.p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST), wings[0]) || anna.p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.ELYTRA), "Anna still wears it");
			for (Friend f : List.of(anna, cleo)) { f.p.connection.teleport(f.at.x, f.at.y + 30, f.at.z, 0, 0); f.p.setOnGround(false); s.check(!f.p.tryToStartFallFlying() && !f.p.isFallFlying(), f.profile.name() + "'s elytra does not open"); }
			Entity g = anna.p.level().getEntities(EntityType.HAPPY_GHAST, e -> true).getFirst();
			s.check(net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(cleo.p, cleo.p.level(), net.minecraft.world.InteractionHand.MAIN_HAND, g, null) == net.minecraft.world.InteractionResult.FAIL, "nobody gets onto a happy ghast");
			// At home everything is as always.
			s.check(dora.p.level() == h.home && dora.p.isFallFlying(), "Dora still glides at home");
			s.check(net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(dora.p, h.home, net.minecraft.world.InteractionHand.MAIN_HAND, ghast.getFirst(), null) == net.minecraft.world.InteractionResult.PASS, "and could ride");
			for (Friend f : List.of(anna, cleo)) f.p.connection.teleport(f.at.x, f.at.y, f.at.z, 0, 0);
			Script.kills(anna.p, ben.p);
			Script.kills(anna.p, cleo.p);
		}).ends().idle(2).run(() -> {
			s.check(!told(anna, Talk.Wings.class).getLast().clipped(), "Anna's own game knows that it is over");
			s.check(anna.p.level() == h.home && anna.p.position().distanceTo(anna.at) < 1, "Anna is on the ground below where they were: " + anna.p.position());
			s.equal(anna.count(Items.ELYTRA), 1, "elytra of Anna");
			int worn = anna.p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getDamageValue();
			// The seconds in the air at home count.
			s.check(worn >= 200 && worn < 210, "as damaged as before: " + worn);
			s.check(ben.p.level() == h.home && ben.p.onGround() | ben.p.position().y - ben.at.y < 1, "Ben is on the ground: " + ben.p.position());
			s.check(ghast.getFirst().isAlive(), "the happy ghast is still there");
			anna.p.connection.teleport(anna.at.x, anna.at.y + 30, anna.at.z, 0, 0);
			anna.p.setOnGround(false);
			s.check(anna.p.tryToStartFallFlying(), "and can glide again");
		}).go();
	}

	/** Everybody hears that a manhunt comes, one hears that it is about them, and nobody learns who that is before it starts. */
	@GameTest(maxTicks = Script.LONG) public void theHuntedOneIsToldFiveMinutesBefore(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaHunt", 2.5, 2.5), ben = s.friend("BenHunt", 5.5, 2.5), cleo = s.friend("CleoHunt", 2.5, 5.5), dora = s.friend("DoraHunt", 5.5, 5.5);
		List<Friend> all = List.of(anna, ben, cleo, dora);
		String told = "You are being hunted in 5 minutes. Run!", other = "Manhunt in 5 minutes";
		Friend[] runner = new Friend[3];
		Vec3[] ran = new Vec3[1];
		House h = house(t);
		java.util.function.IntConsumer drawn = n -> {
			List<Friend> who = all.stream().filter(f -> f.p != null && titles(f).contains(told)).toList();
			s.equal(who.size(), 1, "how many are told that they are hunted, time " + n);
			runner[n] = who.getFirst();
			s.check(told(runner[n], Talk.Call.class).getLast().drawn(), "the clock says so, too");
			for (Friend f : all) if (f != runner[n] && f.p != null) s.check(!told(f, Talk.Call.class).getLast().drawn(), "the others are not hunted");
		};
		s.sees().joins(anna, ben, cleo, dora).gets(anna, 1000).run(() -> {
			h.stays();
			for (Friend f : all) f.listens = true;
			s.equal(Arena.start(anna.p, "manhunt", true, 0), "", "the answer to the start");
		}).idle(2).run(() -> {
			drawn.accept(0);
			for (Friend f : all) if (f != runner[0]) s.check(titles(f).contains(other), f.profile.name() + " hears that it comes");
		}).idle(400).run(() -> {
			// The one they would hunt does not want to: somebody else, who has five minutes as well.
			for (Friend f : all) f.sent.clear();
			Arena.press(runner[0].p, Talk.Click.NOT_NOW, runner[0].id());
		}).idle(2).run(() -> {
			drawn.accept(1);
			s.check(runner[1] != runner[0], "somebody else");
			s.check(told(runner[1], Talk.Call.class).getLast().left() > 5900, "five minutes again: " + told(runner[1], Talk.Call.class).getLast().left());
			Arena.press(runner[0].p, Talk.Click.JOIN, runner[0].id());
		}).idle(300).run(() -> {
			for (Friend f : all) f.sent.clear();
			// Now the connection breaks.
			runner[1].loses();
		}).idle(2).run(() -> drawn.accept(2)).until("the one who was gone is back", 4000, () -> runner[1].joins(s.server)).run(() -> { runner[1].listens = true; }).idle(3).run(() -> {
			s.check(titles(runner[1]).stream().anyMatch(x -> x.equals(other) || x.startsWith("Manhunt in ")), "whoever comes later hears it as well: " + titles(runner[1]));
			// The runner runs, and cannot glide away.
			Friend r = runner[2];
			r.p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
			r.p.setOnGround(false);
			s.check(!r.p.tryToStartFallFlying(), "no gliding for the hunted one");
			ran[0] = r.at.add(-70, 0, 9);
			r.p.connection.teleport(ran[0].x, ran[0].y, ran[0].z, 0, 0);
			r.same = false;
			for (Friend f : all) f.sent.clear();
		}).until("the last moment", 7000, () -> Arena.bar() == null || Arena.bar().getProgress() < .002F).run(() -> {
			String name = runner[2].profile.name();
			for (Friend f : all) if (f != runner[2]) {
				List<String> texts = new ArrayList<>();
				for (var kind : List.of(Talk.Title.class, Talk.Call.class, Talk.Point.class, Talk.Board.class, dev.season.api.Notify.Notices.class)) // Who has paid for it is no secret, and may be hunted as well.
					for (Object o : told(f, kind)) texts.add(o.toString().replace("starter=" + anna.profile.name(), ""));
				s.check(texts.stream().noneMatch(x -> x.contains(name)), f.profile.name() + " can read who it is: " + texts);
				s.check(f.got(net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket.class).isEmpty(), "no names in the list change their colour");
			}
			s.check(!runner[2].p.isCurrentlyGlowing(), "the hunted one does not glow");
			s.check(!phaseIs(), "it has not started");
		}).startsHere(anna, ben, cleo, dora).idle(21).run(() -> {
			Friend r = runner[2];
			s.check(r.p.position().distanceTo(ran[0]) < .01, "the runner starts where they have run to: " + r.p.position());
			for (Friend f : all) if (f != r) {
				s.check(f.p.position().distanceTo(f.at) < .01, f.profile.name() + " starts where they are");
				s.check(told(f, Talk.Point.class).stream().anyMatch(p -> p.on() && p.at().distanceTo(ran[0]) < 2 && p.label().equals(r.profile.name())), "the needle of " + f.profile.name());
			}
			Friend hunter = all.stream().filter(f -> f != r).findFirst().orElseThrow();
			hunter.p.connection.teleport(ran[0].x + 1, ran[0].y, ran[0].z, 0, 0);
			s.check(Script.kills(r.p, hunter.p), "the runner may hit back");
			s.check(hunter.p.isAlive() && !hunter.p.isSpectator() && hunter.p.position().distanceTo(hunter.at) < .01, "the hunter waits where they started");
			s.check(!Script.kills(hunter.p, r.p) && r.p.isAlive(), "and cannot hurt anybody while they wait");
			hunter.sent.clear();
		}).idle(16 * 20).run(() -> {
			Friend r = runner[2];
			Friend hunter = all.stream().filter(f -> f != r).findFirst().orElseThrow();
			s.check(titles(hunter).contains(""), "the hunter hears that it goes on");
			r.p.setHealth(20);
			r.p.connection.teleport(ran[0].x - 310, ran[0].y, ran[0].z, 0, 0);
		}).idle(60).run(() -> {
			Friend r = runner[2];
			s.check(r.p.getHealth() < 20 || r.p.position().distanceTo(ran[0]) <= 301, "the runner cannot go further than the wall: " + r.p.getHealth() + " hearts at " + r.p.position().distanceTo(ran[0]));
			r.p.connection.teleport(ran[0].x, ran[0].y, ran[0].z, 0, 0);
			for (Friend f : all) if (f != r) s.equal(f.p.getHealth(), f.p.getMaxHealth(), "the wall is only for the runner, health of " + f.profile.name());
		}).idle(2).run(() -> {
			Friend r = runner[2];
			Friend hunter = all.stream().filter(f -> f != r).findFirst().orElseThrow();
			s.check(Script.kills(hunter.p, r.p), "now they are caught");
		}).ends().run(() -> {
			Friend r = runner[2];
			s.check(r.p.level() == h.home && r.p.position().distanceTo(r.at) < .01, "the runner is back where they were told: " + r.p.position() + ", not " + r.at);
			s.equal(r.count(Items.ELYTRA), 1, "elytra of the runner");
			for (Friend f : all) s.equal(f.back, 1, "times " + f.profile.name() + " came back");
		}).go();
	}

	// ---- our own things, and one match after the other

	/** Shops, museum, ticket gates, signs, record players: they stand there as well, but whatever somebody does to them in the copy has no effect outside. */
	@GameTest(maxTicks = Script.LONG) public void ourOwnThingsAreOnlyThereToLookAt(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaOwns", -2.5, 2.5), ben = s.friend("BenBuys", -2.5, 5.5);
		House h = house(t);
		Map<BlockPos, Block> ours = new LinkedHashMap<>();
		Map<String, String> stores = new LinkedHashMap<>();
		Map<BlockPos, String> blocks = new LinkedHashMap<>();
		Map<String, String> alive = new LinkedHashMap<>();
		BlockPos[] at = new BlockPos[2];
		s.sees().joins(anna, ben).gets(ben, 1000).gets(anna, 500).run(() -> {
			h.stays();
			ours.putAll(h.put(House.kinds().stream().filter(b -> List.of(Season.ID, "groovebox").contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getNamespace())).toList(), anna.p));
			s.check(ours.size() <= 16 * 6, "room for all: " + ours.size());
			ours.forEach((p, b) -> { String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath(); if (id.equals("market_display")) at[0] = p; if (at[1] == null && h.home.getBlockEntity(p) != null && h.home.getBlockEntity(p).getClass().getSimpleName().equals("StandEntity")) at[1] = p; });
			s.check(at[0] != null && at[1] != null, "a shop and a place in the museum: " + ours.values());
			// A shop with something in it, and something in the museum.
			House.licence(anna.p);
			anna.p.getInventory().setItem(9, new ItemStack(Items.BREAD, 64));
			House.clicks(anna.p, at[0]);
			anna.p.containerMenu.quickMoveStack(anna.p, 27);
			Object why = House.call("market.Stalls", null, "price", anna.p, 16, 50L);
			s.check(why == null, "the price: " + why);
			anna.p.closeContainer();
			s.equal(House.call("market.StallEntity", h.home.getBlockEntity(at[0]), "count"), 64, "bread in the shop");
			why = House.call("museum.Halls", null, "put", anna.p, h.home.getBlockEntity(at[1]), new ItemStack(Items.TOTEM_OF_UNDYING));
			s.check(!((ItemStack) House.call("museum.StandEntity", h.home.getBlockEntity(at[1]), "item")).isEmpty(), "in the museum: " + why);
			for (Friend f : List.of(anna, ben)) { f.p.connection.teleport(f.at.x, f.at.y, f.at.z, 0, 0); f.p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY); }
		}).idle(60).run(() -> { h.home.getEntitiesOfClass(ItemEntity.class, new AABB(h.corner).inflate(20)).forEach(Entity::discard); blocks.putAll(h.blocks(h.home)); alive.putAll(h.around(h.home)); }).playHere("test_here", anna, ben).idle(3).run(() -> {
			ServerLevel in = anna.p.level();
			List<String> other = House.changes(h.blocks(h.home), h.blocks(in));
			s.check(other.isEmpty(), other.size() + " blocks of ours look different: " + String.join("\n", other.stream().limit(12).toList()));
			s.check(!((ItemStack) House.call("market.StallEntity", in.getBlockEntity(at[0]), "kind")).isEmpty(), "the shop shows its bread");
			s.check(!((ItemStack) House.call("museum.StandEntity", in.getBlockEntity(at[1]), "item")).isEmpty(), "and the museum what is in it");
		}).idle(25).run(() -> {
			// From here on nothing may happen in the real world. What the five minutes before did to it is real, also what is only written down every second.
			// A money cart that happens to be on its way in the real world goes on there, with or without a match.
			House.call("events.Director", null, "force", s.server, "stop");
			stores.putAll(stores(s.server));
			ServerLevel in = anna.p.level();
			s.check(House.call("market.Stalls", null, "buy", ben.p, at[0], House.call("market.StallEntity", in.getBlockEntity(at[0]), "revision"), 1) != null, "nobody buys anything");
			House.call("museum.Halls", null, "take", anna.p, at[1]);
			s.equal(anna.count(Items.TOTEM_OF_UNDYING) + ben.count(Items.BREAD), 0, "things out of the shop and the museum");
			ours.forEach((p, b) -> {
				for (Friend f : List.of(anna, ben)) for (ItemStack hand : List.of(ItemStack.EMPTY, new ItemStack(Items.BREAD, 9), new ItemStack(b))) {
					if (in.getBlockState(p).getBlock() != b) continue;
					House.holds(f.p, hand.copy());
					House.clicks(f.p, p);
					if (f.p.containerMenu != f.p.inventoryMenu) { for (int i = 0; i < f.p.containerMenu.slots.size(); i++) if (f.p.containerMenu.getSlot(i).container != f.p.getInventory()) f.p.containerMenu.quickMoveStack(f.p, i); f.p.closeContainer(); }
				}
			});
			Season.LOG.info("{} blocks of ours were clicked", ours.size());
		}).idle(30).run(() -> {
			ServerLevel in = anna.p.level();
			List<String> stays = new ArrayList<>();
			ours.forEach((p, b) -> {
				if (in.getBlockState(p).getBlock() != b) return;
				House.holds(ben.p, new ItemStack(Items.NETHERITE_PICKAXE));
				ben.p.connection.teleport(p.getX() + .5, p.getY() + 1, p.getZ() + .5, 0, 0);
				if (b.defaultBlockState().getDestroyProgress(ben.p, in, p) > 0 || in.getBlockState(p).getDestroyProgress(ben.p, in, p) > 0) { ben.p.gameMode.destroyBlock(p); if (in.getBlockState(p).getBlock() == b) stays.add(b.toString()); } else stays.add(b + " (cannot be mined)");
			});
			Season.LOG.info("Not broken in the copy: {}", stays);
			s.check(stays.stream().noneMatch(x -> x.contains("display") || x.contains("stall") || x.contains("gate")), "nothing is protected in the copy: " + stays);
			in.explode(anna.p, h.at(4, 4, 4).getX(), h.at(4, 4, 4).getY(), h.at(4, 4, 4).getZ(), 9, true, Level.ExplosionInteraction.TNT);
		}).idle(30).run(() -> {
			List<String> wrong = House.changes(stores, stores(s.server));
			s.check(wrong.isEmpty(), wrong.size() + " lists of the real world have changed during the match: " + String.join("\n", wrong));
			anna.p.setHealth(20);
			Script.kills(anna.p, ben.p);
		}).ends().idle(45).run(() -> {
			List<String> wrong = House.changes(blocks, h.blocks(h.home));
			s.check(wrong.isEmpty(), wrong.size() + " real blocks are not the same: " + String.join("\n", wrong.stream().limit(6).toList()));
			wrong = House.changes(alive, h.around(h.home));
			s.check(wrong.isEmpty(), wrong.size() + " real things are not the same: " + String.join("\n", wrong.stream().limit(6).toList()));
			// Anna has won, and that is in the paper and on the account.
			Map<String, String> after = stores(s.server);
			for (String known : List.of("season_money.dat", "season_news.dat", "season_notices.dat", "season_events_draft.dat", "season_jobs_boards.dat")) { stores.remove(known); after.remove(known); }
			// And the time counts again that they play at home.
			for (var m : List.of(stores, after)) m.computeIfPresent("season_market_licences.dat", (k, v) -> v.replaceAll("played:\\{[^}]*\\}", ""));
			for (var m : List.of(stores, after)) m.computeIfPresent("season_missions.dat", (k, v) -> v.replaceAll("left:[0-9]+L", ""));
			wrong = House.changes(stores, after);
			s.check(wrong.isEmpty(), wrong.size() + " lists of the real world are not the same: " + String.join("\n", wrong.stream().map(w -> w.substring(0, Math.min(900, w.length()))).toList()));
			// And the real ones still work, for whoever stands in front of one.
			ben.p.connection.teleport(at[0].getX() + .5, at[0].getY() + 1, at[0].getZ() + .5, 0, 0);
			Object why = House.call("market.Stalls", null, "buy", ben.p, at[0], House.call("market.StallEntity", h.home.getBlockEntity(at[0]), "revision"), 1);
			s.check(why == null && ben.count(Items.BREAD) == 16, "Ben buys at home: " + why);
		}).go();
	}
	/** Everything that Season keeps with the world, except what tournaments write about themselves and what only tells the time. */
	private static Map<String, String> stores(net.minecraft.server.MinecraftServer server) {
		Arena.saveNow(server);
		Map<String, String> all = new LinkedHashMap<>();
		try (var files = Files.list(server.getWorldPath(LevelResource.ROOT).resolve("data"))) {
			for (Path p : files.filter(f -> f.getFileName().toString().startsWith("season_") && Files.isRegularFile(f)).sorted().toList()) {
				String name = p.getFileName().toString();
				if (name.startsWith("season_arena") || name.contains("clock") || name.equals("season_bank_seen.dat")) continue;
				all.put(name, House.sorted(NbtIo.readCompressed(p, net.minecraft.nbt.NbtAccounter.unlimitedHeap())));
			}
		} catch (IOException e) { throw new UncheckedIOException(e); }
		return all;
	}

	/** The second one starts with the world as it is then, and not with the ruins of the first. */
	@GameTest(maxTicks = Script.LONG) public void theSecondMatchStartsClean(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaTwice", -2.5, 2.5), ben = s.friend("BenTwice", -2.5, 5.5);
		House h = house(t);
		Runnable alike = () -> {
			ServerLevel in = anna.p.level();
			s.check(in != h.home, "in the copy");
			List<String> wrong = House.changes(h.blocks(h.home), h.blocks(in));
			s.check(wrong.isEmpty(), wrong.size() + " blocks are different: " + String.join("\n", wrong.stream().limit(6).toList()));
			wrong = House.changes(h.around(h.home), h.around(in));
			s.check(wrong.isEmpty(), wrong.size() + " creatures are different: " + String.join("\n", wrong.stream().limit(6).toList()));
		};
		s.sees().joins(anna, ben).run(() -> { h.stays(); h.build(anna.p); h.creatures(anna.p); }).idle(20).playHere("test_here", anna, ben).run(alike).idle(2).run(() -> {
			anna.p.level().explode(null, h.at(4, 2, 4).getX(), h.at(4, 2, 4).getY(), h.at(4, 2, 4).getZ(), 12, true, Level.ExplosionInteraction.TNT);
			s.check(Script.kills(anna.p, ben.p), "Ben is hit");
		}).ends().run(() -> {
			// In between somebody builds, and takes something out of a chest.
			h.home.setBlockAndUpdate(h.at(4, 3, 4), Blocks.DIAMOND_BLOCK.defaultBlockState());
			((Container) h.home.getBlockEntity(h.at(House.BARREL))).setItem(4, new ItemStack(Items.NETHER_STAR));
		}).playHere("test_here", anna, ben).run(alike).run(() -> s.check(anna.p.level().getBlockState(h.at(4, 3, 4)).is(Blocks.DIAMOND_BLOCK), "what was built in between is there")).idle(2).run(() -> s.check(Script.kills(anna.p, ben.p), "Ben is hit")).ends()
			.run(() -> s.equal(anna.back + "/" + ben.back, "2/2", "came back")).go();
	}
}
