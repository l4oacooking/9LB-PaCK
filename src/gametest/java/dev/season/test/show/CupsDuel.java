package dev.season.test.show;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/** Two who fight each other with sword and shield, around two fixed places so that the camera can wait for them. They take turns: a jump and a hard hit, a hit on the shield, and the other way round. */
final class CupsDuel {
	static final int BEAT = 18;
	final Actor a, b;
	private final Vec3 homeA, homeB;
	private int t;
	/** How many hits so far; the photo is taken right after one. */
	volatile int hits;
	/** Which kind the last one was: 0 and 3 a jump, 1 and 2 against a shield. */
	volatile int kind;

	CupsDuel(Actor a, Vec3 homeA, Actor b, Vec3 homeB, int offset) {
		this.a = a; this.b = b; this.homeA = homeA; this.homeB = homeB; t = offset;
		a.at(homeA.x, homeA.y, homeA.z, 0).watch(b.p);
		b.at(homeB.x, homeB.y, homeB.z, 0).watch(a.p);
		a.each = x -> tick();
		b.each = x -> {};
	}

	private void tick() {
		if (a.p == null || b.p == null || a.p.level() != b.p.level() || !b.p.isAlive()) return;
		int k = t % BEAT, n = t / BEAT % 4;
		t++;
		boolean leap = n == 0 || n == 3;
		Actor by = n % 2 == 0 ? a : b, on = by == a ? b : a;
		Vec3 home = by == a ? homeA : homeB, other = by == a ? homeB : homeA, way = other.subtract(home).multiply(1, 0, 1).normalize();
		int strike = leap ? 10 : 7;
		if (k == 0) {
			fresh(by); fresh(on);
			by.p.stopUsingItem();
			if (!leap && on.p.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD)) on.p.startUsingItem(InteractionHand.OFF_HAND);
			by.walk(home.x + way.x * .7, home.z + way.z * .7);
		}
		if (k == 2 && leap) by.jump();
		if (k == strike) {
			by.p.fallDistance = leap ? 1 : 0;
			on.p.invulnerableTime = 0;
			boolean guarded = on.p.isBlocking();
			by.hit(on.p);
			by.p.fallDistance = 0;
			if (!guarded) { on.p.setDeltaMovement(way.scale(.34)); if (leap) on.jump(); }
			kind = n; hits++;
		}
		if (k == strike + 5) { on.p.stopUsingItem(); on.walk(on == a ? homeA.x : homeB.x, on == a ? homeA.z : homeB.z); by.walk(home.x, home.z); }
	}
	static void fresh(Actor x) { x.p.setHealth(x.p.getMaxHealth()); x.p.getFoodData().setFoodLevel(20); x.p.clearFire(); x.p.setArrowCount(0); }
}
