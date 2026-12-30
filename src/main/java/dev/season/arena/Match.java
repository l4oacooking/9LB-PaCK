package dev.season.arena;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What the arena does for a {@link Round}. */
public interface Match {
	MinecraftServer server();
	ServerLevel level();
	/** The middle of the arena; on SPAWN_COPY and WILD the ground there. */
	BlockPos center();
	int radius();
	/** Ticks since the round began. */
	int time();
	/** Ticks until time is up. */
	int timeLeft();
	RandomSource random();
	/** True if players carry copies of their own things. */
	boolean ownItems();

	/** Still in the game. */
	List<ServerPlayer> alive();
	/** Everybody inside, also who is out and watches. */
	List<ServerPlayer> everyone();
	/** Takes a player out of the game; they watch from now on. */
	void out(ServerPlayer player);
	/** Lets a player who is out play on with another task, like the hunters of "last one alive". They are not {@link #alive} again but can act in the world. */
	void playOn(ServerPlayer player);

	/** Ends the match. The prize money is shared between the winners and everybody goes home. More than one is fine for teams. */
	void win(Collection<UUID> winners);
	void nobodyWins(String why);

	/** Moves a player inside the arena. */
	void place(ServerPlayer player, Vec3 at, float yaw);
	/** The highest solid ground at this place. */
	BlockPos ground(int x, int z);
	/** A good place to stand, {@code n} of {@code of} around the middle, {@code share} (0 to 1) of the radius away. */
	Vec3 spot(int n, int of, double share);
	void give(ServerPlayer player, ItemStack stack);
	void clearItems(ServerPlayer player);
	/** Drops what a player carries where they stand (only copies, all gone after the match). */
	void dropItems(ServerPlayer player);
	/** Lets the border move to this radius within some ticks. */
	void border(double radius, int ticks);
	/** Time is up at this tick of the match, but never later than {@link Game#minutes}. */
	void lasts(int ticks);

	/** Who was drawn by {@link Game#draw} and is still in it. */
	Set<UUID> drawn();
	/** A good place to stand between so many blocks from there, on land that is there already, so that nobody has to wait for it. If there is none, right there. */
	Vec3 near(Vec3 at, int least, int most);
	/** A border around this place that only this player sees and that only hurts them, or none with null. */
	void fence(ServerPlayer player, Vec3 middle, int radius);

	/** Big text in the middle of the screen for one player or, with null, for everybody. Never chat. */
	void title(ServerPlayer player, String title, String below);
	/** The small lines at the side of the screen: at most 8, like "Alive: 3" or a score. Sent only when they change. */
	void board(List<String> lines);
	/** The same for one player only; replaces the common one for them. */
	void board(ServerPlayer player, List<String> lines);
	/** A compass needle at the top of the screen for this player pointing there, or null to hide it. */
	void point(ServerPlayer player, Vec3 at, String label);
}
