package dev.season.races;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class GridTest {
	@Test void theMiddleOfTheFirstRowIsTakenFirst() {
		List<Grid.Slot> s = Grid.slots(3, 1.5, 2);
		assertEquals(15, s.size());
		assertEquals(new Grid.Slot(0, 0), s.getFirst());
		for (int i = 1; i < s.size(); i++) assertTrue(s.get(i).back() >= s.get(i - 1).back(), "row after row");
		assertEquals(2, s.stream().mapToDouble(Grid.Slot::side).max().orElse(0) - 1, 1e-9);
	}

	@Test void nobodyStandsOnSomebodyElse() {
		List<Grid.Slot> s = Grid.slots(2.4, 1.2, 3);
		assertEquals(s.size(), new HashSet<>(s).size());
		for (Grid.Slot a : s) for (Grid.Slot b : s) if (a != b) assertTrue(Math.hypot(a.side() - b.side(), a.back() - b.back()) > 1.19);
	}

	@Test void onePlateForEverybodyIfThereIsNoRoom() {
		assertEquals(0, Grid.squeeze(0, 1, .4));
		assertEquals(-.4, Grid.squeeze(0, 3, .4), 1e-9);
		assertEquals(0, Grid.squeeze(1, 3, .4), 1e-9);
		assertEquals(.4, Grid.squeeze(2, 3, .4), 1e-9);
	}
}
