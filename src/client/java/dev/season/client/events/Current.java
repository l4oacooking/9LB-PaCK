package dev.season.client.events;

import dev.season.events.Events;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What the server has told last, and how much time has gone by since then. */
final class Current {
	static final Events.Sheet NO_SHEET = new Events.Sheet(Optional.empty(), List.of(), 0, false, false);
	static Events.Now now = Events.Now.NOTHING;
	/** null = nothing has arrived yet. */
	static Events.Sheet sheet;
	/** The compass is out of the way until the next surprise. */
	static boolean hidden;
	private static int ticks, got;
	private static boolean landed;

	private Current() {}

	static void set(Events.Now n) {
		if (!n.kind().equals(now.kind())) { hidden = false; landed = false; if (n.falls() > 0) sound(n, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1, .5f); }
		else if (now.falls() > 0 && n.falls() == 0) land(n);
		now = n;
		got = ticks;
		if (Minecraft.getInstance().screen instanceof NewsScreen s) s.news();
	}

	static void forget() { now = Events.Now.NOTHING; sheet = null; hidden = false; landed = false; }

	static long left() { return Math.max(0, now.left() - (ticks - got)); }
	/** Ticks until the light is on the ground, 0 = it is there. */
	static float falls(float partial) { return now.falls() <= 0 ? 0 : Math.max(0, now.falls() - (ticks - got) - partial); }

	static void tick(Minecraft mc) {
		ticks++;
		if (!now.kind().equals("crash") || landed || now.falls() <= 0 || falls(0) > 0) return;
		land(now);
	}

	/** Everybody hears it, however far away. */
	private static void land(Events.Now where) {
		if (landed) return;
		landed = true;
		sound(where, SoundEvents.GENERIC_EXPLODE.value(), 1.4f, .45f);
	}

	/** From the direction of the thing, as if it was near. */
	private static void sound(Events.Now where, net.minecraft.sounds.SoundEvent what, float loud, float pitch) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null || mc.level.dimension() != Level.OVERWORLD) return;
		Vec3 to = Vec3.atCenterOf(where.at()).subtract(p.position());
		Vec3 at = p.position().add(to.length() < 12 ? to : to.normalize().scale(12));
		mc.level.playLocalSound(at.x, at.y, at.z, what, SoundSource.AMBIENT, loud, pitch, false);
	}
}
