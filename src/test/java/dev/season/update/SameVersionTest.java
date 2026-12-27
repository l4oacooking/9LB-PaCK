package dev.season.update;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SameVersionTest {
	@Test void smallUpdatesPlayTogether() {
		assertEquals("", SameVersion.why("0.3.0", "0.3.0"));
		assertEquals("", SameVersion.why("0.3.0", "0.3.4"));
		assertEquals("", SameVersion.why("0.3.4", "0.3.0"));
	}

	@Test void whoeverIsBehindIsToldToUpdate() {
		assertTrue(SameVersion.why("0.3.0", "0.2.0").startsWith("Your 9LB PaCK is older: you have 0.2.0, this world has 0.3.0."));
		assertTrue(SameVersion.why("0.9.0", "0.10.0").startsWith("Your 9LB PaCK is newer"), "ten is more than nine");
		assertTrue(SameVersion.why("1.0.0", "0.10.0").startsWith("Your 9LB PaCK is older"));
	}

	@Test void versionsBeforeTheQuestionAreToldToo() { assertTrue(SameVersion.why("0.3.0", "").startsWith("This world needs 9LB PaCK 0.3.0.")); }

	@Test void nonsenseFromAnotherGameEndsNothing() { for (String s : new String[] { "?", "...", "0", "9999999999999999999.1", "0.3.0\n0.3.0" }) assertNotNull(SameVersion.why("0.3.0", s)); }
}
