package dev.season.sleep;

import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Players;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * One player in bed is enough to skip the night. Everybody who is awake is asked in the chat and has 5 seconds to keep it, with a click or a word.
 * The chat is on purpose here (user, 2027-01-01), although the rest of the mod stays out of it. Only the server does anything, so the players' games need nothing new.
 */
public final class Sleep implements ModInitializer {
	/** What a click on the button runs. Without rights and arguments, or Minecraft would ask "are you sure?" first. */
	public static final String COMMAND = "keepnight";
	private static final int SECOND = (int) Clock.SECOND, WAIT = 5 * SECOND;
	/** After a no, so that nobody has to say it again and again in the middle of a fight. */
	private static final int PAUSE = (int) Clock.MINUTE;

	/** Ticks until the night is skipped, -1 while nobody is asked. */
	private static int left = -1;
	/** Who went to bed, who said no last, and until when that holds. */
	private static UUID asks, no;
	private static int until;

	@Override public void onInitialize() {
		ServerTickEvents.END_SERVER_TICK.register(Sleep::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { left = -1; no = null; });
		ServerMessageEvents.CHAT_MESSAGE.register((message, p, how) -> { if (Answer.no(message.signedContent())) keep(p); });
		CommandRegistrationCallback.EVENT.register((commands, context, where) -> commands.register(Commands.literal(COMMAND).executes(c -> {
			if (keep(c.getSource().getPlayerOrException())) return 1;
			c.getSource().sendFailure(Component.literal("The night is not being skipped right now."));
			return 0;
		})));
	}

	/** Somebody says no. The rest happens at the end of the tick, after their own words have reached the chat. @return false if there is nothing to stop */
	private static boolean keep(ServerPlayer p) {
		if (left < 0 || p.isSleeping() || Away.is(p)) return false;
		no = p.getUUID();
		until = p.level().getServer().getTickCount() + PAUSE;
		return true;
	}

	/** Their no does not hold any longer once they go to bed themselves or leave. */
	private static boolean kept(MinecraftServer server) {
		ServerPlayer p = no == null || server.getTickCount() >= until ? null : Players.online(server, no);
		return p != null && !p.isSleeping();
	}

	private static void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		boolean dark = level.isDarkOutside();
		List<ServerPlayer> all = server.getPlayerList().getPlayers().stream().filter(p -> !Away.is(p)).toList(), beds = all.stream().filter(p -> p.isSleeping() && p.level() == level).toList();
		if (beds.isEmpty() || !dark) {
			// It can also be morning already.
			if (left >= 0 && dark) for (ServerPlayer p : all) bar(p, Players.name(server, asks) + " got up again. The " + what(level) + " goes on.");
			left = -1;
			return;
		}
		if (kept(server)) {
			String who = Players.name(server, no);
			if (left >= 0) for (ServerPlayer p : all) p.sendSystemMessage(Component.literal(who + " wants to keep the " + what(level) + ".").withStyle(ChatFormatting.YELLOW));
			left = -1;
			// Out of bed, because Minecraft skips the night by itself as soon as everybody in the overworld sleeps, and whoever said no may be in the Nether.
			for (ServerPlayer p : beds) p.stopSleepInBed(false, true);
			// For the others an empty line, in place of Minecraft's "0 of 3 players sleeping".
			for (ServerPlayer p : all) bar(p, beds.contains(p) ? who + " wants to keep the " + what(level) + ". Ask again in " + Clock.text(until - server.getTickCount()) + "." : "");
			return;
		}
		if (left < 0) {
			// With nobody to ask Minecraft does it alone.
			if (beds.size() == all.size()) return;
			left = WAIT;
			asks = beds.getFirst().getUUID();
			for (ServerPlayer p : all) if (!p.isSleeping()) ask(p, question(Players.name(server, asks), what(level)));
		}
		if (left == 0) skip(level, all);
		else if (left % SECOND == 0) for (ServerPlayer p : all) bar(p, "Skipping the " + what(level) + " in " + left / SECOND);
		left--;
	}

	/** The same that Minecraft does when everybody sleeps. */
	private static void skip(ServerLevel level, List<ServerPlayer> all) {
		GameRules rules = level.getGameRules();
		if (rules.get(GameRules.ADVANCE_TIME)) level.setDayTime((level.getDayTime() / Clock.DAY + 1) * Clock.DAY);
		for (ServerPlayer p : List.copyOf(level.players())) if (p.isSleeping()) p.stopSleepInBed(false, false);
		level.updateSleepingPlayerList();
		if (rules.get(GameRules.ADVANCE_WEATHER) && level.isRaining()) level.resetWeatherCycle();
		for (ServerPlayer p : all) bar(p, "Good morning!");
	}

	private static Component question(String who, String what) {
		Component button = Component.literal("[Keep the " + what + "]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true).withClickEvent(new ClickEvent.RunCommand("/" + COMMAND))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal("Click here and the " + what + " stays"))));
		return Component.literal(who + " is in bed. Skipping the " + what + " in 5 seconds.\n").withStyle(ChatFormatting.YELLOW).append(button).append(Component.literal(" or type no").withStyle(ChatFormatting.GRAY));
	}

	private static void ask(ServerPlayer p, Component question) {
		p.sendSystemMessage(question);
		// Only they hear it. Without a sound nobody looks at the chat in time.
		p.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_BELL, SoundSource.PLAYERS, p.getX(), p.getY(), p.getZ(), .7f, 1.2f, p.getRandom().nextLong()));
	}

	private static void bar(ServerPlayer p, String text) { p.sendSystemMessage(Component.literal(text), true); }

	/** One can also sleep through a thunderstorm by day. */
	private static String what(ServerLevel level) { return level.getDayTime() % Clock.DAY < Clock.DAY / 2 ? "storm" : "night"; }
}
