package dev.season.games;

import dev.season.Season;
import dev.season.api.Net;
import dev.season.arena.Match;
import dev.season.games.GamesNet.Card;
import dev.season.games.GamesNet.Face;
import java.util.Collection;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Small things all five games need. */
final class Cues {
	private static final Identifier OFF_THE_BAR = Season.id("games_off_the_bar");

	private Cues() {}

	/** A sound that only this player hears. */
	static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) { sound(p, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), volume, pitch); }
	static void sound(ServerPlayer p, Holder<SoundEvent> sound, float volume, float pitch) {
		p.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS, p.getX(), p.getEyeY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
	}

	static void card(ServerPlayer p, Face face, String title, String line, boolean quick) { Net.send(p, new Card(face.ordinal(), title, line, quick)); }

	static ServerPlayer find(Match match, UUID id) { for (ServerPlayer p : match.everyone()) if (p.getUUID().equals(id)) return p; return null; }
	static String name(ServerPlayer p) { return p.getGameProfile().name(); }

	/** "Adam", "Adam and Eve", "Adam, Eve and Kim". */
	static String names(Match match, Collection<UUID> who) {
		java.util.List<String> all = who.stream().map(id -> find(match, id)).filter(java.util.Objects::nonNull).map(Cues::name).toList();
		return all.isEmpty() ? "nobody" : all.size() == 1 ? all.getFirst() : String.join(", ", all.subList(0, all.size() - 1)) + " and " + all.getLast();
	}

	static double flat(Vec3 a, Vec3 b) { double x = a.x - b.x, z = a.z - b.z; return Math.sqrt(x * x + z * z); }
	/** The yaw that looks from one place to the other. */
	static float yaw(Vec3 from, Vec3 to) { return (float) (Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90); }

	/**
	 * Keeps somebody near a place: whoever goes further is put back. A line of dust on the ground shows how far they may go.
	 * They can still look round and walk a little, which is nicer than being frozen.
	 */
	static void hold(Match match, ServerPlayer p, Vec3 at, double far, int time) {
		if (flat(p.position(), at) > far + .8) match.place(p, at, p.getYRot());
		if (far < 2 || time % 10 != 0) return;
		int n = (int) (far * 5);
		for (int i = 0; i < n; i++) {
			double a = i * 2 * Math.PI / n, x = at.x + Math.cos(a) * far, z = at.z + Math.sin(a) * far;
			match.level().sendParticles(p, new DustParticleOptions(0xffb347, 1), false, false, x, p.getY() + .15, z, 1, 0, .05, 0, 0);
		}
	}

	/** The bar above the hotbar shows where everybody is, also behind walls. In a hunt nobody may be on it. It is a mark that is never saved, so it cannot stay on anybody. */
	static void hideFromBar(ServerPlayer p, boolean hide) {
		AttributeInstance range = p.getAttribute(Attributes.WAYPOINT_TRANSMIT_RANGE);
		if (range == null) return;
		range.removeModifier(OFF_THE_BAR);
		if (hide) range.addTransientModifier(new AttributeModifier(OFF_THE_BAR, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	}

	/** Beds and anchors can explode or move somebody's home in a strange dimension. No game needs them. */
	static boolean forbidden(Match match, BlockPos pos) {
		BlockState s = match.level().getBlockState(pos);
		return s.getBlock() instanceof BedBlock || s.getBlock() instanceof RespawnAnchorBlock;
	}
}
