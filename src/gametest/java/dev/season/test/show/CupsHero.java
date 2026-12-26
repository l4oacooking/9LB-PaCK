package dev.season.test.show;

import java.util.Collection;
import java.util.Comparator;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Somebody who holds a place against monsters or others: shoots with a bow, or runs a few steps at the nearest one, hits, and goes back. */
final class CupsHero implements Consumer<Actor> {
	private final Vec3 home;
	private final Supplier<? extends Collection<? extends LivingEntity>> foes;
	/** How far they leave their place. */
	private final double reach;
	private int cool, draw, leap = -1;
	boolean immortal = true;
	/** Ticks between two hits. */
	int pause = 13;
	CupsHero pause(int ticks) { pause = ticks; return this; }
	private boolean leaps;
	/** The first hit comes after so many ticks, so that not everybody hits at once. leaps: always with a jump. */
	CupsHero first(int ticks, boolean leaps) { cool = ticks; this.leaps = leaps; return this; }

	CupsHero(Vec3 home, double reach, Supplier<? extends Collection<? extends LivingEntity>> foes) { this.home = home; this.reach = reach; this.foes = foes; }

	@Override public void accept(Actor a) {
		if (immortal) CupsDuel.fresh(a);
		cool--;
		LivingEntity foe = foes.get().stream().filter(f -> f.isAlive() && f != a.p && f.level() == a.p.level()).min(Comparator.comparingDouble(f -> f.distanceToSqr(a.p))).orElse(null);
		if (foe == null) { a.p.stopUsingItem(); if (home.subtract(a.p.position()).horizontalDistance() > .6) a.walk(home.x, home.z); return; }
		double far = foe.position().subtract(a.p.position()).horizontalDistance();
		a.watch(foe);
		if (a.p.getMainHandItem().getItem() instanceof BowItem) { bow(a, far); return; }
		if (leap >= 0 && ++leap == 8) { leap = -1; strike(a, foe, true); return; }
		if (far < 3.1 && cool <= 0 && leap < 0) {
			a.p.stopUsingItem();
			if (leaps || a.p.getRandom().nextInt(3) == 0) { leap = 0; a.jump(); cool = pause + 7; } else strike(a, foe, false);
		}
		else if (far > 3.4 && far < 9 && !a.p.isUsingItem() && a.p.getOffhandItem().is(Items.SHIELD) && a.p.getRandom().nextInt(12) == 0) a.p.startUsingItem(InteractionHand.OFF_HAND);
		boolean out = home.subtract(a.p.position()).horizontalDistance() > reach;
		if (!out && far < reach + 4 && far > 2.3) a.walk(foe.getX(), foe.getZ());
		else if (out) a.walk(home.x, home.z);
		else if (far < 1.6) { Vec3 w = a.p.position().add(a.p.position().subtract(foe.position()).multiply(1, 0, 1).normalize()); a.walk(w.x, w.z); }
		else a.stop();
	}

	private void strike(Actor a, LivingEntity foe, boolean falling) {
		if (foe.distanceTo(a.p) > 4) return;
		a.p.fallDistance = falling ? 1 : 0;
		foe.invulnerableTime = 0;
		a.hit(foe);
		a.p.fallDistance = 0;
		cool = pause;
	}

	private void bow(Actor a, double far) {
		if (home.subtract(a.p.position()).horizontalDistance() > .8) a.walk(home.x, home.z); else a.stop();
		if (cool > 0) return;
		if (!a.p.isUsingItem()) { a.p.startUsingItem(InteractionHand.MAIN_HAND); draw = 0; return; }
		if (++draw < 24) return;
		a.p.setXRot(a.p.getXRot() - (float) far * .13f);
		a.p.releaseUsingItem();
		cool = 9;
	}
}
