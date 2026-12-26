package dev.season.test.look;

import com.mojang.datafixers.util.Pair;
import dev.season.Season;
import dev.season.market.Group;
import dev.season.market.LicenceDesk;
import dev.season.market.Market;
import dev.season.market.MarketNet;
import dev.season.market.StallEntity;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Builds a small market in a village and photographs it all around, for the background of the start screen. Only runs with SEASON_LOOK=panorama; the pictures are put into the mod by hand. */
public class Panorama implements FabricClientGameTest {
	static boolean wanted() { return "panorama".equals(System.getenv("SEASON_LOOK")); }

	private BlockPos middle;

	@Override public void runTest(ClientGameTestContext t) {
		if (!wanted()) return;
		t.runOnClient(mc -> { mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0); mc.options.renderDistance().set(10); mc.options.hideGui = true; });
		try (TestSingleplayerContext w = t.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> { s.setSeed(System.getenv().getOrDefault("SEASON_SEED", "9LB PaCK")); s.setGameMode(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode.CREATIVE); }).create()) {
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				ServerLevel level = p.level();
				middle = nicest(level);
				for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.getChunk((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z);
				BlockPos bell = BlockPos.findClosestMatch(new BlockPos(middle.getX(), level.getHeight(Heightmap.Types.WORLD_SURFACE, middle.getX(), middle.getZ()), middle.getZ()), 40, 20, b -> level.getBlockState(b).is(Blocks.BELL)).orElse(null);
				if (bell != null) middle = bell;
				middle = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle.offset(3, 0, 9));
				Season.LOG.info("Panorama at {}", middle);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				p.teleportTo(level, middle.getX() + .5, middle.getY() + 3.4, middle.getZ() + .5, Set.of(), 0, 0, false);
			});
			for (String s : List.of("gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "weather clear", "time set 6000")) w.getServer().runCommand(s);
			t.waitTicks(60);
			w.getServer().runOnServer(server -> build(server.getPlayerList().getPlayers().getFirst()));
			t.waitTicks(100);
			drawn(t, w);
			// Nobody right in front of the camera.
			w.getServer().runCommand("execute as @a at @s as @e[type=!player,type=!season:events_cart,distance=..7] at @s run tp @s ~ ~-60 ~");
			w.getServer().runCommand("tick freeze");
			// The first round makes the game draw the land in every direction, only the second one is complete.
			for (int time : new int[] { 12800, 12850 }) {
				w.getServer().runCommand("time set " + time);
				t.waitTicks(40);
				t.takeScreenshot("panorama_" + time);
				t.runOnClient(mc -> {
					Path to = mc.gameDirectory.toPath().resolve("panorama_" + time);
					try { Files.createDirectories(to.resolve("screenshots")); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
					mc.grabPanoramixScreenshot(to.toFile());
				});
				t.waitTicks(40);
			}
		}
	}

	/** Far chunks may be missing in the end; that is better than no picture. */
	private static void drawn(ClientGameTestContext t, TestSingleplayerContext w) { try { w.getClientWorld().waitForChunksRender(false, 700); } catch (AssertionError late) { Season.LOG.info("Not everything is drawn: {}", late.getMessage()); } }

	/** Of the villages in reach the one on the flattest ground, with some hills far behind it. Only calculates, builds no chunk for it. */
	private static BlockPos nicest(ServerLevel level) {
		var gen = level.getChunkSource().getGenerator();
		var villages = HolderSet.direct(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_PLAINS));
		java.util.Map<BlockPos, Double> found = new java.util.HashMap<>();
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			Pair<BlockPos, ?> v = gen.findNearestMapStructure(level, villages, new BlockPos(x * 1200, 70, z * 1200), 2, false);
			if (v == null || found.containsKey(v.getFirst())) continue;
			BlockPos at = v.getFirst();
			double here = height(level, at.getX(), at.getZ()), near = 0, far = 0;
			for (int a = 0; a < 16; a++) for (int r : new int[] { 10, 20, 32, 110 }) {
				double h = height(level, at.getX() + (int) (Math.cos(a * Math.PI / 8) * r), at.getZ() + (int) (Math.sin(a * Math.PI / 8) * r));
				if (r < 100) near += Math.abs(h - here) / 48 + (h < 63 ? .2 : 0); else far += Math.min(20, Math.abs(h - here)) / 16;
			}
			found.put(at, near - far * .1);
		}
		found.entrySet().stream().sorted(java.util.Map.Entry.comparingByValue()).limit(5).forEach(e -> Season.LOG.info("Village {}: {}", e.getKey(), e.getValue()));
		return found.entrySet().stream().min(java.util.Map.Entry.comparingByValue()).orElseThrow().getKey();
	}
	private static int height(ServerLevel level, int x, int z) { return level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState()); }

	private void build(ServerPlayer p) {
		ServerLevel level = p.level();
		// The first licence is free, and stalls without one say "Closed".
		Season.LOG.info("Licence: {}", LicenceDesk.act(p, new MarketNet.Paper(MarketNet.Act.TAKE, Group.FOOD, 0, java.util.Optional.empty())));
		List<String> around = List.of("market_stall", "bank_counter", "market_stall", "contests_cup", "market_stall", "concert_poster", "market_stall", "museum_case", "races_board", "market_stall", "ticket_gate");
		ItemStack[] goods = { new ItemStack(Items.GOLDEN_CARROT, 64), new ItemStack(Items.BREAD, 64), new ItemStack(Items.APPLE, 32), new ItemStack(Items.PUMPKIN_PIE, 32), new ItemStack(Items.MELON_SLICE, 40) };
		int stall = 0;
		for (int i = 0; i < around.size(); i++) {
			double angle = Math.PI * 2 * i / around.size(), far = i % 2 == 0 ? 6.5 : 7.5;
			BlockPos at = ground(level, (int) Math.round(middle.getX() + Math.sin(angle) * far), (int) Math.round(middle.getZ() + Math.cos(angle) * far));
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Season.ID, around.get(i)));
			// The player looks from the middle to the outside, so the fronts look at the middle.
			p.setYRot((float) -Math.toDegrees(angle));
			boolean hangs = around.get(i).equals("concert_poster");
			Direction out = Direction.getApproximateNearest(Math.sin(angle), 0, Math.cos(angle));
			if (hangs) for (int y = 0; y < 3; y++) for (int s = -1; s <= 1; s++) level.setBlock(at.relative(out).relative(out.getClockWise(), s).above(y), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
			if (around.get(i).equals("contests_cup")) { level.setBlock(at, Blocks.BARREL.defaultBlockState(), 3); at = at.above(); }
			ItemStack stack = new ItemStack(item);
			p.setItemInHand(InteractionHand.MAIN_HAND, stack);
			BlockPos on = hangs ? at.relative(out).above() : at.below();
			stack.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on), hangs ? out.getOpposite() : Direction.UP, on, false)));
			for (BlockPos b : List.of(at, at.above())) if (level.getBlockState(b).is(Market.STALL) && level.getBlockEntity(b) instanceof StallEntity be) {
				be.stock().setItem(0, goods[stall].copy());
				// Close enough to use it, and back.
				Vec3 was = p.position();
				p.setPos(was.lerp(Vec3.atBottomCenterOf(b), .7));
				level.getBlockState(b).useWithoutItem(level, p, new BlockHitResult(Vec3.atCenterOf(b), Direction.UP, b, false));
				Season.LOG.info("Stall {}: {}", stall, dev.season.market.Stalls.price(p, 1, 5 + stall * 20));
				p.closeContainer();
				p.setPos(was);
				stall++;
			}
			// A lamp between two of them.
			double half = Math.PI * 2 * (i + .5) / around.size();
			BlockPos lamp = ground(level, (int) Math.round(middle.getX() + Math.sin(half) * 8.5), (int) Math.round(middle.getZ() + Math.cos(half) * 8.5));
			for (int y = 0; y < 3; y++) level.setBlock(lamp.above(y), Blocks.SPRUCE_FENCE.defaultBlockState(), 3);
			level.setBlock(lamp.above(3), Blocks.LANTERN.defaultBlockState(), 3);
		}
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		var cart = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath(Season.ID, "events_cart")).create(level, EntitySpawnReason.COMMAND);
		BlockPos road = ground(level, middle.getX() + 12, middle.getZ() - 5);
		if (cart != null) { cart.snapTo(road.getX() + .5, road.getY(), road.getZ() + .5, 60, 0); level.addFreshEntity(cart); }
		p.setYRot(0);
		p.setXRot(0);
	}

	/** The first free block above the ground, on something firm and with room above it. */
	private BlockPos ground(ServerLevel level, int x, int z) {
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		y = Math.max(middle.getY() - 1, Math.min(middle.getY() + 1, y));
		BlockPos at = new BlockPos(x, y, z);
		for (int d = 1; d < 5; d++) if (!level.getBlockState(at.below(d)).isSolidRender()) level.setBlock(at.below(d), d == 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState(), 3);
		for (int u = 0; u < 4; u++) level.setBlock(at.above(u), Blocks.AIR.defaultBlockState(), 3);
		return at;
	}
}
