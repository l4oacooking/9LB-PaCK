package dev.season.concerts;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MsgTest {
	@BeforeAll static void game() { Mc.start(); }

	@Test void aTourArrivesAsItWasSent() {
		Msg.TourView tour = new Msg.TourView(3, new UUID(4, 5), "Anna", "World tour", 2, "1, 2", true, List.of(
			new Msg.StopView(9, "Harbour", "120, -40 in the Nether", 1L << 40, 7, 6000, 1_000_000, Tour.State.ON, 12, 2, true, 12_000_000),
			new Msg.StopView(10, "", "", 0, 0, 0, 0, Tour.State.CANCELLED, 0, 0, false, 0)));
		ByteBuf b = Unpooled.buffer();
		Msg.TourView.CODEC.encode(b, tour);
		assertEquals(tour, Msg.TourView.CODEC.decode(b));
		assertEquals(0, b.readableBytes());
	}

	/** A changed game may send any number and any text. */
	@Test void nonsenseIsReadWithoutTrouble() {
		for (int what : new int[] {-1, 0, 7, 99, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
			ByteBuf b = Unpooled.buffer();
			ByteBufCodecs.VAR_INT.encode(b, what);
			ByteBufCodecs.VAR_INT.encode(b, -5);
			ByteBufCodecs.VAR_LONG.encode(b, Long.MIN_VALUE);
			ByteBufCodecs.STRING_UTF8.encode(b, "");
			assertEquals(-5, Msg.Act.CODEC.decode(new RegistryFriendlyByteBuf(b, RegistryAccess.EMPTY)).stop());
		}
		ByteBuf b = Unpooled.buffer();
		ByteBufCodecs.STRING_UTF8.encode(b, "x".repeat(5000));
		assertThrows(DecoderException.class, () -> Msg.Announce.CODEC.decode(new RegistryFriendlyByteBuf(b, RegistryAccess.EMPTY)));
	}

	@Test void longTextsFromTheWorldAreCut() {
		assertEquals("Stone", Msg.cut("Stone"));
		ByteBuf b = Unpooled.buffer();
		Msg.LoadView load = new Msg.LoadView(new UUID(1, 1), Msg.cut("x".repeat(5000)), "4 x 3 x 3", 5, 6, true, false);
		Msg.LoadView.CODEC.encode(b, load);
		assertEquals(load, Msg.LoadView.CODEC.decode(b));
	}
}
