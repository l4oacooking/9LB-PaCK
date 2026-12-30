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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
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
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Tournaments with players on a real server. The most important thing is checked in every single test by {@link Friend#tick}: in the tick in which somebody comes home, their whole player file is the same as in the tick before they went in.
 */
public class ArenaTest {
	private static final Duel VOID = new Duel("test_void", Game.Field.VOID), COPY = new Duel("test_copy", Game.Field.SPAWN_COPY), PAID = new Duel("test_paid", Game.Field.VOID), QUIT = new Duel("test_quit", Game.Field.VOID), SLOW = new Duel("test_slow", Game.Field.VOID), BLAST = new Duel("test_blast", Game.Field.SPAWN_COPY), WILD = new Duel("test_wild", Game.Field.WILD);
	private static final Duel PRICE = new Duel("test_price", Game.Field.VOID, 3, 1000), BACK = new Duel("test_back", Game.Field.VOID, 3, 1000), SELF = new Duel("test_self", Game.Field.VOID, 3, 1000);

	public ArenaTest() {
		Worlds.init();
		Script.init();
		BLAST.radius = WILD.radius = 40;
		for (Duel d : List.of(VOID, COPY, PAID, QUIT, SLOW, PRICE, BACK, SELF, BLAST, WILD)) if (Games.get(d.id()) == null) Games.add(d);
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
		s.joins(anna, ben).run(() -> { anna.same = false; SLOW.ready = () -> built[0]; s.equal(Arena.start(anna.p, "test_slow", false, 0), "", "the answer to the start"); Arena.press(ben.p, Talk.Click.JOIN, ben.id()); })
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
			s.check(!Arena.start(anna.p, "test_paid", false, a[0] + 1).isEmpty(), "a fee nobody can pay");
			s.check(!Arena.start(anna.p, "test_paid", false, -5).isEmpty(), "a fee below nothing");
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
			s.equal(Arena.start(anna.p, "test_slow", false, 20), "", "the answer to the start");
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
			s.equal(Arena.start(anna.p, "test_void", false, 25), "", "the answer to the start");
			s.check(!Arena.start(ben.p, "test_void", false, 0).isEmpty(), "only one at a time");
			Arena.press(ben.p, Talk.Click.NOT_NOW, ben.id());
		}).until("called off", 100, () -> !Arena.deciding()).run(() -> {
			s.check(Arena.running() == null, "nothing starts");
			s.equal(anna.in, 0, "times Anna was inside");
			s.equal(anna.money(s.server), had[0], "money of Anna");
		}).go();
	}

	// ---- what it costs to start a big one

	@GameTest(maxTicks = Script.LONG) public void whoStartsABigOnePaysAndTheWinnerGetsIt(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaPays", 2.5, 2.5), ben = s.friend("BenWins", 5.5, 5.5), cleo = s.friend("CleoPays", 2.5, 5.5);
		long[] had = new long[3];
		s.joins(anna, ben).gets(anna, 1000).run(() -> {
			had[0] = anna.money(s.server);
			String why = Arena.start(anna.p, "test_price", false, 0);
			s.check(why.startsWith("This needs 3 players"), "too few are here: " + why);
			s.equal(anna.money(s.server), had[0], "money of Anna, when too few are here");
		}).joins(cleo).run(() -> {
			had[1] = ben.money(s.server);
			had[2] = cleo.money(s.server);
			String why = Arena.start(ben.p, "test_price", false, 0);
			s.check(why.startsWith("It costs $1,000"), "Ben cannot pay it: " + why);
			s.check(!Arena.start(anna.p, "test_price", false, had[0] - 999).isEmpty(), "Anna cannot pay the cost and that fee");
			s.check(!Arena.deciding(), "nothing has begun");
			s.equal(anna.money(s.server) + "/" + ben.money(s.server), had[0] + "/" + had[1], "money before it begins");
		}).play("test_price", false, 20, anna, ben, cleo).run(() -> {
			s.equal(anna.money(s.server), had[0] - 1020, "money of Anna inside");
			// The cost, three fees, and $100 for each player from the bank: not more because of the cost.
			s.equal(Arena.running().prize(), 1000L + 60 + 300, "the prize");
		}).starts().until("played long enough for all of the bank's money", 4000, () -> Arena.running().time() >= 3 * 60 * 20).run(() -> { kills(ben.p, anna.p); kills(ben.p, cleo.p); }).ends().run(() -> {
			// If anything of it was still in the pot, it would be paid out now.
			Arena.open(s.server);
			s.equal(anna.money(s.server), had[0] - 1020, "money of Anna");
			s.equal(ben.money(s.server), had[1] - 20 + 1360, "money of Ben");
			s.equal(cleo.money(s.server), had[2] - 20, "money of Cleo");
		}).go();
	}

	/** Every way in which it does not take place. Each time Anna must have exactly what she had. */
	@GameTest(maxTicks = Script.LONG) public void theCostComesBackOnce(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaTries", 2.5, 2.5), ben = s.friend("BenTries", 5.5, 5.5), cleo = s.friend("CleoTries", 2.5, 5.5);
		long[] had = new long[1];
		boolean[] built = { true };
		Runnable start = () -> {
			s.equal(Arena.start(anna.p, "test_back", false, 0), "", "the answer to the start");
			s.equal(anna.money(s.server), had[0] - 1000, "money of Anna while people decide");
		}, yes = () -> { for (Friend f : List.of(ben, cleo)) Arena.press(f.p, Talk.Click.JOIN, f.id()); }, no = () -> { for (Friend f : List.of(ben, cleo)) Arena.press(f.p, Talk.Click.NOT_NOW, f.id()); }, back = () -> {
			s.check(!Arena.deciding() && Arena.running() == null, "it does not take place");
			s.equal(anna.money(s.server), had[0], "money of Anna");
		};
		s.joins(anna, ben, cleo).gets(anna, 1000).run(() -> { BACK.ready = () -> built[0]; had[0] = anna.money(s.server); })
			// Nobody else wants to.
			.run(start).run(no).idle(2).run(back)
			// The others want to, but she has changed her mind.
			.run(start).run(yes).run(() -> Arena.press(anna.p, Talk.Click.LEAVE, anna.id())).idle(2).run(back)
			// The server closes.
			.run(start).run(yes).run(() -> Arena.stop(s.server)).run(back).idle(2).run(back)
			// The server dies and starts again.
			.run(start).run(() -> { Arena.open(s.server); s.equal(anna.money(s.server), had[0], "money of Anna after the crash"); }).run(no).idle(2).run(back)
			// Her connection breaks.
			.run(start).run(yes).run(anna::loses).idle(2).run(back).comesAgain(anna).idle(1).run(back)
			// Somebody goes home during the countdown, so there are too few.
			.play("test_back", false, 20, anna, ben, cleo).idle(2).run(() -> { s.equal(anna.money(s.server), had[0] - 1020, "money of Anna inside"); Arena.press(ben.p, Talk.Click.LEAVE, ben.id()); }).ends().run(back)
			// She dies at home while the round builds.
			.run(() -> built[0] = false).run(start).run(yes).until("the round builds", 6000, () -> phaseIs(Phase.BUILD)).run(() -> { anna.p.kill(anna.p.level()); s.check(!anna.p.isAlive(), "dead"); built[0] = true; }).ends().run(back)
			.run(() -> { Arena.open(s.server); s.equal(anna.money(s.server), had[0], "money of Anna at the very end"); s.equal(ben.in + "/" + ben.back, "1/1", "times Ben was inside"); }).go();
	}

	// ---- big ones that start by themselves

	@GameTest(maxTicks = Script.LONG) public void aBigOneStartsByItselfWithEnoughPlayers(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaSelf", 2.5, 2.5), ben = s.friend("BenSelf", 5.5, 5.5), cleo = s.friend("CleoSelf", 2.5, 5.5), dora = s.friend("DoraSelf", 5.5, 2.5);
		Map<Friend, Long> had = new LinkedHashMap<>();
		s.joins(anna, ben).run(() -> Arena.soon(s.server, "test_self")).idle(100).run(() -> s.check(Arena.announced() == null && Arena.bar() == null, "two are not enough"))
			.joins(cleo).until("it is announced", 100, () -> Arena.announced() != null).run(() -> {
				for (Friend f : List.of(anna, ben, cleo)) had.put(f, f.money(s.server));
				s.equal(Arena.announced().id(), "test_self", "the game");
				s.equal(s.said("Duel in 5 minutes, be ready!"), 1L, "times the chat says so");
				s.equal(Set.copyOf(Arena.bar().getPlayers()), Set.of(anna.p, ben.p, cleo.p), "who sees the bar");
				s.equal(Arena.bar().getName().getString(), "Duel in 5:00", "the bar");
				String why = Arena.start(anna.p, "test_price", false, 0);
				s.check(why.contains("starts by itself"), "no other big one now: " + why);
			}).joins(dora).idle(1).run(() -> { s.check(Arena.bar().getPlayers().contains(dora.p), "who comes later sees it, too"); dora.loses(); }).idle(1).run(() -> {
				s.equal(Arena.bar().getPlayers().size(), 3, "players with the bar");
				for (Friend f : List.of(anna, ben)) Arena.press(f.p, Talk.Click.JOIN, f.id());
			}).until("the last minute", 6100, () -> s.said("Duel in 1 minute! It needs 1 more player, say yes on your phone.") == 1).run(() -> {
				s.check(Arena.bar().getProgress() > 0.19F && Arena.bar().getProgress() < 0.21F, "a fifth of the bar is left: " + Arena.bar().getProgress());
				String why = Arena.start(ben.p, "test_void", false, 0);
				s.check(why.contains("Start yours when it is over"), "too late for a small one: " + why);
				Arena.press(cleo.p, Talk.Click.JOIN, cleo.id());
			}).until("everybody is inside", 12_000, () -> {
				if (phaseIs(Phase.COUNTDOWN)) return true;
				// At home they may still earn something, for example with a mission.
				had.replaceAll((f, money) -> f.money(s.server));
				return false;
			}).run(() -> {
				s.check(Arena.bar() == null && Arena.announced() == null, "the bar is gone");
				had.forEach((f, money) -> { s.check(Arena.holds(f.p), f.profile.name() + " is inside"); s.equal(f.money(s.server), money, "money of " + f.profile.name() + " inside"); });
				s.equal(Arena.running().prize(), 300L, "the prize, only from the bank");
			}).starts().until("played long enough for all of the bank's money", 4000, () -> Arena.running().time() >= 3 * 60 * 20).run(() -> { kills(anna.p, ben.p); kills(anna.p, cleo.p); }).ends().run(() -> {
				s.equal(anna.money(s.server), had.get(anna) + 300, "money of Anna");
				for (Friend f : List.of(ben, cleo)) s.equal(f.money(s.server), had.get(f), "money of " + f.profile.name());
			}).idle(100).run(() -> s.check(Arena.announced() == null, "the next one is not at once")).go();
	}

	/** What was chosen for bingo counts at the start, and nonsense from a changed game does no harm. */
	@GameTest(maxTicks = Script.LONG) public void aGameIsStartedTheWayItWasChosen(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaWay", 2.5, 2.5), ben = s.friend("BenWay", 5.5, 5.5);
		s.joins(anna, ben).run(() -> {
			s.check(!Arena.start(anna.p, "bingo", false, 2, 0).isEmpty() && !Arena.deciding(), "two teams need four players");
			s.equal(Arena.start(anna.p, "bingo", false, 1 | 1 << 20, 0), "", "why two cannot play lockout");
			s.check(Arena.deciding(), "everybody is asked");
			for (Friend f : List.of(anna, ben)) Arena.press(f.p, Talk.Click.NOT_NOW, f.id());
		}).idle(2).run(() -> s.check(!Arena.deciding(), "off again")).go();
	}

	@GameTest(maxTicks = Script.LONG) public void nobodyHasToPlayABigOne(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaWants", 2.5, 2.5), ben = s.friend("BenSilent", 5.5, 5.5), cleo = s.friend("CleoSilent", 2.5, 5.5);
		String off = "Duel is off this time. Too few wanted to play. See you at the next one!";
		s.joins(anna, ben, cleo).run(() -> Arena.soon(s.server, "test_self")).until("it is announced", 100, () -> Arena.announced() != null).run(() -> Arena.press(anna.p, Talk.Click.JOIN, anna.id()))
			.until("called off", 6100, () -> !Arena.deciding()).run(() -> {
				s.check(Arena.running() == null && Arena.bar() == null, "nothing starts and the bar is gone");
				s.equal(s.said(off), 1L, "times the chat says that it is off");
				s.equal(anna.in + ben.in + cleo.in, 0, "times somebody was inside");
				Arena.soon(s.server, "test_self");
			}).until("the next one is announced", 100, () -> Arena.announced() != null).run(() -> { for (Friend f : List.of(anna, ben, cleo)) Arena.press(f.p, Talk.Click.NOT_NOW, f.id()); }).idle(2)
			.run(() -> { s.check(!Arena.deciding() && Arena.bar() == null, "off at once when everybody has said no"); s.equal(s.said(off), 2L, "times the chat says that it is off"); }).go();
	}

	@GameTest(maxTicks = Script.LONG) public void aSmallOneMayComeFirst(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaFirst", 2.5, 2.5), ben = s.friend("BenFirst", 5.5, 5.5), cleo = s.friend("CleoFirst", 2.5, 5.5);
		s.joins(anna, ben, cleo).run(() -> Arena.soon(s.server, "test_self")).until("it is announced", 100, () -> Arena.announced() != null).run(() -> {
			for (Friend f : List.of(anna, ben, cleo)) Arena.press(f.p, Talk.Click.JOIN, f.id());
			s.check(!Arena.start(anna.p, "test_void", false, 0).isEmpty(), "not when enough people wait for the big one");
			for (Friend f : List.of(ben, cleo)) Arena.press(f.p, Talk.Click.NOT_NOW, f.id());
			s.equal(Arena.start(anna.p, "test_void", false, 0), "", "the answer to the start");
			s.check(Arena.announced() == null && Arena.deciding(), "now it is about the small one");
			s.equal(s.said("Duel comes a little later. AnnaFirst starts Duel first."), 1L, "times the chat says so");
		}).idle(1).run(() -> { s.check(Arena.bar() == null, "the bar is gone"); for (Friend f : List.of(ben, cleo)) Arena.press(f.p, Talk.Click.NOT_NOW, f.id()); }).idle(2)
			.run(() -> s.check(!Arena.deciding(), "nobody wants the small one")).idle(100).run(() -> s.check(Arena.announced() == null, "the big one waits for some minutes")).go();
	}

	// ---- wherever they are

	/** Ten thousand blocks away in the Nether, in a chunk that nobody keeps loaded. {@link Friend#tick} compares the place, the dimension and where they look. */
	@GameTest(maxTicks = Script.LONG) public void fromTheNetherAndBack(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaNether", 2.5, 2.5), ben = s.friend("BenNether", 5.5, 5.5);
		ServerLevel nether = s.server.getLevel(Level.NETHER);
		BlockPos far = new BlockPos(10_008, 60, -10_008);
		Vec3 at = Vec3.atBottomCenterOf(far).add(0.2, 0, -0.1);
		s.joins(anna, ben).run(() -> {
			for (BlockPos p : BlockPos.betweenClosed(far.offset(-2, -1, -2), far.offset(2, 3, 2))) nether.setBlock(p, (p.closerThan(far.above(), 1.8) ? Blocks.AIR : Blocks.GLASS).defaultBlockState(), 2);
			fill(anna.p);
			anna.p.teleport(new TeleportTransition(nether, at, Vec3.ZERO, 77, -20, TeleportTransition.DO_NOTHING));
		}).idle(20).run(() -> s.check(anna.p.level() == nether && anna.p.position().distanceTo(at) < 0.01, "in the Nether at " + anna.p.position())).play("test_void", true, 0, anna, ben).run(() -> {
			s.check(Arena.isInside(anna.p), "in the world for tournaments");
			s.equal(anna.count(Items.DIAMOND_SWORD), 1, "copies of the sword");
		// Ben, because Anna holds a totem.
		}).starts().run(() -> kills(anna.p, ben.p)).ends().run(() -> {
			s.equal(anna.in + "/" + anna.back, "1/1", "went in and came back");
			s.check(anna.p.level() == nether, "back in the Nether, not in " + anna.p.level().dimension().identifier());
			s.check(anna.p.position().distanceTo(at) < 0.01, "exactly where she was: " + anna.p.position());
			s.equal(anna.p.getYRot() + "/" + anna.p.getXRot(), "77.0/-20.0", "where she looks");
			s.check(ben.p.level() == t.getLevel(), "Ben is where he was");
		}).idle(20).run(() -> s.check(anna.p.isAlive() && anna.p.level() == nether, "and stays there")).go();
	}

	/** Neither can be taken along: they come back beside the boat and the bed, and both are still there. */
	@GameTest(maxTicks = Script.LONG) public void fromABoatAndABed(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaBoat", 2.5, 2.5), ben = s.friend("BenBed", 5.5, 5.5);
		ServerLevel level = t.getLevel();
		BlockPos head = new BlockPos(6, 1, 5), foot = head.south();
		long time = level.getDayTime();
		boolean[] built = { false };
		var boat = EntityType.OAK_BOAT.create(level, EntitySpawnReason.TRIGGERED);
		s.joins(anna, ben).run(() -> {
			anna.same = ben.same = false;
			fill(anna.p);
			fill(ben.p);
			level.setDayTime(18_000);
			var bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
			level.setBlock(t.absolutePos(foot), bed.setValue(BedBlock.PART, BedPart.FOOT), 2 | 16);
			level.setBlock(t.absolutePos(head), bed.setValue(BedBlock.PART, BedPart.HEAD), 2 | 16);
			boat.setPos(anna.at);
			level.addFreshEntity(boat);
			SLOW.ready = () -> built[0];
			s.equal(Arena.start(anna.p, "test_slow", false, 0), "", "the answer to the start");
			Arena.press(ben.p, Talk.Click.JOIN, ben.id());
		}).until("the round builds", 6000, () -> phaseIs(Phase.BUILD)).run(() -> {
			s.check(anna.p.startRiding(boat, true, true), "sits in the boat");
			ben.p.startSleeping(t.absolutePos(head));
		}).idle(3).run(() -> {
			s.check(anna.p.getVehicle() == boat, "still in the boat");
			s.check(ben.p.isSleeping(), "still asleep");
			built[0] = true;
		}).until("everybody is inside", 100, () -> phaseIs(Phase.COUNTDOWN)).run(() -> {
			s.check(Arena.isInside(anna.p) && Arena.isInside(ben.p), "both are inside");
			s.check(anna.p.getVehicle() == null && !ben.p.isSleeping(), "neither sits nor sleeps");
			s.check(boat.isAlive() && boat.level() == level && boat.getPassengers().isEmpty(), "the boat stays at home");
		}).starts().run(() -> kills(anna.p, ben.p)).ends().run(() -> {
			s.equal(anna.back + "/" + ben.back, "1/1", "came back");
			s.check(anna.p.level() == level && anna.p.position().distanceTo(boat.position()) < 4, "Anna is beside the boat: " + anna.p.position());
			s.check(anna.p.getVehicle() == null && boat.isAlive(), "and can get in again");
			s.equal(level.getEntities(EntityType.OAK_BOAT, b -> b.distanceTo(boat) < 20).size(), 1, "boats");
			s.check(ben.p.level() == level && !ben.p.isSleeping() && ben.p.position().distanceTo(Vec3.atBottomCenterOf(t.absolutePos(head))) < 4, "Ben stands beside the bed: " + ben.p.position());
			s.check(!level.getBlockState(t.absolutePos(head)).getValue(BedBlock.OCCUPIED), "the bed is free");
			for (Friend f : List.of(anna, ben)) s.equal(f.count(Items.DIAMOND_SWORD), 1, "swords of " + f.profile.name());
			boat.discard();
			level.setDayTime(time);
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
		s.joins(anna, ben, cleo).run(() -> { fill(cleo.p); s.equal(Arena.start(anna.p, "test_void", false, 0), "", "the answer to the start"); Arena.press(ben.p, Talk.Click.JOIN, ben.id()); Arena.press(cleo.p, Talk.Click.NOT_NOW, cleo.id()); })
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

	/**
	 * Minecraft puts animals only on land inside the border. The border of the last match stayed where it was and is saved with the world, so from the second match on no land had any (found 2026-12-27).
	 * Begins like a world in which tournaments were played before, and plays twice, the second one right after the first.
	 */
	@GameTest(maxTicks = Script.LONG) public void everyWildLandHasAnimals(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaFarm", 2.5, 2.5), ben = s.friend("BenFarm", 5.5, 5.5);
		ServerLevel wild = s.server.getLevel(ResourceKey.create(Registries.DIMENSION, Season.id("arena_wild")));
		GameRules rules = wild.getGameRules();
		boolean animals = rules.get(GameRules.SPAWN_MOBS), monsters = rules.get(GameRules.SPAWN_MONSTERS);
		int[] lands = { 0 };
		s.joins(anna, ben).run(() -> {
			// Off on this server because of the slimes at home.
			rules.set(GameRules.SPAWN_MONSTERS, false, s.server);
			rules.set(GameRules.SPAWN_MOBS, true, s.server);
			wild.getWorldBorder().setCenter(990_000, 0);
			wild.getWorldBorder().setSize(80);
		});
		for (int match = 1; match <= 2; match++) {
			String which = "land " + match;
			s.play("test_wild", false, 0, anna, ben).run(() -> {
				BlockPos c = Arena.running().center();
				long good = ChunkPos.rangeClosed(new ChunkPos(c), 5).filter(p -> !wild.getBiome(p.getWorldPosition().atY(wild.getMaxY())).value().getMobSettings().getMobs(MobCategory.CREATURE).isEmpty()).count();
				int seen = wild.getEntitiesOfClass(Animal.class, new AABB(c).inflate(88, 400, 88)).size();
				Season.LOG.info("The {} is {} at {}: {} animals, {} of 121 chunks in which some live", which, wild.getBiome(c).getRegisteredName(), c.toShortString(), seen, good);
				if (good < 40) return;
				lands[0]++;
				s.check(seen > 0, "no animals on " + which + ", " + wild.getBiome(c).getRegisteredName());
			}).starts().run(() -> kills(anna.p, ben.p)).ends();
		}
		s.run(() -> {
			rules.set(GameRules.SPAWN_MOBS, animals, s.server);
			rules.set(GameRules.SPAWN_MONSTERS, monsters, s.server);
			s.equal(lands[0], 2, "lands on which animals live");
			s.equal(anna.back + "/" + ben.back, "2/2", "times they came back");
		}).go();
	}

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
			BlockPos by = copied(spawn);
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

	/** How far the copy is from the real spawn. Not from the center: the server for tests puts a roof over every test, so people start beside it. The copy lies at a multiple of 10,000, as far into its chunk as the real spawn. */
	private static BlockPos copied(BlockPos spawn) {
		BlockPos near = Arena.running().center();
		return new BlockPos(Math.floorDiv(near.getX() + 5000, 10_000) * 10_000 + (spawn.getX() & 15) - spawn.getX(), 0, Math.floorDiv(near.getZ() + 5000, 10_000) * 10_000 + (spawn.getZ() & 15) - spawn.getZ());
	}

	/** Every block of the house and around it, with everything that is in it. Grass that dies under a floor does so by itself. */
	private static Map<BlockPos, String> blocks(ServerLevel level, BlockPos corner, BlockPos by, boolean inside) {
		Map<BlockPos, String> all = new LinkedHashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(corner.offset(-3, -3, -3), corner.offset(10, 9, 10))) {
			BlockPos at = p.offset(by);
			String is = level.getBlockState(at).toString().replaceFirst("Block\\{minecraft:grass_block}.*", "Block{minecraft:dirt}");
			var more = inside ? level.getBlockEntity(at) : null;
			all.put(p.immutable(), more == null ? is : is + more.saveWithFullMetadata(level.registryAccess()));
		}
		return all;
	}
	private static List<String> changes(Map<BlockPos, String> was, Map<BlockPos, String> is) { return was.keySet().stream().filter(p -> !was.get(p).equals(is.get(p))).map(p -> p.toShortString() + " was " + was.get(p) + " and is " + is.get(p)).toList(); }
	private static AABB around(BlockPos corner, BlockPos by) { return new AABB(corner.offset(by)).expandTowards(7, 7, 7).inflate(24); }
	private static long fires(ServerLevel level, AABB box) { return BlockPos.betweenClosedStream(box).filter(p -> level.getBlockState(p).is(BlockTags.FIRE)).count(); }
	/** What an explosion leaves lying around, and what has not exploded yet. */
	private static Set<UUID> loose(ServerLevel level, AABB box) { return level.getEntities((Entity) null, box, e -> e instanceof ItemEntity || e instanceof PrimedTnt).stream().map(Entity::getUUID).collect(Collectors.toSet()); }
	/** Some of it is thrown so far that nothing runs there any more. That stands still for ever and is thrown away with the land. */
	private static boolean burns(ServerLevel level) { return !level.getEntities(EntityType.TNT, e -> level.isPositionEntityTicking(e.blockPosition())).isEmpty(); }
	private static void uses(ServerPlayer p, Item item, BlockPos on) {
		ItemStack with = new ItemStack(item);
		p.setItemInHand(InteractionHand.MAIN_HAND, with);
		p.gameMode.useItemOn(p, p.level(), with, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).add(0, 0.5, 0), Direction.UP, on, false));
	}
	private static List<ItemStack> things(ServerPlayer p) { List<ItemStack> all = new ArrayList<>(); for (ItemStack i : p.getInventory()) all.add(i.copy()); return all; }

	/** The user's question of 2026-12-27: they blow up their own houses to get the last player. Nothing of it may reach the real ones. */
	@GameTest(maxTicks = Script.LONG) public void blowingUpTheTownLeavesTheRealOneAlone(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaBlast", 2.5, 2.5), ben = s.friend("BenBlast", 5.5, 2.5);
		ServerLevel level = t.getLevel();
		BlockPos corner = t.absolutePos(BlockPos.ZERO), spawn = corner.offset(3, 1, 3), chest = corner.offset(6, 1, 6), floor = corner.offset(4, 0, 4);
		var before = s.server.getRespawnData();
		Map<BlockPos, String> house = new LinkedHashMap<>();
		Map<Friend, List<ItemStack>> had = new LinkedHashMap<>();
		Set<UUID> lay = new HashSet<>();
		long[] burned = { 0 };
		BlockPos[] by = { null };
		ServerLevel[] in = { null };
		Consumer<Boolean> running = on -> ChunkPos.rangeClosed(new ChunkPos(spawn.offset(by[0])), 2).forEach(c -> in[0].setChunkForced(c.x, c.z, on));
		Runnable home = () -> {
			List<String> changed = changes(house, blocks(level, corner, BlockPos.ZERO, true));
			s.check(changed.isEmpty(), changed.size() + " blocks of the real house are not the same: " + changed.stream().limit(5).toList());
			s.check(level.getBlockEntity(chest) instanceof Container c && c.getItem(4).is(Items.DIAMOND) && c.getItem(4).getCount() == 17 && c.getItem(9).is(Items.TNT), "the real chest is as it was");
			s.equal(fires(level, around(corner, BlockPos.ZERO)), burned[0], "fires in the real world");
			s.check(level.getEntities(EntityType.TNT, e -> true).isEmpty(), "no lit TNT in the real world");
			Set<UUID> lies = loose(level, around(corner, BlockPos.ZERO));
			lies.removeAll(lay);
			s.check(lies.isEmpty(), lies.size() + " things lie on the ground of the real world");
		};
		Runnable people = () -> had.forEach((f, things) -> {
			s.check(f.p.level() == level && f.p.position().distanceTo(f.at) < 0.01, f.profile.name() + " is where they were, not at " + f.p.position());
			s.equal(f.p.getHealth(), 11F, "health of " + f.profile.name());
			s.check(!f.p.isOnFire() && f.p.gameMode() == GameType.SURVIVAL, f.profile.name() + " is well");
			s.check(ItemStack.listMatches(things(f.p), things), f.profile.name() + " has exactly their own things");
		});
		s.joins(anna, ben).run(() -> {
			for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) for (int y = 0; y < 5; y++) {
				boolean wall = x == 0 || x == 7 || z == 0 || z == 7;
				level.setBlockAndUpdate(corner.offset(x, y, z), (y == 0 || y == 4 ? Blocks.OAK_PLANKS : !wall ? Blocks.AIR : y == 2 && (x + z) % 3 == 1 ? Blocks.GLASS : Blocks.COBBLESTONE).defaultBlockState());
			}
			level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
			ChestBlockEntity c = (ChestBlockEntity) level.getBlockEntity(chest);
			c.setItem(4, new ItemStack(Items.DIAMOND, 17));
			c.setItem(9, new ItemStack(Items.TNT, 5));
			level.setBlockAndUpdate(corner.offset(1, 1, 6), Blocks.OAK_SIGN.defaultBlockState());
			SignBlockEntity text = (SignBlockEntity) level.getBlockEntity(corner.offset(1, 1, 6));
			text.setText(text.getFrontText().setMessage(0, Component.literal("Anna's house")), true);
			level.setBlockAndUpdate(corner.offset(1, 1, 4), Blocks.BOOKSHELF.defaultBlockState());
			level.setBlockAndUpdate(corner.offset(6, 1, 4), Blocks.RED_WOOL.defaultBlockState());
			// Their trap is there already, also in the real house.
			level.setBlockAndUpdate(corner.offset(1, 1, 1), Blocks.TNT.defaultBlockState());
			level.setRespawnData(LevelData.RespawnData.of(level.dimension(), spawn, 0, 0));
			for (Friend f : List.of(anna, ben)) fill(f.p);
		}).idle(5).run(() -> {
			house.putAll(blocks(level, corner, BlockPos.ZERO, true));
			lay.addAll(loose(level, around(corner, BlockPos.ZERO)));
			burned[0] = fires(level, around(corner, BlockPos.ZERO));
			for (Friend f : List.of(anna, ben)) had.put(f, things(f.p));
		}).play("test_blast", false, 0, anna, ben).starts().run(() -> {
			in[0] = Arena.running().level();
			by[0] = copied(spawn);
			s.check(in[0] != level, "another world");
			List<String> other = changes(blocks(level, corner, BlockPos.ZERO, false), blocks(in[0], corner, by[0], false));
			s.check(other.isEmpty(), "the copy of the house looks the same: " + other.stream().limit(5).toList());
			// Around real players everything moves. The server for tests has no such distance, so these chunks are kept going by hand, also after everybody has left.
			running.accept(true);
			// Out of reach, only one of them comes close to light it.
			ben.p.connection.teleport(spawn.getX() + by[0].getX(), spawn.getY() + 30, spawn.getZ() + by[0].getZ(), 0, 0);
			anna.p.connection.teleport(spawn.getX() + by[0].getX() + 0.5, spawn.getY(), spawn.getZ() + by[0].getZ() + 0.5, 0, 0);
			BlockPos at = floor.offset(by[0]);
			uses(anna.p, Items.TNT, at);
			s.check(in[0].getBlockState(at.above()).is(Blocks.TNT), "the TNT stands in the house: " + in[0].getBlockState(at.above()));
			uses(anna.p, Items.FLINT_AND_STEEL, at.above());
			List<? extends PrimedTnt> lit = in[0].getEntities(EntityType.TNT, e -> true);
			s.check(lit.size() == 1 && lit.getFirst().getOwner() == anna.p, "one lit TNT, and it is Anna's: " + lit);
			anna.p.connection.teleport(spawn.getX() + by[0].getX() + 0.5, spawn.getY() + 30, spawn.getZ() + by[0].getZ() + 0.5, 0, 0);
		}).idle(2).until("the TNT and the trap have gone off", 300, () -> !in[0].getBlockState(corner.offset(1, 1, 1).offset(by[0])).is(Blocks.TNT) && !burns(in[0])).run(() -> {
			int gone = changes(blocks(level, corner, BlockPos.ZERO, false), blocks(in[0], corner, by[0], false)).size();
			s.check(gone >= 20, "the copy of the house is really broken, " + gone + " blocks");
			home.run();
			// Now the big one with fire, right at the chest, and somebody stands there.
			BlockPos at = chest.offset(by[0]);
			ben.p.connection.teleport(at.getX() - 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
			in[0].explode(anna.p, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 8, true, Level.ExplosionInteraction.TNT);
			s.check(ben.p.isSpectator(), "whoever stands there dies and is out");
			s.check(in[0].getBlockState(at).getBlock() != Blocks.CHEST, "the copied chest is gone");
			s.check(fires(in[0], around(corner, by[0])) > 0, "it burns inside");
			s.check(in[0].getEntitiesOfClass(ItemEntity.class, around(corner, by[0]), e -> e.getItem().is(Items.DIAMOND)).isEmpty(), "no diamonds out of the copied chest");
			home.run();
		}).until("celebrates", 20, () -> phaseIs(Phase.END)).until("the last second", 200, () -> Arena.running().time() >= 9 * 20 - 20).run(() -> {
			// One goes off in nearly every tick around the one in which they go home, and some long after it.
			for (int fuse = 2; fuse <= 100; fuse += fuse < 40 ? 2 : 10) {
				PrimedTnt tnt = new PrimedTnt(in[0], anna.p.getX(), anna.p.getY(), anna.p.getZ(), anna.p);
				tnt.setFuse(fuse);
				in[0].addFreshEntity(tnt);
			}
		}).ends().run(() -> {
			s.equal(anna.back + "/" + ben.back, "1/1", "came back");
			int lit = in[0].getEntities(EntityType.TNT, e -> true).size(), gone = changes(blocks(level, corner, BlockPos.ZERO, false), blocks(in[0], corner, by[0], false)).size();
			Season.LOG.info("Blown up inside: {} of {} blocks in and around the house, {} fires. Still lit when they went home: {} TNT", gone, house.size(), fires(in[0], around(corner, by[0])), lit);
			s.check(lit > 0, "some TNT was still lit when they went home");
			home.run();
			people.run();
		}).until("the rest has gone off without them", 400, () -> !burns(in[0])).idle(40).run(() -> {
			running.accept(false);
			home.run();
			people.run();
			Season.LOG.info("At home: all {} blocks are the same, and nobody has lost anything", house.size());
			level.setRespawnData(before);
			level.setBlockAndUpdate(corner.offset(1, 1, 1), Blocks.AIR.defaultBlockState());
		}).go();
	}

	/** Right where they are and with what they have. */
	@GameTest(maxTicks = Script.LONG) public void lastOneAlive(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaLast", 2.5, 2.5), ben = s.friend("BenLast", 5.5, 5.5), cleo = s.friend("CleoLast", 2.5, 5.5);
		List<Friend> all = List.of(anna, ben, cleo);
		s.sees().joins(anna, ben, cleo).gets(anna, 1000).run(() -> {
			for (Friend f : all) { fill(f.p); f.p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY); }
			s.check(!Arena.start(anna.p, "last_alive", true, 50).isEmpty(), "no fee for a game everybody is in");
			s.equal(Arena.start(anna.p, "last_alive", true, 0), "", "Anna pays for it");
			s.equal(anna.money(s.server), 100L, "money of Anna: it costs $1,000 and nothing else");
			s.equal(s.said("AnnaLast starts Last one alive: in 5 minutes, right here. Be ready!"), 1L, "times the chat says so");
		}).startsHere(anna, ben, cleo).run(() -> {
			for (Friend f : all) {
				s.equal(f.count(Items.DIAMOND_SWORD), 1, "own swords of " + f.profile.name());
				s.equal(f.p.position(), f.at, "where " + f.profile.name() + " stands");
			}
			s.check(Arena.running().radius() >= 150, "the border is wide: " + Arena.running().radius());
			s.check(!kills(anna.p, ben.p) && ben.p.isAlive(), "nobody can hurt anybody in the beginning");
		}).until("the calm is over", 400, () -> Arena.running().time() > 15 * 20).run(() -> {
			kills(anna.p, ben.p);
			s.equal(Arena.running().alive().size(), 2, "still alive");
			s.equal(ben.p.gameMode(), GameType.SURVIVAL, "game mode of a hunter");
			s.equal(ben.count(Items.STONE_SWORD), 1, "swords of the hunter");
			s.equal(ben.count(Items.DIAMOND_SWORD), 0, "what the hunter had before");
			s.check(!ben.p.level().getBlockState(ben.p.blockPosition().below()).isAir(), "stands on something");
		}).idle(30).run(() -> {
			// A hunter cannot win, but can decide who does.
			kills(ben.p, cleo.p);
			s.equal(Arena.running().alive().size(), 1, "still alive");
		}).until("celebrates", 20, () -> phaseIs(Phase.END)).run(() -> { for (Friend f : all) s.check(Arena.running().boardOf(f.p).contains("Alive: 1"), "the last board: " + Arena.running().boardOf(f.p)); }).ends().run(() -> { for (Friend f : all) s.equal(f.back, 1, "times " + f.profile.name() + " came back"); }).go();
	}

	@GameTest(maxTicks = Script.LONG) public void hungerGames(GameTestHelper t) {
		Script s = new Script(t);
		Friend anna = s.friend("AnnaHungry", 2.5, 2.5), ben = s.friend("BenHungry", 5.5, 5.5), cleo = s.friend("CleoHungry", 2.5, 5.5);
		s.joins(anna, ben, cleo).gets(anna, 1000).run(() -> { fill(anna.p); fill(ben.p); }).idle(5).play("hunger_games", true, 0, anna, ben, cleo).starts().run(() -> {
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
			kills(anna.p, cleo.p);
		}).until("celebrates", 20, () -> phaseIs(Phase.END)).run(() -> { for (Friend f : List.of(anna, ben, cleo)) s.check(Arena.running().boardOf(f.p).contains("Alive: 1"), "the last board: " + Arena.running().boardOf(f.p)); }).ends().run(() -> s.equal(anna.back + "/" + ben.back, "1/1", "came back")).go();
	}
}
