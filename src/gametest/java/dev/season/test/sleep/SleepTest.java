package dev.season.test.sleep;

import dev.season.sleep.Sleep;
import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.gamerules.GameRules;

/** One night after the other in one test, because there is only one sky for all. */
public class SleepTest {
	private static final long MIDNIGHT = 18_000, DAY = 24_000;

	private final List<Runnable> steps = new ArrayList<>();
	private final List<Integer> waits = new ArrayList<>();
	private GameTestHelper t;
	private ServerLevel level;
	private MinecraftServer server;
	private ServerPlayer anna, ben;
	private BlockPos bed;
	private long evening;
	private List<Packet<?>> toAnna, toBen;

	@GameTest(maxTicks = 4000) public void onePlayerInBedIsEnoughUnlessSomebodySaysNo(GameTestHelper test) {
		t = test;
		level = t.getLevel();
		server = level.getServer();
		boolean moved = level.getGameRules().get(GameRules.ADVANCE_TIME), weather = level.getGameRules().get(GameRules.ADVANCE_WEATHER);
		long before = level.getDayTime();
		level.getGameRules().set(GameRules.ADVANCE_TIME, true, server);
		anna = t.makeMockServerPlayerInLevel();
		ben = t.makeMockServerPlayerInLevel();
		BlockPos foot = t.absolutePos(new BlockPos(3, 1, 4));
		bed = foot.north();
		int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
		level.setBlock(foot, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT), quiet);
		level.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD), quiet);

		// Nobody says anything.
		night();
		then(0, this::toBed);
		then(3, () -> {
			String asked = chat(toBen);
			check(asked.contains("is in bed. Skipping the night in 5 seconds.") && asked.contains("[Keep the night] or type no"), "Ben is asked: " + asked);
			check(buttons(toBen).equals(List.of("/" + Sleep.COMMAND)), "with a button: " + buttons(toBen));
			check(toBen.stream().anyMatch(ClientboundSoundPacket.class::isInstance), "and hears it");
			check(buttons(toAnna).isEmpty(), "whoever sleeps is not asked");
			check(bar(toBen).contains("Skipping the night in 5") && bar(toAnna).contains("Skipping the night in 5"), "both see the seconds: " + bar(toBen));
		});
		then(90, () -> check(anna.isSleeping() && !morning(), "not before the 5 seconds are over"));
		then(10, () -> {
			check(morning() && !anna.isSleeping(), "it is morning and everybody is up");
			check(level.getDayTime() % DAY < 20, "right at sunrise: " + level.getDayTime() % DAY);
			check(buttons(toBen).isEmpty() && bar(toBen).contains("Good morning!"), "asked once, then a good morning: " + bar(toBen));
		});

		// The button, in the last second.
		night();
		then(0, this::toBed);
		then(95, () -> server.getCommands().performPrefixedCommand(ben.createCommandSourceStack(), buttons(toBen).getFirst()));
		then(3, () -> {
			check(!morning() && !anna.isSleeping(), "the night stays and Anna is up");
			check(chat(toAnna).contains("wants to keep the night"), "Anna is told: " + chat(toAnna));
			check(bar(toAnna).contains("Ask again in 1 min"), "and when she may ask again: " + bar(toAnna));
			toBed();
		});
		then(3, () -> {
			check(!anna.isSleeping() && buttons(toBen).isEmpty(), "Ben is not asked again so soon");
			check(!chat(toBen).contains("wants to keep"), "and the chat stays quiet: " + chat(toBen));
		});
		then(110, () -> check(!morning(), "nothing happens later either"));
		// After the minute Anna may ask again.
		then(1100, this::toBed);
		then(3, () -> check(anna.isSleeping() && buttons(toBen).size() == 1, "a minute later Ben is asked again"));

		// The chat. Other talk changes nothing.
		then(20, () -> { says(ben, "good night"); says(ben, "no problem"); says(anna, "no"); });
		then(3, () -> check(anna.isSleeping() && chat(toBen).isEmpty(), "they only talk: " + chat(toBen)));
		then(5, () -> says(ben, "Nooo!"));
		then(3, () -> check(!anna.isSleeping() && !morning() && chat(toAnna).contains("wants to keep the night"), "a no in the chat counts: " + chat(toAnna)));

		// Whoever said no goes to bed: the no is forgotten.
		then(5, () -> ben.startSleeping(bed));
		then(3, () -> check(ben.isSleeping() && buttons(toAnna).size() == 1, "now Anna is asked"));

		// Up again before the time is over.
		then(30, () -> ben.stopSleepInBed(false, true));
		then(3, () -> check(bar(toAnna).contains("got up again. The night goes on."), "Anna sees that it is off: " + bar(toAnna)));
		then(110, () -> check(!morning(), "nobody in bed, no morning"));

		// Somebody in the Nether counts as well, although Minecraft does not ask them.
		night();
		then(0, () -> ben.teleportTo(server.getLevel(Level.NETHER), .5, 100, .5, Set.of(), 0, 0, false));
		then(0, this::toBed);
		then(50, () -> says(ben, "wait"));
		for (int i = 0; i < 12; i++) then(10, () -> check(!morning(), "the night stays, although Anna is alone in the overworld"));

		// By day a bed changes nothing. Not before the no from the Nether is forgotten, or that would be the reason.
		then(1200, () -> { level.setDayTime((level.getDayTime() / DAY + 1) * DAY + 1000); ben.teleportTo(level, anna.getX(), anna.getY(), anna.getZ(), Set.of(), 0, 0, false); });
		then(5, () -> { evening = level.getDayTime(); anna.startSleeping(bed); });
		then(120, () -> check(buttons(toBen).isEmpty() && level.getDayTime() - evening < 200, "no question by day"));
		// But a thunderstorm can be slept through, as always.
		then(0, () -> {
			anna.stopSleepInBed(false, true);
			level.getGameRules().set(GameRules.ADVANCE_WEATHER, true, server);
			level.setWeatherParameters(0, 6000, true, true);
			level.setRainLevel(1);
			level.setThunderLevel(1);
			evening = level.getDayTime();
		});
		then(3, this::toBed);
		then(3, () -> check(chat(toBen).contains("Skipping the storm in 5 seconds.") && chat(toBen).contains("[Keep the storm]"), "the storm: " + chat(toBen)));
		then(100, () -> check(morning() && !level.getLevelData().isRaining(), "the next morning without rain"));
		then(0, () -> {
			level.getGameRules().set(GameRules.ADVANCE_WEATHER, weather, server);
			level.setRainLevel(0);
			level.setThunderLevel(0);
			level.getGameRules().set(GameRules.ADVANCE_TIME, moved, server);
			level.setDayTime(before);
			server.getPlayerList().remove(anna);
			server.getPlayerList().remove(ben);
			t.succeed();
		});
		// Nobody plays for them, so their own time in bed has to be counted here. Minecraft skips the night by itself after 5 seconds of it.
		t.onEachTick(() -> { for (ServerPlayer p : List.of(anna, ben)) if (p.isSleeping()) p.doTick(); });
		int at = 1;
		for (int i = 0; i < steps.size(); i++) t.runAfterDelay(at += waits.get(i), steps.get(i));
	}

	/** What was sent to them is forgotten after every step. */
	private void then(int ticks, Runnable what) { waits.add(ticks); steps.add(() -> { what.run(); listen(); }); }
	/** Minecraft needs a tick to see that it is dark. */
	private void night() { then(5, () -> { level.setDayTime(evening = (level.getDayTime() / DAY + 1) * DAY + MIDNIGHT); }); then(3, () -> check(level.isDarkOutside(), "it is dark")); }
	private void toBed() {
		anna.teleportTo(level, bed.getX() + 1.5, bed.getY(), bed.getZ() + .5, Set.of(), 0, 0, false);
		anna.startSleepInBed(bed).ifLeft(no -> { throw new IllegalStateException("Anna cannot go to bed: " + no.message()); });
	}
	private boolean morning() { return level.getDayTime() / DAY > evening / DAY; }
	private void says(ServerPlayer p, String text) { server.getPlayerList().broadcastChatMessage(PlayerChatMessage.system(text), p, ChatType.bind(ChatType.CHAT, p)); }
	private void check(boolean ok, String what) { t.assertTrue(ok, Component.literal(what)); }

	/** From here on only what comes next. */
	private void listen() { toAnna = read(anna, toAnna); toBen = read(ben, toBen); toAnna.clear(); toBen.clear(); }
	private String chat(List<Packet<?>> sent) { return lines(sent, false); }
	private String bar(List<Packet<?>> sent) { return lines(sent, true); }
	private String lines(List<Packet<?>> sent, boolean bar) { hear(); return String.join("\n", sent.stream().filter(ClientboundSystemChatPacket.class::isInstance).map(ClientboundSystemChatPacket.class::cast).filter(c -> c.overlay() == bar).map(c -> c.content().getString()).toList()); }
	/** What the buttons in the chat run. */
	private List<String> buttons(List<Packet<?>> sent) {
		hear();
		List<String> out = new ArrayList<>();
		for (Packet<?> p : sent) if (p instanceof ClientboundSystemChatPacket c) for (Component part : c.content().toFlatList()) if (part.getStyle().getClickEvent() instanceof ClickEvent.RunCommand run) out.add(run.command());
		return out;
	}
	private void hear() { read(anna, toAnna); read(ben, toBen); }

	private static List<Packet<?>> read(ServerPlayer p, List<Packet<?>> into) {
		List<Packet<?>> out = into == null ? new ArrayList<>() : into;
		EmbeddedChannel channel = (EmbeddedChannel) field(field(p.connection, ServerGamePacketListenerImpl.class.getSuperclass(), Connection.class), Connection.class, Channel.class);
		channel.runPendingTasks();
		for (Object o; (o = channel.readOutbound()) != null; ) if (o instanceof Packet<?> one) out.add(one);
		return out;
	}
	private static Object field(Object of, Class<?> in, Class<?> kind) {
		try {
			for (Field f : in.getDeclaredFields()) if (f.getType() == kind) { f.setAccessible(true); return f.get(of); }
			throw new IllegalStateException("no " + kind + " in " + in);
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
}
