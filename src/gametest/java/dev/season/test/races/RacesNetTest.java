package dev.season.test.races;

import dev.season.races.RacesNet.Act;
import dev.season.races.RacesNet.Card;
import dev.season.races.RacesNet.Cards;
import dev.season.races.RacesNet.Change;
import dev.season.races.RacesNet.Do;
import dev.season.races.RacesNet.Edit;
import dev.season.races.RacesNet.Hud;
import dev.season.races.RacesNet.Line;
import dev.season.races.RacesNet.Phase;
import dev.season.races.RacesNet.Result;
import dev.season.races.RacesNet.Settings;
import dev.season.races.RacesNet.Stop;
import dev.season.races.RacesNet.View;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** Whatever is written into a message must come out of it the same, with nothing left over. */
public class RacesNetTest {
	private static final UUID A = new UUID(1, 2), B = new UUID(3, 4);
	private static final BlockPos P = new BlockPos(12, -40, 300), Q = new BlockPos(-5, 70, -9);

	private static <T> void same(GameTestHelper t, StreamCodec<RegistryFriendlyByteBuf, T> codec, T message) {
		RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), t.getLevel().registryAccess());
		codec.encode(b, message);
		t.assertValueEqual(codec.decode(b), message, "the message");
		t.assertValueEqual(b.readableBytes(), 0, "bytes that were not read");
	}

	@GameTest public void fromTheServer(GameTestHelper t) {
		List<Line> lines = List.of(new Line(A, "Anna", 907, "", true), new Line(B, "Ben", 0, "You gave up", false));
		same(t, View.CODEC, new View(true, false, A, "Duck Dash", "Ben", true, false, true, 3, 120, 50, 80, 7, "problem", 1234, List.of(P, Q), true, lines, 907, "say"));
		same(t, Settings.CODEC, new Settings(true, A, "Duck Dash", true, 3, 50, 6, false, true, false, "problem", 7, 140, 80, 120, List.of(new Stop(-1, P, 0), new Stop(0, Q, 7), new Stop(1, P, 2)), true, "say", true));
		same(t, Settings.CODEC, Settings.GONE);
		same(t, Cards.CODEC, new Cards(List.of(new Card(A, "Duck Dash", "Ben", true, false, true, 3, 120, 9, 50, 80, 7, "Anna", 907, 1000, P, "overworld", true))));
		same(t, Hud.CODEC, new Hud(Phase.RUN, "Duck Dash", 400, true, 50, List.of("Anna", "Ben"), 4, 9, 3, 2, P, -25, true, false, "Anna is out"));
		same(t, Hud.CODEC, Hud.OFF);
		same(t, Result.CODEC, new Result(A, "Duck Dash", true, 907, 950, true, 80, lines, List.of(100, 500, 907), List.of(120, 480, 950), 2, -1));
		t.succeed();
	}

	@GameTest public void fromThePlayers(GameTestHelper t) {
		for (Do what : Do.values()) same(t, Act.CODEC, new Act(what, A, 50));
		for (Change what : Change.values()) same(t, Edit.CODEC, new Edit(A, what, -1, Long.MAX_VALUE, "Duck Dash"));
		t.succeed();
	}
}
