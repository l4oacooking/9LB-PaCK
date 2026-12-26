package dev.season.test.contests;

import com.mojang.serialization.Codec;
import dev.season.api.Away;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.contests.Backstage;
import dev.season.contests.Contest;
import dev.season.contests.Contest.Kind;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Contests;
import dev.season.contests.Engraving;
import dev.season.contests.Msg;
import dev.season.contests.Msg.Act;
import dev.season.contests.ScreenBlock;
import dev.season.contests.ScreenBlockEntity;
import dev.season.contests.Script.Beat;
import dev.season.contests.Slide;
import dev.season.contests.Stages;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Awards days, karaoke, the showcase screen and the trophies, on a real server. */
public class ContestsTest {
	private static final BlockPos PLATE = new BlockPos(4, 1, 1);
	/** Players who are in a tournament, as far as these tests are concerned. */
	private static final Set<UUID> PLAYING = new HashSet<>();
	/** What somebody has borrowed, as far as these tests are concerned. */
	private static final Map<UUID, Long> OWED = new HashMap<>();
	static { Away.when(p -> PLAYING.contains(p.getUUID())); Money.addDebt((server, who) -> OWED.getOrDefault(who, 0L)); }

	private static void check(GameTestHelper t, boolean ok, String what) { t.assertTrue(ok, Component.literal(what)); }
	private static void fine(GameTestHelper t, Msg.Said said, String what) { check(t, !said.bad(), what + ": " + said.text()); }
	private static void refused(GameTestHelper t, Msg.Said said, String what) { check(t, said.bad() && !said.text().isEmpty(), "refused: " + what); }

	private static ServerPlayer player(GameTestHelper t, double x) {
		@SuppressWarnings("removal") ServerPlayer p = t.makeMockServerPlayerInLevel();
		Vec3 at = t.absoluteVec(new Vec3(x, 1, 4.5));
		p.snapTo(at.x, at.y, at.z, 0, 0);
		p.setOnGround(true);
		return p;
	}
	/** Out of the hall, and out of the halls of the other tests that run beside this one. Every test that takes more than one tick has to do this, or its players could vote there. */
	private static void outside(ServerPlayer... all) { for (ServerPlayer p : all) p.snapTo(p.getX(), p.getY() + 1000, p.getZ(), 0, 0); }
	private static void back(ServerPlayer p) { p.snapTo(p.getX(), p.getY() - 1000, p.getZ(), 0, 0); }
	private static void gone(MinecraftServer server, ServerPlayer... all) { for (ServerPlayer p : all) server.getPlayerList().remove(p); }

	/** A floor with a stage plate on it. */
	private static GlobalPos stage(GameTestHelper t, ServerPlayer by) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) t.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
		t.setBlock(PLATE, Contests.STAGE);
		BlockPos at = t.absolutePos(PLATE);
		Contests.STAGE.setPlacedBy(t.getLevel(), at, t.getBlockState(PLATE), by, new ItemStack(Contests.STAGE));
		return GlobalPos.of(t.getLevel().dimension(), at);
	}
	/** Three wide and two high, looks to the north. Its lower left corner for somebody in front of it is the one with the largest x. */
	private static void wall(GameTestHelper t) {
		BlockState panel = Contests.SCREEN.defaultBlockState().setValue(ScreenBlock.FACING, Direction.NORTH);
		for (int x = 2; x < 5; x++) for (int y = 2; y < 4; y++) t.setBlock(new BlockPos(x, y, 6), panel);
	}
	private static ScreenBlockEntity corner(GameTestHelper t, int x) { return (ScreenBlockEntity) t.getLevel().getBlockEntity(Stages.corner(t.getLevel(), t.absolutePos(new BlockPos(x, 3, 6)))); }

	private static Beat next(GameTestHelper t, ServerPlayer host, int id) {
		MinecraftServer server = t.getLevel().getServer();
		fine(t, Backstage.act(host, new Msg.Do(id, Act.NEXT, Backstage.stamp(Backstage.get(server, id).step()), "")), "next");
		return Backstage.get(server, id) == null ? null : Backstage.get(server, id).step().beat();
	}
	private static UUID singer(MinecraftServer server, int id, int round) { return Backstage.get(server, id).singers().get(round).who(); }
	/** The number of somebody's work or name in this round. */
	private static int number(MinecraftServer server, int id, ServerPlayer of) { return Backstage.get(server, id).candidates(Backstage.get(server, id).step().round()).stream().map(Contest.Entry::who).toList().indexOf(of.getUUID()); }
	private static Msg.View seen(ServerPlayer p, int id) { return Backstage.state(p).contests().stream().filter(v -> v.id() == id).findFirst().orElseThrow(); }
	private static List<ItemStack> trophies(ServerPlayer p) {
		List<ItemStack> all = new ArrayList<>();
		for (ItemStack s : p.getInventory()) if (s.has(Contests.ENGRAVING)) all.add(s);
		return all;
	}
	private static long money(ServerPlayer p) { return Money.balance(p.level().getServer(), p.getUUID()); }

	@GameTest(maxTicks = 100) public void anAwardsDayFromTheFirstPhotoToTheTrophy(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5), b = player(t, 5.5);
		GlobalPos at = stage(t, host);
		wall(t);
		Stages.own(t.getLevel(), t.absolutePos(new BlockPos(3, 2, 6)), Slide.still(new ItemStack(Items.CLOCK), "Our hall"));
		List<Msg.Wish> wishes = List.of(new Msg.Wish("Best photo", Mode.THING), new Msg.Wish("Funniest death", Mode.PERSON), new Msg.Wish("Cutest pig", Mode.THING), new Msg.Wish("best PHOTO", Mode.PERSON));
		refused(t, Backstage.open(host, Kind.AWARDS, "Night", at, 0, List.of()), "no category");
		Msg.Said opened = Backstage.open(host, Kind.AWARDS, "The Golden Pigs", at, 50, wishes);
		int id = opened.open();
		check(t, id > 0 && Backstage.get(server, id).categories().size() == 3 && Backstage.get(server, id).fee() == 0, "opened with three categories: " + opened.text());
		refused(t, Backstage.open(a, Kind.KARAOKE, "Too late", at, 0, List.of()), "two contests on one stage");
		refused(t, Backstage.act(host, new Msg.Do(id, Act.START)), "a show without candidates");

		a.getInventory().setItem(5, new ItemStack(Items.DIAMOND, 7));
		b.getInventory().setItem(0, new ItemStack(Items.EMERALD));
		refused(t, Backstage.handIn(a, id, 1, a.getUUID(), "Nothing", Msg.HandIn.NONE), "a photo contest without a photo");
		fine(t, Backstage.handIn(a, id, 1, a.getUUID(), "Sunset", 5), "a hands in");
		fine(t, Backstage.handIn(b, id, 1, b.getUUID(), "", 0), "b hands in");
		check(t, a.getInventory().getItem(5).getCount() == 7, "the real thing stays in the pocket");
		check(t, Backstage.get(server, id).entry(1, a.getUUID()).thing().getCount() == 1, "one is shown");
		a.getInventory().setItem(5, ItemStack.EMPTY);
		fine(t, Backstage.handIn(a, id, 1, a.getUUID(), "Sunset at the spawn", Msg.HandIn.KEEP), "a changes the words");
		check(t, Backstage.get(server, id).entry(1, a.getUUID()).thing().is(Items.DIAMOND) && Backstage.get(server, id).entries().size() == 2, "the photo is still there, once");
		fine(t, Backstage.handIn(a, id, 2, b.getUUID(), "Fell into a cauldron", Msg.HandIn.NONE), "a names b");
		fine(t, Backstage.handIn(b, id, 2, a.getUUID(), "A chicken", Msg.HandIn.NONE), "b names a");
		fine(t, Backstage.handIn(host, id, 2, b.getUUID(), "", Msg.HandIn.NONE), "the host names b as well");

		refused(t, Backstage.act(a, new Msg.Do(id, Act.START)), "only the host starts");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		check(t, Backstage.get(server, id).categories().size() == 2, "nobody has handed in a pig, so there is no such category");
		check(t, corner(t, 3).live() != null && corner(t, 3).live().look() == Slide.Look.TITLE, "the screen shows the title");
		refused(t, Backstage.handIn(a, id, 1, a.getUUID(), "Late", Msg.HandIn.KEEP), "too late");

		int first = Backstage.stamp(Backstage.get(server, id).step());
		check(t, next(t, host, id) == Beat.CATEGORY, "category");
		Backstage.act(host, new Msg.Do(id, Act.NEXT, first, ""));
		check(t, Backstage.get(server, id).step().beat() == Beat.CATEGORY, "a double click does not skip anything");
		check(t, next(t, host, id) == Beat.CANDIDATE && next(t, host, id) == Beat.CANDIDATE, "two candidates");
		Backstage.act(host, new Msg.Do(id, Act.BACK));
		check(t, Backstage.get(server, id).step().item() == 0, "one back");
		check(t, next(t, host, id) == Beat.CANDIDATE && next(t, host, id) == Beat.VOTE, "vote");
		check(t, corner(t, 3).live().look() == Slide.Look.VOTE && corner(t, 3).live().rows().size() == 2, "both are on the screen");
		int forA = number(server, id, a), forB = number(server, id, b);
		check(t, forA >= 0 && forB >= 0 && forA != forB, "both can be voted for: " + forA + ", " + forB);
		refused(t, Backstage.act(a, new Msg.Do(id, Act.VOTE, forA, "")), "a vote for oneself");
		refused(t, Backstage.act(b, new Msg.Do(id, Act.VOTE, forB, "")), "b's vote for b");
		refused(t, Backstage.act(a, new Msg.Do(id, Act.VOTE, 7, "")), "a vote for nobody");
		fine(t, Backstage.act(a, new Msg.Do(id, Act.VOTE, forB, "")), "a votes");
		fine(t, Backstage.act(b, new Msg.Do(id, Act.VOTE, forA, "")), "b votes");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.VOTE, forB, "")), "the host votes");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.VOTE, forA, "")), "and thinks again");
		check(t, next(t, host, id) == Beat.DRUM && trophies(a).isEmpty(), "nobody has anything before the envelope opens");
		check(t, next(t, host, id) == Beat.OPEN && trophies(a).isEmpty() && corner(t, 3).live().look() == Slide.Look.OPEN, "the envelope opens");
		check(t, next(t, host, id) == Beat.WINNER, "winner");
		check(t, trophies(a).size() == 1 && trophies(b).isEmpty(), "one trophy, for a");
		Engraving e = trophies(a).getFirst().get(Contests.ENGRAVING);
		check(t, trophies(a).getFirst().is(Contests.CUP.asItem()) && e.award().equals("Best photo") && e.contest().equals("The Golden Pigs"), "engraved: " + e);

		// The second category, in which nobody votes.
		check(t, next(t, host, id) == Beat.CATEGORY && next(t, host, id) == Beat.CANDIDATE && next(t, host, id) == Beat.CANDIDATE, "b was named twice, but is one candidate");
		check(t, next(t, host, id) == Beat.VOTE && next(t, host, id) == Beat.DRUM && next(t, host, id) == Beat.OPEN && next(t, host, id) == Beat.WINNER, "to the envelope");
		check(t, trophies(a).size() == 1 && trophies(b).isEmpty() && Backstage.get(server, id).wins().getLast().who().isEmpty(), "without a vote nobody wins");
		check(t, next(t, host, id) == Beat.END, "end");
		check(t, Backstage.past(server).stream().filter(p -> p.contest().equals("The Golden Pigs")).count() == 1, "one line in the hall of fame");
		check(t, next(t, host, id) == null, "the curtain falls");
		check(t, corner(t, 3).live() == null && corner(t, 3).own().thing().is(Items.CLOCK), "what was on the screen before is back");
		gone(server, host, a, b);
		t.succeed();
	}

	@GameTest(maxTicks = 100) public void theBestSingerGetsThePot(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5), b = player(t, 5.5), c = player(t, 6.5);
		long had = money(a), hadB = money(b), hadC = money(c), hadHost = money(host);
		GlobalPos at = stage(t, host);
		refused(t, Backstage.open(host, Kind.KARAOKE, "Voices", at, hadHost + 1, List.of()), "an entry nobody can pay");
		refused(t, Backstage.open(host, Kind.KARAOKE, "Voices", at, -5, List.of()), "an entry below nothing");
		int id = Backstage.open(host, Kind.KARAOKE, "Voices", at, 30, List.of()).open();
		check(t, id > 0, "opened");
		fine(t, Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, "A song")), "a signs up");
		refused(t, Backstage.act(host, new Msg.Do(id, Act.START)), "one singer alone");
		fine(t, Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, "Another song")), "a chooses another song");
		fine(t, Backstage.act(b, new Msg.Do(id, Act.SIGN_UP, 0, "")), "b signs up");
		fine(t, Backstage.act(c, new Msg.Do(id, Act.SIGN_UP, 0, "")), "c signs up");
		check(t, money(a) == had - 30 && money(b) == hadB - 30 && Backstage.get(server, id).pot() == 90, "everybody has paid once");
		fine(t, Backstage.act(c, new Msg.Do(id, Act.SIGN_OFF)), "c is afraid");
		check(t, money(c) == hadC && Backstage.get(server, id).pot() == 60, "and has the money back");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		refused(t, Backstage.act(c, new Msg.Do(id, Act.SIGN_UP, 0, "")), "the order is drawn");

		check(t, next(t, host, id) == Beat.SING, "the first one sings");
		var before = Backstage.get(server, id).singers();
		fine(t, Backstage.act(host, new Msg.Do(id, Act.LATER, before.get(0).who())), "later");
		check(t, Backstage.get(server, id).singers().equals(List.of(before.get(1), before.get(0))), "the other one is first now");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.LATER, before.get(0).who())), "a double click");
		check(t, Backstage.get(server, id).singers().equals(List.of(before.get(1), before.get(0))), "does not change them back");
		// Another stage, to which the host could take the vote so that nobody is there.
		BlockPos elsewhere = new BlockPos(6, 1, 1);
		t.setBlock(elsewhere, Contests.STAGE);
		Contests.STAGE.setPlacedBy(t.getLevel(), t.absolutePos(elsewhere), t.getBlockState(elsewhere), host, new ItemStack(Contests.STAGE));
		GlobalPos second = GlobalPos.of(t.getLevel().dimension(), t.absolutePos(elsewhere));
		for (int round = 0; round < 2; round++) {
			ServerPlayer on = Backstage.get(server, id).singers().get(round).who().equals(a.getUUID()) ? a : b, other = on == a ? b : a;
			check(t, next(t, host, id) == Beat.VOTE, "vote");
			refused(t, Backstage.act(on, new Msg.Do(id, Act.VOTE, 10, "")), "points for oneself");
			refused(t, Backstage.act(other, new Msg.Do(id, Act.VOTE, 11, "")), "eleven points");
			fine(t, Backstage.act(other, new Msg.Do(id, Act.VOTE, on == a ? 9 : 2, "")), "points");
			fine(t, Backstage.act(host, new Msg.Do(id, Act.VOTE, on == a ? 8 : 3, "")), "points of the host");
			refused(t, Backstage.act(host, new Msg.Do(id, Act.NEXT, Backstage.stamp(Backstage.get(server, id).step()), "")), "the host ends the vote before c has voted");
			refused(t, Backstage.act(host, new Msg.Do(id, second)), "the host takes the vote to another stage");
			fine(t, Backstage.act(c, new Msg.Do(id, Act.VOTE, on == a ? 7 : 4, "")), "points of a listener");
			check(t, next(t, host, id) == Beat.SCORE, "score");
			check(t, Backstage.get(server, id).singers().get(round).points().equals(on == a ? List.of(7, 8, 9) : List.of(2, 3, 4)), "sorted, so that nobody knows whose they are");
			check(t, next(t, host, id) == (round == 0 ? Beat.TABLE : Beat.DRUM), "table or drum");
			if (round == 0) check(t, next(t, host, id) == Beat.SING, "the second one sings");
		}
		t.destroyBlock(elsewhere);
		check(t, next(t, host, id) == Beat.OPEN && money(a) == had - 30, "nobody has the pot before the name is read");
		check(t, next(t, host, id) == Beat.WINNER, "winner");
		check(t, money(a) == had - 30 + 60 && money(b) == hadB - 30, "a has the pot: " + money(a));
		check(t, trophies(a).size() == 1 && trophies(a).getFirst().is(Contests.MICROPHONE.asItem()) && trophies(b).isEmpty(), "and the golden microphone");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.CALL_OFF)), "called off at the end");
		check(t, money(a) == had + 30 && money(b) == hadB - 30, "the pot is not paid twice");
		gone(server, host, a, b, c);
		t.succeed();
	}

	@GameTest(maxTicks = 100) public void nobodyLosesTheirEntry(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5), b = player(t, 5.5);
		long had = money(a), hadB = money(b);
		GlobalPos at = stage(t, host);
		// Called off in the middle.
		int id = Backstage.open(host, Kind.KARAOKE, "", at, 40, List.of()).open();
		check(t, Backstage.get(server, id).title().equals(Kind.KARAOKE.title), "it has a name anyway");
		Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		Backstage.act(b, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		Backstage.act(host, new Msg.Do(id, Act.START));
		next(t, host, id);
		refused(t, Backstage.act(a, new Msg.Do(id, Act.CALL_OFF)), "only the host calls it off");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.CALL_OFF)), "called off");
		check(t, Backstage.get(server, id) == null && money(a) == had && money(b) == hadB, "everybody has their money");
		// The last singer is taken out.
		id = Backstage.open(host, Kind.KARAOKE, "Shy", at, 40, List.of()).open();
		Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		Backstage.act(b, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		Backstage.act(host, new Msg.Do(id, Act.START));
		next(t, host, id);
		UUID first = singer(server, id, 0);
		fine(t, Backstage.act(host, new Msg.Do(id, Act.OUT, first)), "the first one out");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.OUT, first)), "a double click");
		check(t, Backstage.get(server, id).singers().size() == 1 && money(a) + money(b) == had + hadB - 40, "only one is out, and has the money back once");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.OUT, singer(server, id, 0))), "the second one out");
		check(t, Backstage.get(server, id).step().beat() == Beat.END && money(a) == had && money(b) == hadB, "nobody is left, nobody has paid");
		check(t, next(t, host, id) == null, "closed");
		gone(server, host, a, b);
		t.succeed();
	}

	/** Nobody votes, and the host presses the button for the next step in every tick. */
	@GameTest(maxTicks = 1200) public void withoutAVoteTheMoneyComesBack(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5), b = player(t, 5.5);
		long hadA = money(a), hadB = money(b);
		int id = Backstage.open(host, Kind.KARAOKE, "Silence", stage(t, host), 40, List.of()).open();
		Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		Backstage.act(b, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		check(t, money(a) == hadA - 40 && money(b) == hadB - 40, "both have paid");
		outside(host, a, b);
		t.succeedWhen(() -> {
			Contest c = Backstage.get(server, id);
			if (c != null) Backstage.act(host, new Msg.Do(id, Act.NEXT, Backstage.stamp(c.step()), ""));
			check(t, Backstage.get(server, id) == null, "the show is still on");
			check(t, money(a) == hadA && money(b) == hadB && trophies(a).isEmpty() && trophies(b).isEmpty(), "no vote, no winner, and the money is back: " + money(a) + ", " + money(b));
			gone(server, host, a, b);
		});
	}

	/** A tournament has taken everybody in, or the server was started again and the singer is back first. */
	@GameTest(maxTicks = 200) public void aVoteWaitsForTheAudience(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5), b = player(t, 5.5);
		int id = Backstage.open(host, Kind.KARAOKE, "Empty hall", stage(t, host), 0, List.of()).open();
		Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		Backstage.act(b, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		next(t, host, id);
		check(t, next(t, host, id) == Beat.VOTE, "vote");
		ServerPlayer listener = singer(server, id, 0).equals(a.getUUID()) ? b : a;
		outside(host, a, b);
		t.runAfterDelay(80, () -> {
			check(t, Backstage.get(server, id).step().beat() == Beat.VOTE, "nobody was there, so the vote is still open");
			check(t, seen(host, id).voters() == 0, "nobody of another test sits in this hall, or this one says nothing: " + seen(host, id).voters());
			back(listener);
			check(t, seen(listener, id).mayVote() == 1 && seen(listener, id).left() > 300, "whoever comes back may vote and has time for it: " + seen(listener, id).left());
			fine(t, Backstage.act(listener, new Msg.Do(id, Act.VOTE, 7, "")), "seven points");
			check(t, next(t, host, id) == Beat.SCORE && Backstage.get(server, id).singers().getFirst().points().equals(List.of(7)), "they count");
			fine(t, Backstage.act(host, new Msg.Do(id, Act.CALL_OFF)), "called off");
			gone(server, host, a, b);
			t.succeed();
		});
	}

	/** Of two singers alone each has only the points of the other one, so whoever gives fewer would win the pot. */
	@GameTest(maxTicks = 100) public void twoAloneDoNotSingForMoney(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer a = player(t, 1.5), b = player(t, 3.5);
		GlobalPos at = stage(t, a);
		for (long fee : new long[] {30, 0}) {
			int id = Backstage.open(a, Kind.KARAOKE, "Duel", at, fee, List.of()).open();
			fine(t, Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, "")), "a signs up");
			fine(t, Backstage.act(b, new Msg.Do(id, Act.SIGN_UP, 0, "")), "b signs up");
			Msg.Said said = Backstage.act(a, new Msg.Do(id, Act.START));
			if (fee == 0) fine(t, said, "for glory two are enough");
			else {
				refused(t, said, "with money in it they are not");
				ServerPlayer c = player(t, 5.5);
				fine(t, Backstage.act(a, new Msg.Do(id, Act.START)), "with somebody who listens it starts");
				gone(server, c);
			}
			fine(t, Backstage.act(a, new Msg.Do(id, Act.CALL_OFF)), "called off");
		}
		gone(server, a, b);
		t.succeed();
	}

	/** Borrowed just before the show, paid back after it. */
	@GameTest(maxTicks = 100) public void borrowedMoneyMakesNobodyTheRichest(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5), b = player(t, 5.5);
		Money.earn(server, a.getUUID(), 900_000, Money.Source.GIFT, "A loan");
		OWED.put(a.getUUID(), 899_000L);
		Money.earn(server, b.getUUID(), 400_000, Money.Source.GIFT, "Work");
		int id = Backstage.open(host, Kind.AWARDS, "Gold", stage(t, host), 0, List.of(new Msg.Wish("Richest player", Mode.RICHEST))).open();
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		for (int i = 0; i < 10 && Backstage.get(server, id).step().beat() != Beat.WINNER; i++) next(t, host, id);
		Contest.Win win = Backstage.get(server, id).wins().getLast();
		check(t, win.who().equals(List.of(b.getUUID())) && win.text().equals(Money.text(money(b))), "b is the richest: " + win);
		check(t, trophies(b).size() == 1 && trophies(a).isEmpty(), "and has the trophy");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.CALL_OFF)), "called off");
		OWED.remove(a.getUUID());
		for (ServerPlayer p : List.of(a, b)) Money.spend(server, p.getUUID(), money(p), "Back to nothing, for the other tests");
		gone(server, host, a, b);
		t.succeed();
	}

	@GameTest(maxTicks = 100) public void aHostWhoIsGoneIsReplaced(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5);
		GlobalPos at = stage(t, host);
		int id = Backstage.open(host, Kind.AWARDS, "Alone", at, 0, List.of(new Msg.Wish("Best joke", Mode.PERSON))).open();
		fine(t, Backstage.act(host, new Msg.Do(id, Act.ADD_CATEGORY, Mode.THING.ordinal(), "Best cake")), "one more");
		refused(t, Backstage.act(host, new Msg.Do(id, Act.ADD_CATEGORY, 0, "BEST CAKE")), "the same twice");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.REMOVE_CATEGORY, 1, "")), "one less");
		refused(t, Backstage.act(host, new Msg.Do(id, Act.REMOVE_CATEGORY, 2, "")), "none at all");
		refused(t, Backstage.act(a, new Msg.Do(id, Act.TAKE_OVER)), "the host is here");
		gone(server, host);
		fine(t, Backstage.act(a, new Msg.Do(id, Act.TAKE_OVER)), "the host is gone");
		check(t, Backstage.get(server, id).host().equals(a.getUUID()), "a is the host");
		// Without its plate there is no stage, and without a stage there is no show.
		t.destroyBlock(PLATE);
		check(t, Stages.all(server).stream().noneMatch(s -> s.at().equals(at)), "the stage is forgotten");
		a.getInventory().setItem(0, new ItemStack(Items.CAKE));
		fine(t, Backstage.handIn(a, id, 2, a.getUUID(), "", 0), "a cake");
		refused(t, Backstage.act(a, new Msg.Do(id, Act.START)), "no stage");
		fine(t, Backstage.act(a, new Msg.Do(id, Act.CALL_OFF)), "called off");
		gone(server, a);
		t.succeed();
	}

	@GameTest(maxTicks = 100) public void thePictureStaysOnTheWall(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer p = player(t, 1.5);
		stage(t, p);
		wall(t);
		BlockPos middle = t.absolutePos(new BlockPos(3, 3, 6));
		check(t, Stages.area(t.getLevel(), middle).width() == 3 && Stages.area(t.getLevel(), middle).height() == 2, "three by two");
		p.getInventory().setItem(0, new ItemStack(Items.PAINTING, 3));
		p.getInventory().setSelectedSlot(0);
		String no = Stages.change(t.getLevel(), new Msg.Block(middle, Msg.Block.What.SHOW_HAND, "Our first house"), p);
		check(t, no == null && p.getMainHandItem().getCount() == 3, "shown, and still in the hand: " + no);
		check(t, corner(t, 3).getBlockPos().equals(t.absolutePos(new BlockPos(4, 2, 6))), "the corner is at the lower left of who looks at it");
		check(t, corner(t, 3).own().thing().is(Items.PAINTING) && corner(t, 3).own().thing().getCount() == 1, "on the screen");
		for (int x = 2; x < 5; x++) for (int y = 2; y < 4; y++) check(t, t.getBlockState(new BlockPos(x, y, 6)).getValue(ScreenBlock.LIT), "every panel glows");
		// The corner is broken, then the row below, then one is put back.
		t.destroyBlock(new BlockPos(4, 2, 6));
		int held = 0;
		for (int x = 2; x < 5; x++) for (int y = 2; y < 4; y++) if (t.getLevel().getBlockEntity(t.absolutePos(new BlockPos(x, y, 6))) instanceof ScreenBlockEntity be && be.own() != null) held++;
		check(t, held == 1, "the picture has moved to another panel, once: " + held);
		t.setBlock(new BlockPos(4, 2, 6), Contests.SCREEN.defaultBlockState().setValue(ScreenBlock.FACING, Direction.NORTH));
		check(t, corner(t, 3).getBlockPos().equals(t.absolutePos(new BlockPos(4, 2, 6))) && corner(t, 3).own() != null && corner(t, 3).own().big().equals("Our first house"), "and back into the corner");
		// Saved and read again.
		Tag saved = corner(t, 3).saveWithoutMetadata(t.getLevel().registryAccess());
		check(t, saved.toString().contains("Our first house") && saved.toString().contains("painting"), "saved: " + saved);
		no = Stages.change(t.getLevel(), new Msg.Block(middle, Msg.Block.What.CLEAR, ""), p);
		check(t, no == null && corner(t, 3).own() == null && !t.getBlockState(new BlockPos(2, 2, 6)).getValue(ScreenBlock.LIT), "taken down, dark");
		gone(server, p);
		t.succeed();
	}

	@GameTest(maxTicks = 100) public void aTrophyKeepsItsWords(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer p = player(t, 1.5);
		t.setBlock(new BlockPos(3, 0, 3), Blocks.STONE);
		ItemStack cup = new ItemStack(Contests.CUP);
		Engraving words = new Engraving("Best photo", "Alex", "The Golden Pigs", 3);
		cup.set(Contests.ENGRAVING, words);
		BlockPos at = new BlockPos(3, 1, 3);
		t.setBlock(at, Contests.CUP);
		Contests.CUP.setPlacedBy(t.getLevel(), t.absolutePos(at), t.getBlockState(at), p, cup);
		t.destroyBlock(at);
		List<ItemEntity> dropped = t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(at)).inflate(2), e -> e.getItem().is(Contests.CUP.asItem()));
		check(t, dropped.size() == 1 && words.equals(dropped.getFirst().getItem().get(Contests.ENGRAVING)), "one cup with its words: " + dropped.size());
		dropped.forEach(ItemEntity::discard);
		gone(server, p);
		t.succeed();
	}

	/** What goes over the wire and into the save file must come back the same. */
	@GameTest(maxTicks = 100) public void nothingGetsLostOnTheWay(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5);
		GlobalPos at = stage(t, host);
		int id = Backstage.open(host, Kind.AWARDS, "Wire", at, 0, List.of(new Msg.Wish("Best photo", Mode.THING), new Msg.Wish("Best friend", Mode.PERSON), new Msg.Wish("Richest player", Mode.RICHEST))).open();
		a.getInventory().setItem(0, new ItemStack(Items.FILLED_MAP));
		Backstage.handIn(a, id, 1, a.getUUID(), "A map", 0);
		Backstage.handIn(host, id, 2, a.getUUID(), "Because", Msg.HandIn.NONE);
		for (int i = 0; i < 30; i++) {
			Contest c = Backstage.get(server, id);
			if (c == null) break;
			for (ServerPlayer p : List.of(host, a)) {
				RegistryFriendlyByteBuf one = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess()), two = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
				Msg.State.CODEC.encode(one, Backstage.state(p));
				byte[] sent = Arrays.copyOf(one.array(), one.writerIndex());
				Msg.State read = Msg.State.CODEC.decode(one);
				check(t, one.readableBytes() == 0, "read to the end");
				Msg.State.CODEC.encode(two, read);
				check(t, Arrays.equals(sent, Arrays.copyOf(two.array(), two.writerIndex())), "the same message at " + c.step());
			}
			Codec<Contest> codec = Contest.CODEC;
			var ops = RegistryOps.create(NbtOps.INSTANCE, server.registryAccess());
			Tag saved = codec.encodeStart(ops, c).getOrThrow();
			check(t, saved.equals(codec.encodeStart(ops, codec.parse(ops, saved).getOrThrow()).getOrThrow()), "the same in the save file at " + c.step());
			if (i == 0) fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start"); else next(t, host, id);
		}
		if (Backstage.get(server, id) != null) Backstage.act(host, new Msg.Do(id, Act.CALL_OFF));
		gone(server, host, a);
		t.succeed();
	}

	/** Whoever is in a tournament has only copies in the pocket and must not get at the real money. */
	@GameTest(maxTicks = 100) public void whoIsInATournamentIsNotHere(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5), b = player(t, 5.5);
		long had = money(a);
		GlobalPos at = stage(t, host);
		wall(t);
		int id = Backstage.open(host, Kind.KARAOKE, "Away", at, 10, List.of()).open();
		PLAYING.add(a.getUUID());
		a.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
		refused(t, Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, "")), "signs up");
		refused(t, Backstage.open(a, Kind.AWARDS, "Copy", at, 0, List.of(new Msg.Wish("Best photo", Mode.THING))), "opens a contest");
		check(t, money(a) == had, "nothing is paid");
		PLAYING.clear();
		fine(t, Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, "")), "a is back");
		fine(t, Backstage.act(b, new Msg.Do(id, Act.SIGN_UP, 0, "")), "b signs up");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		next(t, host, id);
		if (!singer(server, id, 0).equals(a.getUUID())) Backstage.act(host, new Msg.Do(id, Act.LATER, b.getUUID()));
		check(t, next(t, host, id) == Beat.VOTE && seen(b, id).mayVote() == 1 && seen(a, id).mayVote() == 0, "b may vote, a sings");
		PLAYING.add(b.getUUID());
		check(t, seen(b, id).mayVote() == 0, "not from a tournament");
		refused(t, Backstage.act(b, new Msg.Do(id, Act.VOTE, 1, "")), "a vote out of a tournament");
		PLAYING.add(host.getUUID());
		fine(t, Backstage.act(a, new Msg.Do(id, Act.TAKE_OVER)), "the host is in a tournament, so somebody else goes on");
		PLAYING.clear();
		// From outside the hall nobody votes, and whoever comes in later may.
		Vec3 seat = b.position();
		b.snapTo(seat.x + 100, seat.y, seat.z, 0, 0);
		check(t, seen(b, id).mayVote() == 0, "too far away");
		refused(t, Backstage.act(b, new Msg.Do(id, Act.VOTE, 5, "")), "a vote from far away");
		b.snapTo(seat.x, seat.y, seat.z, 0, 0);
		check(t, seen(b, id).mayVote() == 1, "back in the hall");
		fine(t, Backstage.act(a, new Msg.Do(id, Act.CALL_OFF)), "called off");
		check(t, money(a) == had, "the money is back");
		gone(server, host, a, b);
		t.succeed();
	}

	/** The pockets are full: the trophy waits until there is room, and comes once. */
	@GameTest(maxTicks = 200) public void aTrophyDoesNotGetLostInFullPockets(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5);
		GlobalPos at = stage(t, host);
		int id = Backstage.open(host, Kind.AWARDS, "Full", at, 0, List.of(new Msg.Wish("Best cake", Mode.THING))).open();
		// Whoever builds in creative mode has room for everything.
		a.getAbilities().instabuild = false;
		for (int i = 0; i < a.getInventory().getContainerSize(); i++) a.getInventory().setItem(i, new ItemStack(Items.CAKE));
		fine(t, Backstage.handIn(a, id, 1, a.getUUID(), "", 0), "a cake");
		for (int wrong : new int[] {-3, 999, Integer.MIN_VALUE, Integer.MAX_VALUE}) refused(t, Backstage.handIn(host, id, 1, host.getUUID(), "", wrong), "slot " + wrong);
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		for (int i = 0; i < 10 && Backstage.get(server, id).step().beat() != Beat.WINNER; i++) next(t, host, id);
		AABB near = new AABB(a.blockPosition()).inflate(4);
		List<ItemEntity> dropped = t.getLevel().getEntitiesOfClass(ItemEntity.class, near, e -> e.getItem().has(Contests.ENGRAVING));
		check(t, trophies(a).isEmpty() && dropped.isEmpty() && Give.waiting(server, a.getUUID()) == 1, "one trophy waits: " + trophies(a).size() + " in the pockets, " + dropped.size() + " on the floor, " + Give.waiting(server, a.getUUID()) + " waiting");
		check(t, a.getInventory().getItem(0).is(Items.CAKE), "and nothing was thrown out for it");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.CALL_OFF)), "called off");
		outside(host, a);
		a.getInventory().setItem(3, ItemStack.EMPTY);
		a.getInventory().setItem(4, ItemStack.EMPTY);
		// Long enough for it to come twice.
		t.runAfterDelay(65, () -> {
			check(t, trophies(a).size() == 1 && Give.waiting(server, a.getUUID()) == 0, "now it is there, once: " + trophies(a).size());
			gone(server, host, a);
			t.succeed();
		});
	}

	/** Seven panels above each other are two screens. One more at the bottom moves the border between them. */
	@GameTest(maxTicks = 100) public void aWallThatGrowsKeepsItsPictures(GameTestHelper t) {
		BlockState panel = Contests.SCREEN.defaultBlockState().setValue(ScreenBlock.FACING, Direction.NORTH);
		for (int y = 2; y < 8; y++) t.setBlock(new BlockPos(3, y, 6), panel);
		BlockPos low = t.absolutePos(new BlockPos(3, 2, 6)), high = t.absolutePos(new BlockPos(3, 7, 6));
		Stages.own(t.getLevel(), high, Slide.still(new ItemStack(Items.CLOCK), "Tower"));
		check(t, Stages.corner(t.getLevel(), high).equals(low), "one screen of six");
		t.setBlock(new BlockPos(3, 1, 6), panel);
		check(t, Stages.corner(t.getLevel(), low).equals(low.below()) && Stages.corner(t.getLevel(), high).equals(high), "six and one");
		int held = 0;
		for (int y = 1; y < 8; y++) {
			boolean lit = t.getBlockState(new BlockPos(3, y, 6)).getValue(ScreenBlock.LIT);
			if (((ScreenBlockEntity) t.getLevel().getBlockEntity(t.absolutePos(new BlockPos(3, y, 6)))).own() != null) held++;
			check(t, lit == y < 7, "panel " + y + " glows: " + lit);
		}
		check(t, held == 1, "the picture is there once: " + held);
		// The menu of a panel is open while somebody breaks it.
		t.destroyBlock(new BlockPos(3, 7, 6));
		check(t, Stages.corner(t.getLevel(), high).equals(high) && Stages.area(t.getLevel(), high).width() == 1, "a panel that is gone is no reason to fall over");
		t.succeed();
	}

	/** The host goes to bed in the middle of the vote, and the winner as well: the rest goes on by itself, and nobody gets anything twice. */
	@GameTest(maxTicks = 600) public void theVoteEndsWithoutTheHost(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5), a = player(t, 3.5), b = player(t, 5.5);
		long hadA = money(a), hadB = money(b);
		GlobalPos at = stage(t, host);
		int id = Backstage.open(host, Kind.KARAOKE, "Night shift", at, 20, List.of()).open();
		Backstage.act(a, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		Backstage.act(b, new Msg.Do(id, Act.SIGN_UP, 0, ""));
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		next(t, host, id);
		if (!singer(server, id, 0).equals(a.getUUID())) Backstage.act(host, new Msg.Do(id, Act.LATER, b.getUUID()));
		next(t, host, id);
		fine(t, Backstage.act(b, new Msg.Do(id, Act.VOTE, 9, "")), "b gives nine points");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.VOTE, 5, "")), "the host five");
		while (Backstage.get(server, id).step().beat() != Beat.SING) next(t, host, id);
		check(t, next(t, host, id) == Beat.VOTE, "the second vote");
		fine(t, Backstage.act(a, new Msg.Do(id, Act.VOTE, 4, "")), "a gives four");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.VOTE, 5, "")), "the host five again");
		check(t, next(t, host, id) == Beat.SCORE && next(t, host, id) == Beat.DRUM, "the drum");
		gone(server, host, a);
		outside(b);
		t.succeedWhen(() -> {
			Contest c = Backstage.get(server, id);
			check(t, c != null && c.step().beat() == Beat.WINNER, "the name is read without the host");
			check(t, Money.balance(server, a.getUUID()) == hadA + 20 && Money.balance(server, b.getUUID()) == hadB - 20, "a has the pot, although a is not here");
			check(t, c.pot() == 0 && c.wins().size() == 1 && c.wins().getFirst().who().equals(List.of(a.getUUID())), "paid once");
			fine(t, Backstage.act(b, new Msg.Do(id, Act.TAKE_OVER)), "b takes over");
			fine(t, Backstage.act(b, new Msg.Do(id, Act.CALL_OFF)), "and closes");
			check(t, Money.balance(server, a.getUUID()) == hadA + 20 && Money.balance(server, b.getUUID()) == hadB - 20, "nothing is paid twice");
			gone(server, b);
		});
	}

	/** A show must not stay on a screen that no longer belongs to its stage, and light without a picture goes out. */
	@GameTest(maxTicks = 200) public void aScreenGoesToTheNearerStage(GameTestHelper t) {
		MinecraftServer server = t.getLevel().getServer();
		ServerPlayer host = player(t, 1.5);
		GlobalPos at = stage(t, host);
		wall(t);
		Stages.own(t.getLevel(), t.absolutePos(new BlockPos(3, 2, 6)), Slide.still(new ItemStack(Items.CLOCK), "Our hall"));
		host.getInventory().setItem(0, new ItemStack(Items.CAKE));
		int id = Backstage.open(host, Kind.AWARDS, "Moving", at, 0, List.of(new Msg.Wish("Best cake", Mode.THING))).open();
		fine(t, Backstage.handIn(host, id, 1, host.getUUID(), "", 0), "a cake");
		fine(t, Backstage.act(host, new Msg.Do(id, Act.START)), "start");
		check(t, corner(t, 3).live() != null, "the show is on");
		outside(host);
		BlockPos nearer = new BlockPos(3, 1, 4);
		t.setBlock(nearer, Contests.STAGE);
		Contests.STAGE.setPlacedBy(t.getLevel(), t.absolutePos(nearer), t.getBlockState(nearer), host, new ItemStack(Contests.STAGE));
		t.runAfterDelay(100, () -> {
			check(t, corner(t, 3).live() == null && corner(t, 3).own().thing().is(Items.CLOCK), "the picture of the hall is back");
			t.destroyBlock(nearer);
			fine(t, Backstage.act(host, new Msg.Do(id, Act.CALL_OFF)), "called off");
			gone(server, host);
			t.succeed();
		});
	}

	@GameTest public void nobodyRingsAllPhonesAgainAndAgain(GameTestHelper t) {
		ServerPlayer host = player(t, 1.5);
		var stage = stage(t, host);
		for (int i = 0; i < 2; i++) {
			int id = Backstage.open(host, Kind.AWARDS, "Again", stage, 0, List.of(new Msg.Wish("Funniest", Mode.PERSON))).open();
			fine(t, Backstage.act(host, new Msg.Do(id, Act.CALL_OFF)), "called off");
		}
		refused(t, Backstage.open(host, Kind.AWARDS, "Again", stage, 0, List.of(new Msg.Wish("Funniest", Mode.PERSON))), "a third one right after two that were called off");
		gone(host.level().getServer(), host);
		t.succeed();
	}
}
