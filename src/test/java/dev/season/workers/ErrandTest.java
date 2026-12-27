package dev.season.workers;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class ErrandTest {
	private static Job.Errand read(String json) { return Job.Errand.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(); }

	@Test void theTimeRunsAndThenItIsDone() {
		Job.Errand e = new Job.Errand("stone", 64, 1000, 3000, false);
		assertFalse(e.done(1000) || e.done(2999));
		assertTrue(e.done(3000) && e.done(9999));
		assertEquals(2000, e.left(1000));
		assertEquals(500, e.left(2500));
		assertEquals(0, e.left(9999));
		assertEquals(0, e.share(500));
		assertEquals(0.5, e.share(2000), 1e-9);
		assertEquals(1, e.share(3000));
	}

	/** As they were saved before 2026-12-27. */
	@Test void oldErrandsCanBeRead() {
		assertEquals(new Job.Errand("oak_log", 192, 10, 500, false), read("{\"item\":\"oak_log\",\"count\":192,\"since\":10,\"ready\":500}"));
		Job.Errand waits = read("{\"item\":\"oak_log\",\"count\":192,\"since\":10,\"ready\":500,\"back\":true,\"waiting\":700,\"home\":true}");
		assertEquals(new Job.Errand("oak_log", 192, 10, 500, true), waits);
		assertTrue(waits.done(0), "the goods are in the pack already, whatever the clock says");
	}

	@Test void savedAndReadItIsTheSame() {
		for (boolean back : new boolean[] { false, true }) { Job.Errand e = new Job.Errand("sand", 70, 1, 2, back); assertEquals(e, Job.Errand.CODEC.parse(JsonOps.INSTANCE, Job.Errand.CODEC.encodeStart(JsonOps.INSTANCE, e).getOrThrow()).getOrThrow()); }
	}
}
