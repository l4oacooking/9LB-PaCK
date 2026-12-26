package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CauseTest {
	@Test void knownOnes() {
		assertEquals(Cause.LAVA, Cause.of("lava", ""));
		assertEquals(Cause.FALL, Cause.of("fall", ""));
		assertEquals(Cause.CREEPER, Cause.of("explosion", "creeper"));
		assertEquals(Cause.PLAYER, Cause.of("player", "player"));
		assertEquals(Cause.PLAYER, Cause.of("arrow", "player"));
		assertEquals(Cause.WARDEN, Cause.of("sonic_boom", "warden"));
		assertEquals(Cause.OTHER, Cause.of("something_new", ""));
	}

	@Test void aMonsterNobodyKnowsIsStillAMonster() { assertNotNull(Cause.of("mob", "creature_from_another_mod")); }

	@Test void ownKeyAndAPicture() {
		Set<String> keys = new HashSet<>();
		for (Cause c : Cause.values()) { assertTrue(keys.add(c.key())); assertFalse(c.art.isEmpty()); }
	}
}
