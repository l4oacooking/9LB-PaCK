package dev.season.test.arena;

import static dev.season.test.arena.Script.kills;
import static dev.season.test.arena.Script.phaseIs;

import dev.season.Season;
import dev.season.api.Away;
import dev.season.arena.Arena;
import dev.season.arena.Game;
import dev.season.arena.Games;
import dev.season.arena.Talk;
import dev.season.arena.Tournament.Phase;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Tournaments with players on a real server. The most important thing is checked in every single test by {@link Friend#tick}: in the tick in which somebody comes home, their whole player file is the same as in the tick before they went in.
 */
public class ArenaTest {
	private static final Duel VOID = new Duel("test_void", Game.Field.VOID), COPY = new Duel("test_copy", Game.Field.SPAWN_COPY), PAID = new Duel("test_paid", Game.Field.VOID), QUIT = new Duel("test_quit", Game.Field.VOID), SLOW = new Duel("test_slow", Game.Field.VOID);

	public ArenaTest() {
		Worlds.init();
		Script.init();
		for (Duel d : List.of(VOID, COPY, PAID, QUIT, SLOW)) if (Games.get(d.id()) == null) Games.add(d);
	}

	/** A bit of everything one can have, so that something is missing if any of it is forgotten. */
	private static void fill(ServerPlayer p) {
		var enchantments = p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
		sword.set(DataComponents.CUSTOM_NAME, Component.literal("Grandpa's sword"));
		sword.set(DataComponents.DAMAGE, 77);
		sword.enchant(enchantments.getOrThrow(Enchantments.SHARPNESS), 5);
		ItemStack box = new ItemStack(Items.RED_SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.NETHERITE_INGOT, 9), sword.copy())));
		p.getInventory().setItem(3, sword);
		p.getInventory().setItem(20, box);
		p.getInventory().setItem(35, new ItemStack(Items.ENDER_PEARL, 13));
		p.getInventory().setSelectedSlot(3);
		p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
		p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
		p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
		p.getEnderChestInventory().setItem(5, new ItemStack(Items.NETHERITE_BLOCK, 3));
		p.giveExperienceLevels(23);
		p.giveExperiencePoints(7);
		p.setHealth(11);
		p.getFoodData().setFoodLevel(15);
		p.getFoodData().setSaturation(2.5F);
		p.addEffect(new MobEffectInstance(MobEffects.HASTE, 50_000, 1));
		p.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(p.level().dimension(), p.blockPosition(), 90, 0), true), false);
	}

	private static boolean empty(ServerPlayer p) {
		for (ItemStack s : p.getInventory()) if (!s.isEmpty()) return false;
		return p.getEnderChestInventory().isEmpty();
	}
	private static int lying(ServerLevel level, Friend f) { return level.getEntitiesOfClass(ItemEntity.class, new AABB(f.at, f.at).inflate(5)).size(); }

	// ---- what people have

	@GameTest(maxTicks = Script.LONG) public void insideWithEmptyHands(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaEmpty", 2.5, 2.5), ben = s.friend("BenEmpty", 5.5, 5.5);
		s.joins(anna, ben).run(() -> { fill(anna.p); fill(ben.p); }).idle(5).play("test_void", false, 0, anna, ben).run(() -> {
			for (ServerPlayer p : List.of(anna.p, ben.p)) {
				s.check(Arena.isInside(p), "in the world for tournaments");
				s.check(Away.is(p), "counts as away");
				s.check(empty(p), "empty hands");
				s.equal(p.experienceLevel, 0, "level inside");
				s.check(p.getActiveEffects().isEmpty(), "no effects");
				s.equal(p.getHealth(), p.getMaxHealth(), "health inside");
				s.check(p.getRespawnConfig() == null, "no bed inside");
				s.equal(p.gameMode(), GameType.SURVIVAL, "game mode inside");
			}
			s.check(!kills(ben.p, anna.p), "nobody gets hurt during the countdown");
		}).starts().run(() -> { kills(anna.p, ben.p); s.check(ben.p.isSpectator(), "whoever dies is out"); }).ends().run(() -> {
			for (Friend f : List.of(anna, ben)) { s.equal(f.in + "/" + f.back, "1/1", "went in and came back"); s.check(!Away.is(f.p) && !Arena.isInside(f.p), "at home"); }
			s.equal(anna.p.getInventory().getItem(3).getHoverName().getString(), "Grandpa's sword", "the sword");
		}).go();
	}

	@GameTest(maxTicks = Script.LONG) public void insideWithCopies(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaCopies", 2.5, 2.5), ben = s.friend("BenCopies", 5.5, 5.5);
		s.joins(anna, ben).run(() -> { fill(anna.p); fill(ben.p); }).idle(5).play("test_void", true, 0, anna, ben).run(() -> {
			s.equal(anna.p.getInventory().getItem(3).getHoverName().getString(), "Grandpa's sword", "the copy of the sword");
			s.check(anna.p.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.TOTEM_OF_UNDYING), "what they held");
			s.check(anna.p.getEnderChestInventory().isEmpty(), "the ender chest stays at home");
			// Whatever they do with it in here must not matter.
			anna.p.getInventory().clearContent();
			anna.p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_BLOCK, 64));
			anna.p.getEnderChestInventory().setItem(0, new ItemStack(Items.DIAMOND_BLOCK, 64));
			anna.p.giveExperienceLevels(100);
		}).starts().run(() -> {
			ben.p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
			kills(anna.p, ben.p);
		}).ends().run(() -> {
			s.equal(anna.count(Items.DIAMOND_BLOCK), 0, "diamond blocks from inside");
			s.equal(ben.count(Items.TOTEM_OF_UNDYING), 1, "the real totem");
		}).go();
	}

	/** Hearts, speed, size: what a round has done to them stays inside, what they had stays theirs, and what they wear counts at once in both worlds. */
	@GameTest(maxTicks = Script.LONG) public void strengthFromInsideStaysInside(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaStrong", 2.5, 2.5), ben = s.friend("BenStrong", 5.5, 5.5);
		Identifier home = Season.id("test_home"), inside = Season.id("test_inside");
		s.joins(anna, ben).run(() -> {
			fill(anna.p);
			anna.p.getAttribute(Attributes.MAX_HEALTH).addPermanentModifier(new AttributeModifier(home, 4, AttributeModifier.Operation.ADD_VALUE));
		}).idle(5).play("test_void", true, 0, anna, ben).run(() -> {
			s.equal(anna.p.getMaxHealth(), 20F, "hearts inside, the same for everybody");
			s.equal(anna.p.getArmorValue(), 2, "armour inside");
			anna.p.getAttribute(Attributes.SCALE).setBaseValue(2);
			anna.p.getAttribute(Attributes.MOVEMENT_SPEED).addPermanentModifier(new AttributeModifier(inside, 1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			anna.p.getAttribute(Attributes.ATTACK_DAMAGE).addTransientModifier(new AttributeModifier(inside, 50, AttributeModifier.Operation.ADD_VALUE));
		}).starts().run(() -> kills(anna.p, ben.p)).ends().run(() -> {
			s.equal(anna.p.getMaxHealth(), 24F, "hearts at home");
			s.equal(anna.p.getHealth(), 11F, "health at home");
			s.equal(anna.p.getArmorValue(), 2, "armour at home");
			s.equal(anna.p.getAttributeBaseValue(Attributes.SCALE), 1.0, "size at home");
			for (var a : List.of(Attributes.MOVEMENT_SPEED, Attributes.ATTACK_DAMAGE)) s.check(!anna.p.getAttribute(a).hasModifier(inside), "nothing from inside is left on " + a.getRegisteredName());
		}).go();
	}

	/** On the mouse, in the crafting slots and in the air: neither lost nor doubled. */
	@GameTest(maxTicks = Script.LONG) public void whatIsOnlyHalfWithThem(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaHalf", 2.5, 2.5), ben = s.friend("BenHalf", 5.5, 5.5);
		boolean[] built = { false };
		s.joins(anna, ben).run(() -> { anna.same = false; SLOW.ready = () -> built[0]; s.equal(Arena.start(anna.p, "test_slow", false, false, 0), "", "the answer to the start"); Arena.press(ben.p, Talk.Click.JOIN, ben.id()); })
			.until("the round builds", 6000, () -> phaseIs(Phase.BUILD)).run(() -> {
				anna.p.inventoryMenu.setCarried(new ItemStack(Items.EMERALD, 7));
				anna.p.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.GOLD_INGOT, 3));
				ThrownEnderpearl pearl = new ThrownEnderpearl(anna.p.level(), anna.p, new ItemStack(Items.ENDER_PEARL));
				pearl.setPos(anna.p.getEyePosition());
				pearl.setDeltaMovement(0.1, 0.6, 0.1);
				anna.p.level().addFreshEntity(pearl);
				built[0] = true;
			}).until("everybody is inside", 100, () -> phaseIs(Phase.COUNTDOWN)).run(() -> { s.check(empty(anna.p), "empty hands"); Arena.press(ben.p, Talk.Click.LEAVE, ben.id()); })
			.ends().idle(25).run(() -> {
				for (Map.Entry<Item, Integer> e : Map.of(Items.EMERALD, 7, Items.GOLD_INGOT, 3, Items.ENDER_PEARL, 1).entrySet()) s.equal(anna.count(e.getKey()), e.getValue(), e.getKey() + "");
				s.equal(lying(t.getLevel(), anna), 0, "things on the ground");
			}).go();
	}

	// ---- crashes and lost connections

	private static Path world(MinecraftServer server) { return server.getWorldPath(LevelResource.ROOT); }
	private static Path file(MinecraftServer server, Friend f) { return server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(f.id() + ".dat"); }
	private static Map<Path, byte[]> copy(Path... files) {
		Map<Path, byte[]> all = new LinkedHashMap<>();
		try { for (Path p : files) all.put(p, Files.readAllBytes(p)); } catch (IOException e) { throw new UncheckedIOException(e); }
		return all;
	}
	private static void putBack(Map<Path, byte[]> all) { all.forEach((p, b) -> { try { Files.write(p, b); } catch (IOException e) { throw new UncheckedIOException(e); } }); }

	/** The server dies while people are inside and their files say so, one of them on a boat full of diamonds. */
	@GameTest(maxTicks = Script.LONG) public void aCrashGivesEverythingBackOnce(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaCrash", 2.5, 2.5), ben = s.friend("BenCrash", 5.5, 5.5);
		MinecraftServer server = s.server;
		CompoundTag[] was = new CompoundTag[1];
		Map<Path, byte[]> disk = new LinkedHashMap<>(), kept = new LinkedHashMap<>();
		s.joins(anna, ben).run(() -> { fill(anna.p); anna.p.removeAllEffects(); }).idle(5).play("test_void", true, 0, anna, ben).starts().run(() -> {
			was[0] = anna.home;
			var boat = EntityType.OAK_CHEST_BOAT.create(anna.p.level(), EntitySpawnReason.TRIGGERED);
			boat.setPos(anna.p.position());
			anna.p.level().addFreshEntity(boat);
			((ContainerEntity) boat).setItem(0, new ItemStack(Items.DIAMOND, 64));
			s.check(anna.p.startRiding(boat, true, true), "sits on the boat");
			server.getPlayerList().saveAll();
			Path safe = world(server).resolve("season_arena");
			kept.putAll(copy(safe.resolve(anna.id() + ".nbt")));
			disk.putAll(copy(file(server, anna), safe.resolve(anna.id() + ".copy.nbt")));
			disk.putAll(kept);
			anna.loses();
			ben.loses();
		}).ends().run(() -> {
			s.check(!Files.exists(kept.keySet().iterator().next()), "the kept file is put away");
			putBack(disk);
			Arena.open(server);
			s.check(Arena.vault().holds(anna.id()), "found again after the crash");
		}).comesAgain(anna).idle(1).run(() -> {
			s.check(!Arena.holds(anna.p), "nothing is kept any more");
			s.equal(Friend.differences(was[0], anna.everything()), List.of(), "what is different after the crash");
			s.check(anna.p.getVehicle() == null, "not on the boat any more");
		}).idle(5).run(() -> {
			s.check(t.getLevel().getEntities(EntityType.OAK_CHEST_BOAT, b -> true).isEmpty(), "the boat with the diamonds is not in the real world");
			s.equal(lying(t.getLevel(), anna), 0, "things on the ground");
			// Now they spend everything. If the kept file could not be put away and the server dies again, they must not get it a second time.
			anna.p.getInventory().clearContent();
			anna.loses();
			putBack(kept);
			Arena.open(server);
			s.check(Arena.vault().holds(anna.id()), "the old file is there again");
		}).comesAgain(anna).idle(1).run(() -> {
			s.check(!Arena.holds(anna.p), "nothing is kept any more");
			s.equal(anna.count(Items.DIAMOND_SWORD), 0, "swords after the second time");
			s.check(!Files.exists(kept.keySet().iterator().next()), "the old file is put away");
		}).go();
	}

	/** The server dies while a fee is in the pot. */
	@GameTest(maxTicks = Script.LONG) public void aCrashGivesTheFeeBack(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaPot", 2.5, 2.5), ben = s.friend("BenPot", 5.5, 5.5);
		long[] had = new long[2];
		s.joins(anna, ben).run(() -> { had[0] = anna.money(s.server); had[1] = ben.money(s.server); }).play("test_void", false, 40, anna, ben).run(() -> {
			s.equal(anna.money(s.server), had[0] - 40, "money of Anna inside");
			// What the server does when it starts again.
			Arena.open(s.server);
			s.equal(anna.money(s.server), had[0], "money of Anna");
			s.equal(ben.money(s.server), had[1], "money of Ben");
			s.check(Arena.holds(anna.p) && Arena.holds(ben.p), "their things are still kept");
			Arena.press(ben.p, Talk.Click.LEAVE, ben.id());
		}).ends().run(() -> {
			s.equal(anna.money(s.server), had[0], "money of Anna after all");
			s.equal(ben.money(s.server), had[1], "money of Ben after all");
		}).go();
	}

	@GameTest(maxTicks = Script.LONG) public void aLostConnectionLeavesTheRealThingsInTheFile(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaLost", 2.5, 2.5), ben = s.friend("BenLost", 5.5, 5.5);
		s.joins(anna, ben).run(() -> fill(anna.p)).idle(5).play("test_void", false, 0, anna, ben).starts().run(() -> {
			CompoundTag was = anna.home;
			anna.loses();
			s.check(!Arena.vault().holds(anna.id()), "nothing is kept any more");
			try { s.equal(Friend.differences(was, NbtIo.readCompressed(file(s.server, anna), NbtAccounter.unlimitedHeap())), List.of(), "what is different in the file"); } catch (IOException e) { throw new UncheckedIOException(e); }
		}).ends().run(() -> s.equal(ben.back, 1, "Ben is home, too")).go();
	}

	/** The kept file and its copy are both gone, so nobody knows what they had. They must not be stuck in a world that is thrown away. */
	@GameTest(maxTicks = Script.LONG) public void nobodyStaysInsideWithNothingKept(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaStuck", 2.5, 2.5), ben = s.friend("BenStuck", 5.5, 5.5);
		Map<Path, byte[]> disk = new LinkedHashMap<>();
		s.joins(anna, ben).play("test_void", false, 0, anna, ben).starts().run(() -> {
			anna.p.getInventory().setItem(0, new ItemStack(Items.APPLE, 5));
			s.server.getPlayerList().saveAll();
			disk.putAll(copy(file(s.server, anna)));
			anna.loses();
		}).ends().run(() -> putBack(disk)).comesAgain(anna).idle(1).run(() -> {
			s.check(!Arena.holds(anna.p) && !Arena.isInside(anna.p), "in the real world");
			s.check(!Away.is(anna.p), "not away");
			s.equal(anna.count(Items.APPLE), 5, "apples they carried");
		}).go();
	}

	/** Somebody stops the server the normal way in the middle of a match. */
	@GameTest(maxTicks = Script.LONG) public void everybodyIsHomeBeforeTheServerCloses(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaClose", 2.5, 2.5), ben = s.friend("BenClose", 5.5, 5.5), cleo = s.friend("CleoClose", 2.5, 5.5);
		long[] had = new long[2];
		s.joins(anna, ben, cleo).run(() -> { for (Friend f : List.of(anna, ben, cleo)) fill(f.p); had[0] = anna.money(s.server); had[1] = ben.money(s.server); }).idle(5)
			.play("test_void", true, 15, anna, ben).starts().run(() -> { Arena.press(cleo.p, Talk.Click.WATCH, Talk.Press.NOBODY); s.check(Arena.holds(cleo.p), "Cleo watches"); }).idle(2).run(() -> {
				Arena.stop(s.server);
				s.check(Arena.running() == null, "nothing goes on");
				s.equal(Arena.vault().size(), 0, "players whose things are still kept");
				for (Friend f : List.of(anna, ben, cleo)) s.check(!Arena.isInside(f.p) && !Away.is(f.p), f.profile.name() + " is at home");
				s.equal(anna.money(s.server), had[0], "money of Anna");
				s.equal(ben.money(s.server), had[1], "money of Ben");
			}).idle(2).run(() -> { for (Friend f : List.of(anna, ben, cleo)) s.equal(f.back, 1, "times " + f.profile.name() + " came back"); }).go();
	}

	// ---- money and dying

	@GameTest(maxTicks = Script.LONG) public void theWinnerGetsThePotOnce(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaMoney", 2.5, 2.5), ben = s.friend("BenMoney", 5.5, 5.5);
		int[] deaths = new int[1];
		long[] a = new long[2], b = new long[1];
		s.joins(anna, ben).run(() -> {
			fill(ben.p);
			deaths[0] = ben.p.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS));
			a[0] = anna.money(s.server);
			b[0] = ben.money(s.server);
			s.check(!Arena.start(anna.p, "test_paid", false, false, a[0] + 1).isEmpty(), "a fee nobody can pay");
			s.check(!Arena.start(anna.p, "test_paid", false, false, -5).isEmpty(), "a fee below nothing");
		}).idle(5).play("test_paid", true, 30, anna, ben).run(() -> s.equal(ben.money(s.server), b[0] - 30, "money of Ben inside")).starts().until("played long enough for all of the bank's money", 4000, () -> Arena.running().time() >= 3 * 60 * 20).run(() -> {
			ben.p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
			kills(anna.p, ben.p);
			s.check(ben.p.isAlive() && ben.p.isSpectator(), "out, but not dead");
		}).until("celebrates", 20, () -> phaseIs(Phase.END)).run(() -> {
			a[1] = anna.money(s.server);
			// Two fees, and $100 for each player from the bank.
			s.equal(a[1], a[0] + 230, "money of Anna");
			s.equal(Arena.running().prize(), a[1] - a[0] + 30, "the prize everybody still sees");
		}).ends().run(() -> {
			s.equal(anna.money(s.server), a[1], "money of Anna at home");
			s.equal(ben.money(s.server), b[0] - 30, "money of Ben at home");
			s.equal(ben.p.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS)), deaths[0], "deaths of Ben");
			s.equal(lying(t.getLevel(), ben), 0, "things on the ground at home");
		}).play("test_paid", false, 30, anna, ben).starts().until("played long enough for some of it", 1000, () -> Arena.running().time() >= 40 * 20).run(() -> kills(anna.p, ben.p)).ends()
			.run(() -> s.equal(anna.money(s.server), a[1] + 30, "money of Anna after the second time, when the bank adds nothing")).go();
	}

	/** The bank pays for playing. Two friends who start one game after the other and give up at once must not get rich. */
	@GameTest(maxTicks = Script.LONG) public void givingUpAtOnceDoesNotPay(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaQuick", 2.5, 2.5), ben = s.friend("BenQuick", 5.5, 5.5);
		long[] had = new long[1];
		s.joins(anna, ben).run(() -> had[0] = anna.money(s.server)).play("test_quit", false, 10, anna, ben).starts().run(() -> Arena.press(ben.p, Talk.Click.LEAVE, ben.id())).ends()
			.run(() -> s.equal(anna.money(s.server), had[0] + 10, "money of Anna, who only gets the fee of Ben")).go();
	}

	/** Killed at home while the land is still being made: the others play, and nobody pays for a tournament they are not in. */
	@GameTest(maxTicks = Script.LONG) public void whoeverIsDeadWhenItBeginsStaysHome(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaLives", 2.5, 2.5), ben = s.friend("BenLives", 5.5, 5.5), cleo = s.friend("CleoDies", 2.5, 5.5);
		boolean[] built = { false };
		long[] had = new long[1];
		s.joins(anna, ben, cleo).run(() -> {
			had[0] = cleo.money(s.server);
			SLOW.ready = () -> built[0];
			s.equal(Arena.start(anna.p, "test_slow", false, false, 20), "", "the answer to the start");
			for (Friend f : List.of(ben, cleo)) Arena.press(f.p, Talk.Click.JOIN, f.id());
		}).until("the round builds", 6000, () -> phaseIs(Phase.BUILD)).run(() -> { cleo.p.kill(cleo.p.level()); s.check(!cleo.p.isAlive(), "dead"); built[0] = true; })
			.until("the others are inside", 100, () -> phaseIs(Phase.COUNTDOWN)).run(() -> {
				s.check(Arena.holds(anna.p) && Arena.holds(ben.p), "Anna and Ben are inside");
				s.check(!Arena.holds(cleo.p) && !Arena.isInside(cleo.p), "Cleo is at home");
				s.equal(cleo.money(s.server), had[0], "money of Cleo");
			}).starts().run(() -> kills(anna.p, ben.p)).ends().go();
	}

	@GameTest(maxTicks = Script.LONG) public void theFeeComesBackIfItIsCancelled(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaBack", 2.5, 2.5), ben = s.friend("BenBack", 5.5, 5.5);
		long[] had = new long[2];
		s.joins(anna, ben).run(() -> { had[0] = anna.money(s.server); had[1] = ben.money(s.server); }).play("test_void", false, 25, anna, ben)
			.run(() -> Arena.press(ben.p, Talk.Click.LEAVE, ben.id())).ends().run(() -> {
				s.equal(anna.money(s.server), had[0], "money of Anna");
				s.equal(ben.money(s.server), had[1], "money of Ben");
			}).go();
	}

	@GameTest(maxTicks = Script.LONG) public void nobodyHasToPlay(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaAlone", 2.5, 2.5), ben = s.friend("BenNo", 5.5, 5.5);
		long[] had = new long[1];
		s.joins(anna, ben).run(() -> {
			had[0] = anna.money(s.server);
			s.equal(Arena.start(anna.p, "test_void", false, false, 25), "", "the answer to the start");
			s.check(!Arena.start(ben.p, "test_void", false, false, 0).isEmpty(), "only one at a time");
			Arena.press(ben.p, Talk.Click.NOT_NOW, ben.id());
		}).until("called off", 100, () -> !Arena.deciding()).run(() -> {
			s.check(Arena.running() == null, "nothing starts");
			s.equal(anna.in, 0, "times Anna was inside");
			s.equal(anna.money(s.server), had[0], "money of Anna");
		}).go();
	}

	// ---- what must not count inside

	/** These need the mixins of season.arena.mixins.json. */
	@GameTest(maxTicks = Script.LONG) public void nothingCountsInside(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaCounts", 2.5, 2.5), ben = s.friend("BenCounts", 5.5, 5.5);
		var jumps = Stats.CUSTOM.get(Stats.JUMP);
		var played = Stats.CUSTOM.get(Stats.PLAY_TIME);
		int[] n = new int[2];
		s.joins(anna, ben).run(() -> { anna.p.awardStat(jumps, 5); n[0] = anna.p.getStats().getValue(jumps); s.check(n[0] >= 5, "jumps at home count"); }).play("test_void", false, 0, anna, ben)
			.run(() -> n[1] = anna.p.getStats().getValue(played)).starts().run(() -> {
				var stone = s.server.getAdvancements().get(Identifier.withDefaultNamespace("story/mine_stone"));
				s.check(stone != null, "there is such an advancement");
				anna.p.awardStat(jumps, 5);
				s.equal(anna.p.getStats().getValue(jumps), n[0], "jumps");
				s.equal(anna.p.getStats().getValue(played), n[1], "time played");
				s.check(!anna.p.getAdvancements().award(stone, "get_stone"), "no advancement inside");
				s.check(!anna.p.canUsePortal(true), "no way out through a portal");
				kills(ben.p, anna.p);
			}).ends().run(() -> {
				var stone = s.server.getAdvancements().get(Identifier.withDefaultNamespace("story/mine_stone"));
				s.check(anna.p.getAdvancements().award(stone, "get_stone"), "advancements at home");
				s.check(anna.p.canUsePortal(true), "portals at home");
			}).go();
	}

	/**
	 * A pet finds its owner in every world, but only looks at the numbers of the place. It would jump to them in its own world, a million blocks away from home, where nobody finds it again.
	 * On dry ground Minecraft lets it sit down as long as the owner is elsewhere, but not while it swims, flies or panics.
	 */
	@GameTest(maxTicks = Script.LONG) public void petsStayAtHome(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaPet", 2.5, 2.5), ben = s.friend("BenPet", 5.5, 5.5);
		Vec3 home = t.absoluteVec(new Vec3(6.5, 1, 1.5));
		Wolf wolf = EntityType.WOLF.create(t.getLevel(), EntitySpawnReason.TRIGGERED);
		s.joins(anna, ben).run(() -> {
			for (int y = 1; y < 4; y++) for (int x = 5; x < 8; x++) for (int z = 0; z < 3; z++) t.setBlock(new BlockPos(x, y, z), x != 6 || z != 1 ? Blocks.GLASS : y == 1 ? Blocks.WATER : Blocks.AIR);
			wolf.snapTo(home);
			t.getLevel().addFreshEntity(wolf);
			wolf.tame(anna.p);
			s.check(wolf.getOwner() == anna.p && !wolf.unableToMoveToOwner(), "a standing wolf that follows Anna");
			// The copy of the flat world, because there is ground at the same place in both.
		}).play("test_copy", false, 0, anna, ben).starts().idle(60).run(() -> {
			s.check(wolf.isAlive() && wolf.isInWater() && wolf.position().distanceTo(home) < 5, "the wolf is where it was: " + wolf.position());
			s.check(wolf.unableToMoveToOwner(), "and waits");
			kills(anna.p, ben.p);
		}).ends().run(() -> { s.check(!wolf.unableToMoveToOwner(), "follows her again"); wolf.discard(); }).go();
	}

	@GameTest(maxTicks = Script.LONG) public void somebodyComesToWatch(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaPlays", 2.5, 2.5), ben = s.friend("BenPlays", 5.5, 5.5), cleo = s.friend("CleoWatches", 2.5, 5.5);
		s.joins(anna, ben, cleo).run(() -> { fill(cleo.p); s.equal(Arena.start(anna.p, "test_void", false, false, 0), "", "the answer to the start"); Arena.press(ben.p, Talk.Click.JOIN, ben.id()); Arena.press(cleo.p, Talk.Click.NOT_NOW, cleo.id()); })
			.until("the countdown", 6000, () -> phaseIs(Phase.COUNTDOWN)).run(() -> {
				Arena.press(cleo.p, Talk.Click.WATCH, Talk.Press.NOBODY);
				s.check(!Arena.holds(cleo.p), "Cleo is still at home");
			}).starts().run(() -> {
				// That it was too early must not make her wait.
				Arena.press(cleo.p, Talk.Click.WATCH, Talk.Press.NOBODY);
				s.check(Arena.holds(cleo.p) && cleo.p.isSpectator() && Arena.isInside(cleo.p), "Cleo watches");
				s.equal(Arena.running().alive().size(), 2, "still in the game");
			}).idle(20).run(() -> Arena.press(cleo.p, Talk.Click.LEAVE, cleo.id())).idle(2).run(() -> {
				s.equal(cleo.back, 1, "times Cleo came back");
				s.equal(cleo.p.gameMode(), GameType.SURVIVAL, "game mode of Cleo");
				Arena.press(cleo.p, Talk.Click.WATCH, Talk.Press.NOBODY);
				s.check(!Arena.holds(cleo.p), "not again right away");
				kills(anna.p, ben.p);
			}).ends().go();
	}

	/** The border is smaller by now than the land. A pearl or a fruit must not take anybody to the safe side of nowhere. */
	@GameTest(maxTicks = Script.LONG) public void nobodyJumpsOverTheBorder(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaPearl", 2.5, 2.5), ben = s.friend("BenPearl", 5.5, 5.5);
		s.joins(anna, ben).play("test_void", false, 0, anna, ben).starts().run(() -> {
			Arena.running().border(5, 0);
			Arena.running().place(anna.p, Vec3.atBottomCenterOf(Arena.running().center().above()), 0);
		}).idle(3).run(() -> {
			s.check(anna.p.level().getWorldBorder().isWithinBounds(anna.p.position()), "inside the border");
			anna.p.teleportTo(anna.p.getX() + 10, anna.p.getY(), anna.p.getZ());
			s.check(!anna.p.level().getWorldBorder().isWithinBounds(anna.p.position()), "over the border");
		}).idle(3).run(() -> {
			s.check(anna.p.level().getWorldBorder().isWithinBounds(anna.p.position()), "back inside the border");
			s.equal(Arena.running().alive().size(), 2, "still in the game");
			kills(anna.p, ben.p);
		}).ends().go();
	}

	// ---- the three kinds of land

	@GameTest(maxTicks = Script.LONG) public void theCopyOfTheTownIsOnlyACopy(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaTown", 2.5, 2.5), ben = s.friend("BenTown", 5.5, 2.5);
		ServerLevel level = t.getLevel();
		BlockPos spawn = t.absolutePos(new BlockPos(3, 1, 3)), chest = new BlockPos(6, 1, 6), sign = new BlockPos(1, 1, 6), portal = new BlockPos(6, 1, 0), gold = new BlockPos(3, 0, 6);
		var before = s.server.getRespawnData();
		s.joins(anna, ben).run(() -> {
			t.setBlock(chest, Blocks.CHEST);
			t.getBlockEntity(chest, ChestBlockEntity.class).setItem(4, new ItemStack(Items.DIAMOND, 17));
			t.setBlock(sign, Blocks.OAK_SIGN);
			SignBlockEntity text = t.getBlockEntity(sign, SignBlockEntity.class);
			text.setText(text.getFrontText().setMessage(0, Component.literal("Anna's shop")), true);
			level.setBlock(t.absolutePos(portal), Blocks.END_PORTAL.defaultBlockState(), 2 | 16);
			t.setBlock(gold, Blocks.GOLD_BLOCK);
			level.setRespawnData(LevelData.RespawnData.of(level.dimension(), spawn, 0, 0));
		}).play("test_copy", false, 0, anna, ben).starts().run(() -> {
			ServerLevel in = Arena.running().level();
			// Not from the center: the server for tests puts a roof over every test, so people start beside it. The copy lies at a multiple of 10,000, as far into its chunk as the real spawn.
			BlockPos near = Arena.running().center();
			BlockPos by = new BlockPos(Math.floorDiv(near.getX() + 5000, 10_000) * 10_000 + (spawn.getX() & 15) - spawn.getX(), 0, Math.floorDiv(near.getZ() + 5000, 10_000) * 10_000 + (spawn.getZ() & 15) - spawn.getZ());
			BlockPos chest2 = t.absolutePos(chest).offset(by), sign2 = t.absolutePos(sign).offset(by), gold2 = t.absolutePos(gold).offset(by);
			s.check(in != level, "another world");
			s.check(in.getBlockState(chest2).is(Blocks.CHEST), "a chest stands there: " + in.getBlockState(chest2));
			s.check(in.getBlockEntity(chest2) instanceof Container c && c.isEmpty(), "but it is empty");
			s.check(in.getBlockEntity(sign2) instanceof SignBlockEntity e && e.getFrontText().getMessage(0, false).getString().equals("Anna's shop"), "the sign says the same");
			s.check(in.getBlockState(t.absolutePos(portal).offset(by)).isAir(), "no portal");
			s.check(in.getBlockState(gold2).is(Blocks.GOLD_BLOCK), "the gold is there");
			in.destroyBlock(gold2, false);
			in.destroyBlock(chest2, false);
			// The first real tournaments ended the world here: with Lithium a copied piece of land did not survive that grass or dirt changed (2026-12-26). Every height, because each 16 blocks are a piece of their own.
			for (int y = in.getMinY(); y < in.getMaxY(); y += 16) for (var kind : java.util.List.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.WATER, Blocks.AIR)) in.setBlockAndUpdate(gold2.atY(y + 3), kind.defaultBlockState());
			for (BlockPos p : BlockPos.betweenClosed(gold2.offset(-2, -1, -2), gold2.offset(2, 0, 2))) { in.setBlockAndUpdate(p, Blocks.GRASS_BLOCK.defaultBlockState()); in.setBlockAndUpdate(p, Blocks.DIRT.defaultBlockState()); }
			kills(anna.p, ben.p);
		}).ends().run(() -> {
			t.assertBlockPresent(Blocks.GOLD_BLOCK, gold);
			ItemStack real = t.getBlockEntity(chest, ChestBlockEntity.class).getItem(4);
			s.check(real.is(Items.DIAMOND) && real.getCount() == 17, "the real chest is as it was: " + real);
			level.setBlock(t.absolutePos(portal), Blocks.AIR.defaultBlockState(), 2 | 16);
			level.setRespawnData(before);
		}).go();
	}

	@GameTest(maxTicks = Script.LONG) public void lastOneAlive(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaLast", 2.5, 2.5), ben = s.friend("BenLast", 5.5, 5.5), cleo = s.friend("CleoLast", 2.5, 5.5);
		s.joins(anna, ben, cleo).run(() -> { for (Friend f : List.of(anna, ben, cleo)) fill(f.p); }).idle(5).play("last_alive", false, 0, anna, ben, cleo).starts().idle(2).run(() -> {
			for (Friend f : List.of(anna, ben, cleo)) {
				s.equal(f.count(Items.IRON_SWORD), 1, "swords of " + f.profile.name());
				s.equal(f.count(Items.DIAMOND_SWORD), 0, "own swords of " + f.profile.name());
				s.check(!f.p.level().getBlockState(f.p.blockPosition().below()).isAir(), "stands on something");
			}
			s.check(!kills(anna.p, ben.p) && ben.count(Items.IRON_SWORD) == 1, "nobody can hurt anybody in the beginning");
		}).until("the calm is over", 400, () -> Arena.running().time() > 15 * 20).run(() -> {
			kills(anna.p, ben.p);
			s.equal(Arena.running().alive().size(), 2, "still alive");
			s.equal(ben.p.gameMode(), GameType.SURVIVAL, "game mode of a hunter");
			s.equal(ben.count(Items.STONE_SWORD), 1, "swords of the hunter");
			s.equal(ben.count(Items.IRON_SWORD), 0, "what the hunter had before");
		}).idle(30).run(() -> {
			// A hunter cannot win, but can decide who does.
			kills(ben.p, cleo.p);
			s.equal(Arena.running().alive().size(), 1, "still alive");
		}).until("celebrates", 20, () -> phaseIs(Phase.END)).ends().run(() -> { for (Friend f : List.of(anna, ben, cleo)) s.equal(f.back, 1, "times " + f.profile.name() + " came back"); }).go();
	}

	@GameTest(maxTicks = Script.LONG) public void hungerGames(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaHungry", 2.5, 2.5), ben = s.friend("BenHungry", 5.5, 5.5);
		s.joins(anna, ben).run(() -> { fill(anna.p); fill(ben.p); }).idle(5).play("hunger_games", true, 0, anna, ben).starts().run(() -> {
			s.check(empty(anna.p) && empty(ben.p), "everybody starts with nothing, also when somebody asks for their own things");
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos at = Arena.running().center().above().relative(d, 3);
				s.check(Arena.running().level().getBlockEntity(at) instanceof Container c && !c.isEmpty(), "a full chest at the side " + d);
			}
			kills(anna.p, ben.p);
			s.check(!ben.p.isSpectator(), "no fighting in the beginning");
		}).until("the peace is over", 700, () -> Arena.running().time() > 30 * 20).run(() -> {
			kills(anna.p, ben.p);
			s.check(ben.p.isSpectator(), "out and watches");
		}).ends().run(() -> s.equal(anna.back + "/" + ben.back, "1/1", "came back")).go();
	}
}
