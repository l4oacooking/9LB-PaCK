package dev.season.test.core;

import com.mojang.serialization.Codec;
import dev.season.Season;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.api.Players;
import dev.season.api.Reopened;
import dev.season.api.Store;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/** What all parts rely on. */
public class CoreTest {
	private static ServerPlayer player(GameTestHelper t) {
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		// In creative mode Minecraft lets things disappear that do not fit.
		p.setGameMode(GameType.SURVIVAL);
		p.getInventory().clearContent();
		return p;
	}
	private static int count(ServerPlayer p) { int n = 0; for (ItemStack s : p.getInventory()) if (s.is(Items.GOLD_INGOT)) n += s.getCount(); return n; }

	@GameTest(maxTicks = 200) public void whatDoesNotFitWaitsAndNeverFalls(GameTestHelper t) {
		ServerPlayer p = player(t);
		MinecraftServer server = p.level().getServer();
		for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
		p.getInventory().setItem(7, new ItemStack(Items.GOLD_INGOT, 60));
		Give.to(p, new ItemStack(Items.GOLD_INGOT, 64));
		Give.to(server, p.getUUID(), new ItemStack(Items.GOLD_INGOT, 36));
		t.assertValueEqual(count(p), 64, Component.literal("what fits"));
		t.assertValueEqual(Give.waiting(server, p.getUUID()), 96, Component.literal("what waits"));
		t.assertTrue(p.level().getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(8)).isEmpty(), Component.literal("nothing lies on the ground"));
		t.runAfterDelay(45, () -> {
			t.assertValueEqual(Give.waiting(server, p.getUUID()), 96, Component.literal("still waits"));
			p.getInventory().setItem(3, ItemStack.EMPTY);
		});
		t.runAfterDelay(90, () -> {
			t.assertValueEqual(count(p), 128, Component.literal("one more stack"));
			t.assertValueEqual(Give.waiting(server, p.getUUID()), 32, Component.literal("the rest waits"));
			p.getInventory().setItem(4, ItemStack.EMPTY);
		});
		t.runAfterDelay(135, () -> {
			t.assertValueEqual(count(p), 160, Component.literal("everything, once"));
			t.assertValueEqual(Give.waiting(server, p.getUUID()), 0, Component.literal("nothing waits"));
			server.getPlayerList().remove(p);
			t.succeed();
		});
	}

	@GameTest public void aBrokenFileComesBackFromTheCopy(GameTestHelper t) throws IOException {
		MinecraftServer server = t.getLevel().getServer();
		Store<Long> store = new Store<>("core_test", Codec.LONG, () -> 0L);
		store.set(server, 1234L);
		Path file = Reopened.folder(server).resolve("season_core_test.dat"), fresh = file.resolveSibling("season_core_test.dat.new");
		// Left over from a power cut. It only goes away if the mod does the writing, not Minecraft.
		Files.createDirectories(file.getParent());
		Files.write(fresh, new byte[] { 1 });
		server.overworld().getDataStorage().saveAndJoin();
		t.assertTrue(Files.exists(file) && !Files.exists(fresh), Component.literal("written in one step"));
		t.assertValueEqual(Reopened.read(server, store), 1234L, Component.literal("what was saved"));
		Reopened.copy(server);
		// A power cut in the middle of writing.
		Files.write(file, Arrays.copyOf(Files.readAllBytes(file), 9));
		t.assertValueEqual(Reopened.read(server, store), 1234L, Component.literal("from the copy"));
		Files.delete(file);
		t.assertValueEqual(Reopened.read(server, store), 0L, Component.literal("a new world starts with nothing"));
		t.succeed();
	}

	@GameTest public void whoJoinsIsReallyThere(GameTestHelper t) {
		boolean[] there = { false };
		UUID[] who = { null };
		Players.onFirstJoin(p -> { if (who[0] == null) { who[0] = p.getUUID(); there[0] = Players.online(p.level().getServer(), p.getUUID()) == p; } });
		ServerPlayer p = t.makeMockServerPlayerInLevel();
		t.assertTrue(p.getUUID().equals(who[0]) && there[0], Component.literal("in the list of players while the parts are told"));
		t.assertTrue(p.getInventory().isEmpty(), Component.literal("starts with empty pockets"));
		// From a world in which the phone was still a thing to carry.
		p.getInventory().setItem(4, new ItemStack(Season.PHONE));
		p.getInventory().setItem(5, new ItemStack(Items.STONE, 3));
		p.getInventory().tick();
		t.assertTrue(p.getInventory().getItem(4).isEmpty() && p.getInventory().getItem(5).getCount() == 3, Component.literal("only the old phone leaves the pockets"));
		p.level().getServer().getPlayerList().remove(p);
		t.succeed();
	}

	@GameTest public void moneyIsNeverMadeByMovingIt(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		UUID a = UUID.randomUUID(), b = UUID.randomUUID();
		t.assertTrue(!Money.pay(server, a, b, Money.START + 1, Money.Source.GIFT, "", ""), Component.literal("more than there is"));
		t.assertTrue(!Money.pay(server, a, b, -5, Money.Source.GIFT, "", "") && !Money.pay(server, a, a, 5, Money.Source.GIFT, "", ""), Component.literal("nonsense"));
		t.assertValueEqual(Money.payOut(server, a, b, 40, Money.Source.SHOP, "", ""), 40L, Component.literal("arrived"));
		t.assertValueEqual(Money.balance(server, a) + Money.balance(server, b), 2 * Money.START, Component.literal("together"));
		t.succeed();
	}
}
