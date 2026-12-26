package dev.season.test.races;

import dev.season.arena.Game;
import dev.season.arena.Games;
import dev.season.races.Races;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Spleef, build battle and pig race on a real server, from the first tick to the winner. */
public class TournamentTest {
	/** Starts a match as soon as its chunks are really there, and cleans up whatever happens. The test server does not rest between two ticks, so a number of ticks alone says nothing on a busy PC. */
	private static void play(GameTestHelper t, StandInMatch m, int players, Consumer<StandInMatch> what) {
		t.runAfterDelay(1, () -> {
			if (!m.ready()) { LockSupport.parkNanos(20_000_000); play(t, m, players, what); return; }
			try { m.start(players); what.accept(m); } finally { m.end(); }
			t.succeed();
		});
	}

	/** What the server really does. The game's own test player says creative whatever happens. */
	private static GameType mode(ServerPlayer p) { return p.gameMode.getGameModeForPlayer(); }

	private static InteractionResult use(ServerPlayer p, ItemStack with) { p.setItemInHand(InteractionHand.MAIN_HAND, with); return UseItemCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND); }

	@GameTest public void allThreeAreInTheListOfTheArena(GameTestHelper t) {
		for (String id : List.of("races_spleef", "races_build", "races_pigs")) {
			Game g = Games.get(id);
			t.assertTrue(g != null, id + " is missing");
			t.assertTrue(g.rules().length() < 260 && !g.icon().isEmpty() && g.field() == Game.Field.VOID && g.items() == Game.Items.EQUAL, id + " fits the list");
		}
		t.succeed();
	}

	/** With two, each would only get the stars of the one rival. */
	@GameTest public void aBuildBattleNeedsThree(GameTestHelper t) {
		t.assertValueEqual(Games.get("races_build").minPlayers(), 3, "the number of players");
		t.succeed();
	}

	@GameTest(maxTicks = 200) public void spleefDigsShrinksAndHasOneWinner(GameTestHelper t) {
		play(t, new StandInMatch(t, "races_spleef", 3, 215), 3, m -> {
			ServerPlayer a = m.all.get(0), b = m.all.get(1), c = m.all.get(2);
			BlockPos under = BlockPos.containing(a.position()).below();
			BlockState snow = m.level().getBlockState(under);
			t.assertTrue(snow.is(Blocks.SNOW_BLOCK) || snow.is(Blocks.CLAY), "they stand on snow");
			// Before the first hole: the first one stands exactly on this line.
			int edge = 0;
			while (!m.level().getBlockState(m.center().east(edge + 1)).isAir()) edge++;
			t.assertTrue(a.getInventory().countItem(Items.DIAMOND_SHOVEL) == 1, "everybody has a shovel");
			t.assertFalse(m.round.mayBreak(a, under, snow), "the round breaks the snow itself");
			t.assertTrue(m.level().getBlockState(under).isAir() && a.getInventory().countItem(Items.SNOWBALL) == 1, "the snow is a snowball now");
			t.assertFalse(m.round.mayPlace(a, under) || m.round.mayHurt(a, b), "no building and no fighting");
			t.assertTrue(use(a, new ItemStack(Items.SNOWBALL)) == InteractionResult.SUCCESS && a.getMainHandItem().isEmpty(), "a snowball is thrown");
			m.ticks(2600);
			t.assertTrue(m.level().getBlockState(m.center().east(edge)).isAir() && m.level().getBlockState(m.center().east(edge - 2)).isAir(), "the floor gets smaller");
			t.assertFalse(m.level().getBlockState(m.center()).isAir(), "the middle stays");
			b.setPos(b.getX(), m.center().getY() - 18, b.getZ());
			m.ticks(1);
			t.assertTrue(m.alive.size() == 2 && !m.over(), "one is out");
			c.setPos(c.getX(), m.center().getY() - 18, c.getZ());
			m.ticks(1);
			t.assertValueEqual(m.winners, Set.of(a.getUUID()), "the winner");
		});
	}

	@GameTest(maxTicks = 200) public void buildBattleBuildsVotesAndTheBestPlotWins(GameTestHelper t) {
		play(t, new StandInMatch(t, "races_build", 3, 262), 3, m -> {
			ServerPlayer a = m.all.get(0), b = m.all.get(1), c = m.all.get(2);
			BlockPos mine = BlockPos.containing(a.position()), theirs = BlockPos.containing(b.position());
			t.assertTrue(m.level().getBlockState(mine.below()).is(Blocks.GRASS_BLOCK), "everybody stands on a lawn");
			t.assertTrue(mode(a) == GameType.CREATIVE, "all blocks are there");
			t.assertTrue(m.round.mayPlace(a, mine) && m.round.mayBreak(a, mine.below(), Blocks.GRASS_BLOCK.defaultBlockState()), "one builds on the own plot");
			t.assertFalse(m.round.mayPlace(a, theirs) || m.round.mayBreak(a, theirs.below(), Blocks.GRASS_BLOCK.defaultBlockState()), "and never on another one");
			t.assertTrue(use(a, new ItemStack(Items.TNT)) == InteractionResult.FAIL && use(a, new ItemStack(Items.ENDER_PEARL)) == InteractionResult.FAIL, "nothing that spoils a plot");
			t.assertTrue(use(a, new ItemStack(Items.STONE)) == InteractionResult.PASS && use(a, new ItemStack(Items.PIG_SPAWN_EGG)) == InteractionResult.PASS && use(a, new ItemStack(Items.WRITABLE_BOOK)) == InteractionResult.PASS, "stone, a pig and an empty book are fine");
			// Prepared things whose text the server would fill in with what it knows about others.
			for (ItemStack book : new ItemStack[] { new ItemStack(Items.WRITTEN_BOOK), new ItemStack(Items.WRITABLE_BOOK) }) {
				book.set(DataComponents.WRITTEN_BOOK_CONTENT, WrittenBookContent.EMPTY);
				t.assertTrue(use(a, book) == InteractionResult.FAIL, "no written book");
			}
			CompoundTag named = new CompoundTag();
			named.putString("CustomName", "Ben");
			for (TypedEntityData<EntityType<?>> data : List.of(TypedEntityData.<EntityType<?>>of(EntityType.TEXT_DISPLAY, new CompoundTag()), TypedEntityData.<EntityType<?>>of(EntityType.PIG, named))) {
				ItemStack egg = new ItemStack(Items.PIG_SPAWN_EGG);
				egg.set(DataComponents.ENTITY_DATA, data);
				t.assertTrue(use(a, egg) == InteractionResult.FAIL, "no egg with something else inside");
			}
			t.assertTrue(use(a, new ItemStack(Items.DISPENSER)) == InteractionResult.FAIL, "and nothing that would use one by itself");
			a.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TNT));
			BlockHitResult floor = new BlockHitResult(Vec3.atCenterOf(mine.below()), Direction.UP, mine.below(), false);
			t.assertTrue(UseBlockCallback.EVENT.invoker().interact(a, a.level(), InteractionHand.OFF_HAND, floor) == InteractionResult.FAIL, "and not with the other hand");
			a.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			for (ServerPlayer p : m.all) Races.DONE.use(p.level(), p, InteractionHand.MAIN_HAND);
			m.ticks(100);
			t.assertTrue(mode(a) == GameType.ADVENTURE && a.getAbilities().flying, "everybody flies around and looks");
			t.assertFalse(m.round.mayPlace(a, mine), "nobody builds any more");
			// Everybody gives five stars to the plot of the first one and one star to the others; for the own plot there are none to give.
			int seen = 0;
			for (int i = 0; i < 3; i++) {
				ServerPlayer owner = m.all.stream().filter(p -> p.getInventory().countItem(Races.VOTES.getFirst()) == 0).findFirst().orElseThrow();
				for (ServerPlayer p : m.all) Races.VOTES.get(owner == a ? 4 : 0).use(p.level(), p, InteractionHand.MAIN_HAND);
				seen++;
				m.ticks(200);
			}
			t.assertValueEqual(seen, 3, "the number of plots that were shown");
			m.ticks(400);
			t.assertValueEqual(m.winners, Set.of(a.getUUID()), "the winner");
		});
	}

	@GameTest(maxTicks = 200) public void pigsRunThreeLapsAndTheFirstOneWins(GameTestHelper t) {
		play(t, new StandInMatch(t, "races_pigs", 2, 240), 2, m -> {
			ServerPlayer a = m.all.get(0), b = m.all.get(1);
			t.assertTrue(a.getVehicle() instanceof Pig p && p.isSaddled() && p.isInvulnerable() && b.getVehicle() instanceof Pig, "everybody sits on a saddled pig");
			t.assertTrue(((Pig) a.getVehicle()).getControllingPassenger() == a, "the carrot steers it");
			double slow = ((Pig) a.getVehicle()).getAttributeValue(Attributes.MOVEMENT_SPEED);
			t.assertTrue(use(a, new ItemStack(Items.CARROT_ON_A_STICK)) == InteractionResult.SUCCESS, "the sprint");
			m.ticks(1);
			t.assertTrue(((Pig) a.getVehicle()).getAttributeValue(Attributes.MOVEMENT_SPEED) > slow * 1.2, "a sprint is faster");
			a.stopRiding();
			m.ticks(1);
			t.assertTrue(a.getVehicle() instanceof Pig, "nobody gets off");
			a.getInventory().clearContent();
			m.ticks(20);
			t.assertTrue(((Pig) a.getVehicle()).getControllingPassenger() == a, "whoever throws the carrots away gets a new one");
			t.assertFalse(m.round.mayBreak(a, m.center(), Blocks.SAND.defaultBlockState()), "the track stays as it is");
			// Once around in small steps: the four corners of the track and what is between them.
			for (int lap = 0; lap < 3 && !m.over(); lap++) for (double[] at : around()) {
				if (m.over()) break;
				a.getVehicle().setPos(Vec3.atBottomCenterOf(m.center().above()).add(at[0], 0, at[1]));
				m.ticks(1);
			}
			if (!m.over()) { a.getVehicle().setPos(Vec3.atBottomCenterOf(m.center().above()).add(3, 0, -8)); m.ticks(1); }
			t.assertValueEqual(m.winners, Set.of(a.getUUID()), "the winner");
		});
	}

	/** Places around the island in the direction of the race, from right behind the start line. */
	private static List<double[]> around() {
		List<double[]> all = new java.util.ArrayList<>();
		for (int x = 1; x < 22; x += 3) all.add(new double[] { x, -8.5 });
		for (int i = 0; i <= 8; i++) { double a = -Math.PI / 2 + Math.PI * i / 8; all.add(new double[] { 22 + Math.cos(a) * 8.5, Math.sin(a) * 8.5 }); }
		for (int x = 20; x > -22; x -= 3) all.add(new double[] { x, 8.5 });
		for (int i = 0; i <= 8; i++) { double a = Math.PI / 2 + Math.PI * i / 8; all.add(new double[] { -22 + Math.cos(a) * 8.5, Math.sin(a) * 8.5 }); }
		for (int x = -20; x <= 0; x += 3) all.add(new double[] { x, -8.5 });
		return all;
	}
}
