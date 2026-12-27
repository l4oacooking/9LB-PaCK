package dev.season.workers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Clock;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;

/**
 * Somebody who has left their village with a player. At first they follow; once they are told to stay they live where they are, and that place is then the home of the {@link Person}.
 * @param host who took them along, the only one who may send them @param village their old place @param lives they have been told to stay, else they are on the way
 * @param last the last safe place on the way, where they wait while the host cannot be followed @param left since when they are gone from the village @param alone since when they wait for the host, 0 = they do not; both in {@code Clock} time
 */
public record Guest(UUID host, GlobalPos village, boolean lives, GlobalPos last, long left, long alone) {
	/** So many can be with one player, on the way and at home together. */
	public static final int MOST = 3;
	/** After waiting so long on the way they go home. */
	static final long WAITS = 5 * Clock.DAY;
	/** So long their place in the village stays free, then somebody new moves in. */
	static final long GONE = 4 * Clock.DAY;

	/** What a player can tell them. */
	public enum Step { COME, STAY, BACK }
	/** The answer. */
	public enum Can { YES, NOT_YOURS, BUSY, ANGRY, FULL, FAR, ALREADY }

	static final Codec<Guest> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("host").forGetter(Guest::host), GlobalPos.CODEC.fieldOf("village").forGetter(Guest::village), Codec.BOOL.optionalFieldOf("lives", false).forGetter(Guest::lives),
		GlobalPos.CODEC.fieldOf("last").forGetter(Guest::last), Codec.LONG.optionalFieldOf("left", 0L).forGetter(Guest::left), Codec.LONG.optionalFieldOf("alone", 0L).forGetter(Guest::alone)).apply(i, Guest::new));

	Guest last(GlobalPos at) { return new Guest(host, village, lives, at, left, alone); }
	Guest alone(long since) { return new Guest(host, village, lives, last, left, since); }

	/**
	 * Whether a player may tell somebody this now.
	 * @param others how many are with this player already, this one not counted @param there they stand face to face, and do not talk through the stick
	 */
	public static Can can(Step step, Person p, UUID player, int others, boolean there, long now) {
		Guest g = p.guest().orElse(null);
		if (g != null && !g.host.equals(player) || g == null && step != Step.COME) return Can.NOT_YOURS;
		if (p.job().filter(j -> j.dig().isPresent() || !j.customer().equals(player)).isPresent()) return Can.BUSY;
		return switch (step) {
			case COME -> g != null && !g.lives ? Can.ALREADY : g == null && p.refuses(player, now) ? Can.ANGRY : g == null && others >= MOST ? Can.FULL : there ? Can.YES : Can.FAR;
			case STAY -> g.lives ? Can.ALREADY : there ? Can.YES : Can.FAR;
			case BACK -> Can.YES;
		};
	}
}
