package dev.season.jobs;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Store;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** The jobs of the bank: gives them out, counts, takes the goods and pays. */
public final class BankJobs {
	private static final Codec<Board.Job> JOB = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Board.Job::id), Codec.STRING.fieldOf("kind").forGetter(Board.Job::kind),
		Codec.INT.fieldOf("amount").forGetter(Board.Job::amount), Codec.LONG.optionalFieldOf("progress", 0L).forGetter(Board.Job::progress), Codec.LONG.fieldOf("pay").forGetter(Board.Job::pay),
		Codec.LONG.fieldOf("left").forGetter(Board.Job::left)).apply(i, Board.Job::new));
	static final Codec<Board> BOARD = RecordCodecBuilder.create(i -> i.group(JOB.listOf().fieldOf("jobs").forGetter(Board::jobs), Codec.INT.optionalFieldOf("next", 1).forGetter(Board::next),
		Codec.LONG.optionalFieldOf("last_day", -1L).forGetter(Board::lastDay), Codec.INT.optionalFieldOf("done", 0).forGetter(Board::done), Codec.LONG.optionalFieldOf("told", -1L).forGetter(Board::told),
		Codec.LONG.optionalFieldOf("rest", 0L).forGetter(Board::rest), Codec.STRING.optionalFieldOf("just", "").forGetter(Board::just)).apply(i, Board::new));
	private static final Store<Map<UUID, Board>> BOARDS = new Store<>("jobs_boards", Codec.unboundedMap(UUIDUtil.STRING_CODEC, BOARD), Map::of);
	private static final Identifier NETHER = Identifier.withDefaultNamespace("story/enter_the_nether");

	/** The game's own counters when they were last looked at, by player and kind of job. */
	private static final Map<UUID, Map<String, Long>> LAST = new HashMap<>();

	private BankJobs() {}

	static void clear() { LAST.clear(); Goals.clear(); }

	public static Board board(MinecraftServer server, UUID player) { return BOARDS.get(server).getOrDefault(player, Board.EMPTY); }

	/** Only for this part and its tests. */
	public static void set(MinecraftServer server, UUID player, Board board) {
		if (board.equals(BOARDS.get(server).get(player))) return;
		Map<UUID, Board> all = new HashMap<>(BOARDS.get(server));
		all.put(player, board);
		BOARDS.set(server, all);
	}

	static void forget(UUID player) { LAST.remove(player); Goals.forget(player); }
	/** What somebody does in a tournament does not count, so counting starts anew afterwards. */
	static void pause(UUID player) { LAST.remove(player); }

	private static Board filled(ServerPlayer p, Board board) {
		MinecraftServer server = p.level().getServer();
		AdvancementHolder a = server.getAdvancements().get(NETHER);
		// Not RandomGenerator.getDefault(): Lunar starts the game without the part of Java it needs.
		return board.filled(java.util.concurrent.ThreadLocalRandom.current(), a != null && p.getAdvancements().getOrStartProgress(a).isDone(), Goals::bankPrice);
	}

	/** For a player who is in the real world and alive. */
	static void tick(ServerPlayer p, long ticks) {
		MinecraftServer server = p.level().getServer();
		Map<String, Long> last = LAST.computeIfAbsent(p.getUUID(), u -> new HashMap<>());
		Board board = board(server, p.getUUID()).after(ticks);
		for (Board.Job j : board.jobs()) if (!j.what().bring()) {
			long more = Goals.more(p, j.what(), last);
			if (more > 0) board = board.counted(j.id(), more);
		}
		Board now = board;
		last.keySet().removeIf(k -> now.jobs().stream().noneMatch(j -> j.kind().equals(k)));
		set(server, p.getUUID(), filled(p, board));
		for (Board.Job j : board.jobs()) if (j.reached()) finish(p, j);
		tell(p);
	}

	/** Once per real day: that the first job pays double. */
	private static void tell(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Board b = board(server, p.getUUID());
		long today = Clock.realDay();
		if (!b.twice(today) || b.told() >= today) return;
		set(server, p.getUUID(), b.told(today));
		Notify.send(p, "jobs", "The first job today pays double", "Have a look what the bank needs.");
	}

	/** The work is done and the goods are already taken: pays. The next job comes later, see {@link Board#REST}. */
	private static long finish(ServerPlayer p, Board.Job job) {
		MinecraftServer server = p.level().getServer();
		Board board = board(server, p.getUUID());
		long today = Clock.realDay(), pay = board.payFor(job, today);
		boolean twice = board.twice(today);
		set(server, p.getUUID(), board.finished(job.id(), today));
		long got = Money.earn(server, p.getUUID(), pay, Money.Source.JOB, "Job: " + job.text());
		String text = job.text() + (twice ? ", double for the first today" : "") + (got < pay ? ", " + Money.text(pay - got) + " kept by the bank" : "");
		Notify.send(p, "jobs", "Job done, " + Money.text(got) + " for you", text);
		p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, .7f, 1.1f);
		return got;
	}

	/** Takes the goods for a job and pays it, both or neither. */
	public static JobsNet.Say handIn(ServerPlayer p, int id, long expected) {
		MinecraftServer server = p.level().getServer();
		if (!Jobs.free(p)) return Jobs.NOT_NOW;
		Board board = board(server, p.getUUID());
		Board.Job job = board.job(id);
		if (job == null || job.what() == null) return new JobsNet.Say("This job is gone.", true, true);
		Kind kind = job.what();
		if (!kind.bring()) return new JobsNet.Say("Nothing to hand in here, the bank counts by itself.", true, false);
		if (board.payFor(job, Clock.realDay()) < expected) return new JobsNet.Say("The pay has changed. Look again.", true, false);
		int have = Goals.carries(p.getInventory(), s -> Goals.fits(kind, s));
		if (!Goals.take(p, s -> Goals.fits(kind, s), job.amount())) return new JobsNet.Say(have == 0 ? "You do not carry any." : "You carry " + have + " of " + job.amount() + ".", true, false);
		return new JobsNet.Say("Done! " + Money.text(finish(p, job)) + " for you.", false, true);
	}
}
