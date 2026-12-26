package dev.season.games;

import static org.junit.jupiter.api.Assertions.*;

import dev.season.games.Siege.Step;
import org.junit.jupiter.api.Test;

class SiegeTest {
	@Test void restWaveRestUntilTheEnd() {
		Siege s = new Siege();
		int time = 0;
		assertEquals(Step.NONE, s.tick(Siege.FIRST - 1, 0), "no monsters before the first wave is no victory");
		time = Siege.FIRST;
		for (int wave = 1; wave <= Waves.last(); wave++) {
			assertEquals(Step.WAVE, s.tick(time, 0));
			assertEquals(wave, s.wave());
			assertEquals(Step.NONE, s.tick(time + 1, 4));
			assertEquals(wave - 1, s.survived());
			Step end = s.tick(time + 200, 0);
			assertEquals(wave, s.survived());
			if (wave == Waves.last()) { assertEquals(Step.WON, end); return; }
			assertEquals(Step.REST, end);
			assertEquals(Siege.REST, s.next(time + 200));
			assertEquals(Step.NONE, s.tick(time + 199 + Siege.REST, 0));
			time += 200 + Siege.REST;
		}
	}

	@Test void hidingFromTheLastMonsterDoesNotHelp() {
		Siege s = new Siege();
		assertEquals(Step.WAVE, s.tick(Siege.FIRST, 0));
		assertEquals(Step.NONE, s.tick(Siege.FIRST + Siege.PATIENCE - 1, 1));
		assertEquals(Step.WAVE, s.tick(Siege.FIRST + Siege.PATIENCE, 1));
		assertEquals(2, s.wave());
		assertEquals(1, s.survived());
	}

	@Test void theLastWaveHasToBeBeaten() {
		Siege s = new Siege();
		int time = Siege.FIRST;
		for (int i = 0; i < Waves.last(); i++, time += Siege.PATIENCE) assertEquals(Step.WAVE, s.tick(time, i == 0 ? 0 : 1));
		assertEquals(Waves.last(), s.wave());
		assertEquals(Step.NONE, s.tick(time + 99999, 1));
		assertEquals(0, s.next(time));
		assertEquals(Step.WON, s.tick(time + 100000, 0));
	}

	/** The tournament has a longest time. It must be long enough for the slowest team. */
	@Test void theSlowestTeamIsDoneInTime() { assertTrue(Siege.FIRST + Waves.last() * (Siege.PATIENCE + Siege.REST) <= MonsterWaves.MINUTES * 1200); }
}
