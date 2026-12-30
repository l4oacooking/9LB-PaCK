package dev.season.test.look;

import com.mojang.blaze3d.platform.InputConstants;
import dev.season.Season;
import dev.season.api.Money;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.client.phone.PhoneApps;
import dev.season.client.ui.Btn;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Opens the phone, every app, every button in it, every block and every item, and takes a picture of each. Whoever starts it has to look at the pictures. */
public class LookAround implements FabricClientGameTest {
	private static final int GROUND = -60;
	private int number;
	private final List<String> wrong = new ArrayList<>();

	private void shot(ClientGameTestContext t, String name) { t.takeScreenshot(TestScreenshotOptions.of("%03d_%s".formatted(number++, name.toLowerCase().replaceAll("[^a-z0-9]+", "_"))).disableCounterPrefix()); }
	private static void server(TestSingleplayerContext w, Consumer<ServerPlayer> what) { w.getServer().runOnServer(s -> what.accept(s.getPlayerList().getPlayers().getFirst())); }
	private static void close(ClientGameTestContext t) { t.setScreen(() -> null); t.waitTicks(3); }
	private static Screen screen(ClientGameTestContext t) { return t.computeOnClient(mc -> mc.screen); }

	/** One thing that breaks is written down, and the others still get their picture. */
	private void look(String name, Runnable what) {
		try { what.run(); } catch (Throwable e) { wrong.add(name + ": " + e); Season.LOG.error("Looking at {} went wrong", name, e); }
	}

	@Override public void runTest(ClientGameTestContext t) {
		if (Panorama.wanted()) return;
		t.runOnClient(mc -> mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
		t.getInput().resizeWindow(1280, 720);
		// With -Dseason.pack it looks at what the other mods of the pack change, in a world or on the server with this address, see tools/dev/real-server.cjs.
		// SEASON_LOOK=update: a new version is waiting at the address in -Dseason.updates. Pressing the button ends the game, tools/dev/update-test.cjs looks at the files afterwards.
		if ("update".equals(System.getenv("SEASON_LOOK"))) { update(t); return; }
		String pack = System.getProperty("season.pack");
		if (pack != null) {
			start(t);
			if ("start".equals(System.getenv("SEASON_LOOK"))) { if (!wrong.isEmpty()) throw new AssertionError(String.join("\n", wrong)); return; }
			if (pack.contains(":")) join(t, pack);
			else try (var world = t.worldBuilder().create()) { world.getClientWorld().waitForChunksRender(); pack(t, world.getServer()); }
			if (!wrong.isEmpty()) throw new AssertionError(wrong.size() + " things went wrong:\n" + String.join("\n", wrong));
			return;
		}
		start(t);
		// SEASON_LOOK=start: only the menus before a world.
		if ("start".equals(System.getenv("SEASON_LOOK"))) { if (!wrong.isEmpty()) throw new AssertionError(String.join("\n", wrong)); return; }
		try (TestSingleplayerContext w = t.worldBuilder().create()) {
			w.getClientWorld().waitForChunksRender();
			t.waitTicks(20);
			shot(t, "first join");
			for (String s : List.of("time set 6000", "gamerule send_command_feedback false", "gamerule spawn_mobs false", "gamerule advance_time false", "gamemode survival @p")) w.getServer().runCommand(s);
			server(w, p -> {
				Money.earn(p.level().getServer(), p.getUUID(), 4321, Money.Source.BANK, "Sold 64 Iron Ingot");
				News.publish(p.level().getServer(), "A headline that is a little longer than usual", "And a story below it that goes on over a few lines, so that one can see how the paper looks with it.", new ItemStack(Items.GOLD_INGOT));
				Notify.send(p, "workers", "Your worker waits", "The chest is full. Your Oak Log is waiting at 120, 64, -300, and nothing more is dug until there is room in it.");
				for (Item i : List.of(Items.IRON_INGOT, Items.OAK_LOG, Items.WHEAT)) p.getInventory().add(new ItemStack(i, 64));
			});
			t.waitTicks(20);
			shot(t, "long notification");
			look("phone", () -> { t.getInput().pressKey(InputConstants.KEY_U); t.waitTicks(10); shot(t, "phone"); });
			close(t);
			look("phone in the pockets", () -> phonePlace(t, w));
			close(t);
			for (String app : List.of("bank", "market", "jobs", "missions", "bounties", "tournaments", "races", "concerts", "contests", "news", "museum", "home")) look("app " + app, () -> pages(t, app));
			t.waitTicks(100);
			blocks(t, w);
			items(t, w);
			mobs(t, w);
			// The smallest window most people have: nothing may be cut.
			t.getInput().resizeWindow(854, 480);
			t.waitTicks(5);
			for (String app : List.of("bank", "tournaments", "contests", "concerts")) look("small " + app, () -> { open(t, app); shot(t, "small " + app); });
			close(t);
		}
		if (!wrong.isEmpty()) throw new AssertionError(wrong.size() + " things went wrong:\n" + String.join("\n", wrong));
	}

	/** Its place beside the hotbar and in the inventory, and that a click there opens it. */
	private void phonePlace(ClientGameTestContext t, TestSingleplayerContext w) {
		server(w, p -> p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD)));
		t.waitTicks(10);
		shot(t, "hotbar with shield");
		t.getInput().pressKey(InputConstants.KEY_E);
		t.waitTicks(10);
		int[] at = t.computeOnClient(c -> net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(c.screen).stream().filter(b -> b.getMessage().getString().equals("Phone")).findFirst().map(b -> new int[] { b.getX() + 9, b.getY() + 9, c.getWindow().getGuiScale() }).orElse(null));
		if (at == null) { shot(t, "inventory without phone"); throw new AssertionError("no phone in the inventory"); }
		t.getInput().setCursorPos(at[0] * at[2], at[1] * at[2]);
		t.waitTicks(15);
		shot(t, "inventory with phone");
		t.getInput().pressMouse(0);
		t.waitTicks(10);
		shot(t, "phone out of the inventory");
		if (!t.computeOnClient(c -> c.screen instanceof dev.season.client.phone.HomeScreen)) throw new AssertionError("the click did not open the phone");
		server(w, p -> { p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY); if (p.containerMenu != p.inventoryMenu) throw new AssertionError("the inventory is still open"); });
	}

	private void update(ClientGameTestContext t) {
		t.waitFor(mc -> mc.screen != null && mc.screen.getClass().getSimpleName().equals("UpdateScreen"), 20 * 60);
		for (int[] size : new int[][] { { 1280, 720 }, { 640, 480 } }) { t.getInput().resizeWindow(size[0], size[1]); t.waitTicks(5); shot(t, "update " + size[0]); }
		t.runOnClient(mc -> net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(mc.screen).stream().filter(x -> x.getMessage().getString().equals("Update now")).map(Btn.class::cast).findFirst().orElseThrow().onPress(null));
		// The test has to end there.
		t.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
	}

	private void pack(ClientGameTestContext t, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
		t.waitTicks(40);
		shot(t, "joined");
		t.waitTicks(60);
		shot(t, "joined later");
		look("phone", () -> { t.getInput().pressKey(InputConstants.KEY_U); t.waitTicks(15); shot(t, "phone"); if (screen(t) == null) throw new AssertionError("U opened nothing"); });
		for (String app : List.of("bank", "market", "jobs", "missions", "bounties", "tournaments", "races", "concerts", "contests", "news", "museum", "home")) look("app " + app, () -> { open(t, app); shot(t, app); });
		close(t);
		look("inventory", () -> {
			for (String s : List.of("season:bank_counter", "season:market_display", "season:museum_desk", "minecraft:iron_ingot 64")) server.runCommand("give @a " + s);
			t.runOnClient(c -> c.setScreen(new InventoryScreen(c.player)));
			t.waitTicks(20);
			shot(t, "inventory");
		});
		close(t);
		// What the other mods put on their keys.
		for (var key : java.util.Map.of("voice chat", InputConstants.KEY_V, "map", InputConstants.KEY_COMMA, "right shift", InputConstants.KEY_RSHIFT, "catch", InputConstants.KEY_B).entrySet())
			look(key.getKey(), () -> { t.getInput().pressKey(key.getValue()); t.waitTicks(20); shot(t, "key " + key.getKey()); close(t); });
	}

	/** The start screen in several sizes, and what its rows open when somebody clicks on them. */
	private void start(ClientGameTestContext t) {
		java.util.function.Supplier<Screen> title = net.minecraft.client.gui.screens.TitleScreen::new;
		net.minecraft.client.Options options = t.computeOnClient(mc -> mc.options);
		t.waitTicks(60);
		look("only our yellow lines", () -> {
			long others = t.<Long, RuntimeException>computeOnClient(mc -> { try (var in = mc.getResourceManager().openAsReader(net.minecraft.resources.Identifier.fromNamespaceAndPath("axolotlclient", "texts/splashes.txt"))) { return in.lines().count(); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); } });
			if (others > 0) throw new AssertionError(others + " lines of another mod");
		});
		int scale = t.computeOnClient(mc -> mc.options.guiScale().get());
		for (int[] size : new int[][] { { 1280, 720, 0 }, { 1920, 1080, 4 }, { 1920, 1080, 2 }, { 1024, 768, 3 }, { 640, 480, 2 } }) look("start screen " + size[0], () -> {
			t.getInput().resizeWindow(size[0], size[1]);
			t.runOnClient(mc -> { mc.options.guiScale().set(size[2]); mc.resizeDisplay(); });
			t.setScreen(title);
			t.waitTicks(10);
			shot(t, "start " + size[0] + " scale " + size[2]);
		});
		t.getInput().resizeWindow(1280, 720);
		t.runOnClient(mc -> { mc.options.guiScale().set(scale); mc.resizeDisplay(); });
		java.util.Map<String, List<Class<?>>> rows = Map.of("menu.singleplayer", List.of(net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class, net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.class),
			"menu.multiplayer", List.of(net.minecraft.client.gui.screens.multiplayer.SafetyScreen.class, net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class), "menu.options", List.of(net.minecraft.client.gui.screens.options.OptionsScreen.class));
		rows.forEach((row, opens) -> look("row " + row, () -> {
			t.setScreen(title);
			t.waitTicks(5);
			double[] at = t.computeOnClient(mc -> net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(mc.screen).stream().filter(b -> b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents c && c.getKey().equals(row)).findFirst()
				.map(b -> new double[] { (b.getX() + b.getWidth() / 2.0) * mc.getWindow().getGuiScale(), (b.getY() + b.getHeight() / 2.0) * mc.getWindow().getGuiScale() }).orElseThrow(() -> new AssertionError("no such row")));
			t.getInput().setCursorPos(at[0], at[1]);
			t.waitTicks(8);
			shot(t, "mouse on " + row);
			t.getInput().pressMouse(0);
			t.waitTicks(8);
			Screen now = screen(t);
			if (opens.stream().noneMatch(c -> c.isInstance(now))) throw new AssertionError("a click opened " + now);
			shot(t, "opened by " + row);
		}));
		t.getInput().setCursorPos(0, 0);
		java.util.Map<String, java.util.function.Function<Screen, Screen>> more = new java.util.LinkedHashMap<>();
		more.put("video settings", back -> new net.minecraft.client.gui.screens.options.VideoSettingsScreen(back, net.minecraft.client.Minecraft.getInstance(), options));
		more.put("server list", net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen::new);
		more.put("language", back -> new net.minecraft.client.gui.screens.options.LanguageSelectScreen(back, options, net.minecraft.client.Minecraft.getInstance().getLanguageManager()));
		more.forEach((name, make) -> look(name, () -> { t.setScreen(() -> make.apply(title.get())); t.waitTicks(10); shot(t, name); }));
		// Sodium's, which players see instead. Only with the pack's mods. Ours is left out where Cubes Without Borders does the borderless window, see Borderless.possible().
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("sodium")) for (String page : net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cwb") ? java.util.List.of("sodium") : java.util.List.of("sodium", "season")) look("video settings of " + page, () -> { t.setScreen(() -> sodium(title.get(), page)); t.waitTicks(10); shot(t, "video settings of " + page); });
		t.setScreen(title);
		t.waitTicks(3);
	}

	/** Another program does not wait for this one, so real time counts here and not ticks. */
	private static boolean wait(ClientGameTestContext t, double seconds, java.util.function.BooleanSupplier until) {
		long end = System.nanoTime() + (long) (seconds * 1e9);
		while (System.nanoTime() < end) { if (t.computeOnClient(mc -> until.getAsBoolean())) return true; t.waitTick(); }
		return false;
	}
	private static void wait(ClientGameTestContext t, double seconds) { wait(t, seconds, () -> false); }

	private void join(ClientGameTestContext t, String host) {
		net.minecraft.client.Minecraft mc = t.computeOnClient(c -> c);
		t.setScreen(() -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(new net.minecraft.client.gui.screens.TitleScreen()));
		wait(t, 1);
		shot(t, "server list");
		t.runOnClient(c -> net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), c, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(host),
			new net.minecraft.client.multiplayer.ServerData("Test", host, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null));
		if (!wait(t, 60, () -> mc.player != null && mc.level != null && mc.screen == null)) { shot(t, "not joined"); throw new AssertionError("The server did not let us in"); }
		wait(t, 5);
		shot(t, "joined");
		for (String app : List.of("bank", "market", "jobs", "missions", "bounties", "tournaments", "races", "concerts", "contests", "news", "museum", "home")) look("app " + app, () -> { t.runOnClient(c -> c.setScreen(PhoneApps.get(app).open().get())); wait(t, .8); shot(t, app); });
		close(t);
		look("selling", () -> {
			if (!wait(t, 10, () -> mc.player.getInventory().contains(new ItemStack(Items.IRON_INGOT)))) throw new AssertionError("no iron from the server");
			t.runOnClient(c -> { for (int i = 0; i < 9; i++) if (BuiltInRegistries.ITEM.getKey(c.player.getInventory().getItem(i).getItem()).getPath().equals("bank_counter")) c.player.getInventory().setSelectedSlot(i); c.player.setXRot(50); });
			wait(t, .5);
			t.getInput().pressKey(o -> o.keyUse);
			wait(t, 1);
			shot(t, "counter placed");
			t.runOnClient(c -> c.player.getInventory().setSelectedSlot(8));
			wait(t, .3);
			t.getInput().pressKey(o -> o.keyUse);
			if (!wait(t, 5, () -> mc.screen != null)) throw new AssertionError("the counter did not open");
			wait(t, 1);
			shot(t, "counter open");
			t.runOnClient(c -> { for (var b : c.screen.children()) if (b instanceof Btn sell && sell.getMessage().getString().startsWith("Sell")) { c.screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(sell.getX() + 2, sell.getY() + 2, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false); return; } });
			wait(t, 1.5);
			shot(t, "sold");
			if (t.computeOnClient(c -> c.player.getInventory().contains(new ItemStack(Items.IRON_INGOT)))) throw new AssertionError("the iron is still there");
		});
		close(t);
		look("pause", () -> { t.runOnClient(c -> c.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true))); wait(t, .7); shot(t, "pause"); });
		close(t);
		t.runOnClient(c -> { c.disconnectFromWorld(net.minecraft.network.chat.Component.literal("Test over")); c.setScreen(new net.minecraft.client.gui.screens.TitleScreen()); });
		wait(t, 2);
	}

	private static void open(ClientGameTestContext t, String app) {
		if (t.computeOnClient(mc -> PhoneApps.get(app)) == null) throw new AssertionError("no such app");
		t.runOnClient(mc -> mc.setScreen(PhoneApps.get(app).open().get()));
		t.waitTicks(12);
	}

	private static List<String> buttons(ClientGameTestContext t) {
		return t.computeOnClient(mc -> mc.screen == null ? List.<String>of() : mc.screen.children().stream().filter(c -> c instanceof Btn b && b.active && b.visible && !b.getMessage().getString().equals("<")).map(c -> ((Btn) c).getMessage().getString()).distinct().toList());
	}

	/** The app, and then what every button on its first page does. */
	private void pages(ClientGameTestContext t, String app) {
		open(t, app);
		shot(t, app);
		for (String label : buttons(t).stream().limit(8).toList()) {
			open(t, app);
			boolean pressed = t.computeOnClient(mc -> {
				if (mc.screen == null) return false;
				for (var c : mc.screen.children()) if (c instanceof Btn b && b.getMessage().getString().equals(label)) { mc.screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(b.getX() + 2, b.getY() + 2, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false); return true; }
				return false;
			});
			if (!pressed) continue;
			t.waitTicks(8);
			shot(t, app + " " + label);
		}
		close(t);
	}

	private void blocks(ClientGameTestContext t, TestSingleplayerContext w) {
		List<Block> all = BuiltInRegistries.BLOCK.stream().filter(b -> BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals(Season.ID)).toList();
		for (int i = 0; i < all.size(); i++) {
			Block b = all.get(i);
			String name = BuiltInRegistries.BLOCK.getKey(b).getPath();
			BlockPos at = new BlockPos(20 + i * 7, GROUND, 20);
			look("block " + name, () -> {
				close(t);
				server(w, p -> {
					// Things that hang need a wall; the others do not mind it.
					for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) p.level().setBlock(at.offset(x, y, -1), net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
					p.teleportTo(p.level(), at.getX() + .5, GROUND, at.getZ() + 2.6, java.util.Set.of(), 180, 18, false);
					p.getInventory().setItem(0, b.asItem() == Items.AIR ? ItemStack.EMPTY : new ItemStack(b));
					p.getInventory().setSelectedSlot(0);
				});
				t.waitTicks(6);
				// Placed by hand like a player does, against the wall or on the floor. What does not work that way is put there.
				t.getInput().pressKey(o -> o.keyUse);
				t.waitTicks(6);
				server(w, p -> {
					boolean there = BlockPos.betweenClosedStream(at.offset(-2, 0, -2), at.offset(2, 3, 2)).anyMatch(q -> p.level().getBlockState(q).is(b));
					if (there) return;
					BlockState s = b.defaultBlockState();
					if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
					p.level().setBlock(at, s, 3);
				});
				t.waitTicks(4);
				if (screen(t) != null) { shot(t, "block " + name + " placed"); close(t); }
				shot(t, "block " + name);
				server(w, p -> p.getInventory().setItem(0, ItemStack.EMPTY));
				t.waitTicks(3);
				t.getInput().pressKey(o -> o.keyUse);
				t.waitTicks(12);
				if (screen(t) != null) shot(t, "block " + name + " menu");
				close(t);
			});
		}
	}

	private void items(ClientGameTestContext t, TestSingleplayerContext w) {
		look("items", () -> {
			List<Item> all = BuiltInRegistries.ITEM.stream().filter(i -> BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(Season.ID) && !(i instanceof BlockItem)).toList();
			server(w, p -> { p.getInventory().clearContent(); for (int i = 0; i < Math.min(36, all.size()); i++) p.getInventory().setItem(i, new ItemStack(all.get(i))); });
			t.waitTicks(5);
			t.runOnClient(mc -> mc.setScreen(new InventoryScreen(mc.player)));
			t.waitTicks(5);
			shot(t, "all items");
			close(t);
			for (int i = 0; i < Math.min(9, all.size()); i++) {
				int slot = i;
				server(w, p -> p.getInventory().setSelectedSlot(slot));
				t.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slot));
				t.waitTicks(8);
				shot(t, "holding " + BuiltInRegistries.ITEM.getKey(all.get(slot)).getPath());
			}
		});
	}

	private void mobs(ClientGameTestContext t, TestSingleplayerContext w) {
		look("creatures", () -> {
			BlockPos at = new BlockPos(0, GROUND, 60);
			server(w, p -> {
				p.getInventory().clearContent();
				int x = 0;
				for (var type : BuiltInRegistries.ENTITY_TYPE) if (BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals(Season.ID)) {
					var e = type.create(p.level(), EntitySpawnReason.COMMAND);
					if (e == null) continue;
					e.snapTo(at.getX() + x * 2.2 + .5, GROUND, at.getZ() + .5, 0, 0);
					p.level().addFreshEntity(e);
					x++;
				}
				p.teleportTo(p.level(), at.getX() + x * 1.1 - .6, GROUND, at.getZ() + 3 + x, java.util.Set.of(), 180, 12, false);
			});
			t.waitTicks(15);
			shot(t, "creatures");
		});
	}

	/** Sodium's video settings, opened at the first page of a mod. Without its code, because the tests are built without it. */
	private static Screen sodium(Screen back, String mod) {
		try {
			Object config = Class.forName("net.caffeinemc.mods.sodium.client.config.ConfigManager").getField("CONFIG").get(null), page = null;
			for (Object o : (java.util.List<?>) config.getClass().getMethod("getModOptions").invoke(config)) if (mod.equals(o.getClass().getMethod("configId").invoke(o))) page = ((java.util.List<?>) o.getClass().getMethod("pages").invoke(o)).getFirst();
			if (page == null) throw new IllegalStateException(mod + " has no page in the video settings");
			for (var m : Class.forName("net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen").getMethods()) if (m.getName().equals("createScreen") && m.getParameterCount() == 2) return (Screen) m.invoke(null, back, page);
			throw new IllegalStateException("Sodium opens its settings in another way now");
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
}
