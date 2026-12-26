package dev.season.contests;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.DynamicOps;
import dev.season.contests.Contest.Category;
import dev.season.contests.Contest.Entry;
import dev.season.contests.Contest.Kind;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Contest.Show;
import dev.season.contests.Contest.Singer;
import dev.season.contests.Contest.Win;
import dev.season.contests.Script.Beat;
import dev.season.contests.Script.Step;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ContestTest {
	private static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3), D = new UUID(0, 4);
	private static DynamicOps<Tag> ops;

	@BeforeAll static void start() {
		Mc.start();
		ops = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).createSerializationContext(NbtOps.INSTANCE);
	}

	private static Entry entry(int category, UUID by, UUID who, String text, ItemStack thing) { return new Entry(category, by, who, text, thing, 0); }
	private static Contest contest(Kind kind, List<Category> categories, List<Entry> entries, List<Singer> singers, Step step) {
		return new Contest(7, kind, "The Golden Pigs", A, GlobalPos.of(Level.OVERWORLD, new BlockPos(1, 2, 3)), 40, 500, categories, entries, singers, new Show(step, 510, 520, Map.of(B, 1)), List.of(new Win("Best cake", List.of(C), "Yum", new ItemStack(Items.CAKE))));
	}
	private static Contest karaoke(Step step, Singer... singers) { return contest(Kind.KARAOKE, List.of(), List.of(), List.of(singers), step); }

	@Test void everybodyWhoWasNamedIsOneCandidate() {
		Contest c = contest(Kind.AWARDS, List.of(new Category(1, "Biggest thief", Mode.PERSON), new Category(2, "Best photo", Mode.THING)), List.of(
			entry(1, A, B, "", ItemStack.EMPTY), entry(1, C, D, "All my carrots", ItemStack.EMPTY), entry(1, D, B, "My cow", new ItemStack(Items.MAP)),
			entry(2, A, B, "Sunset", new ItemStack(Items.MAP)), entry(2, C, B, "Sunrise", new ItemStack(Items.MAP))), List.of(), new Step(Beat.VOTE, 0, 0));
		assertEquals(List.of(B, D), Contest.each(c.candidates(0), Entry::who));
		assertEquals("My cow", c.candidates(0).getFirst().text(), "the first words anybody wrote about them");
		assertTrue(c.candidates(0).getFirst().thing().is(Items.MAP));
		assertEquals(2, c.candidates(1).size(), "two photos of one player are two candidates");
		assertEquals(List.of(new Script.Round(2, true), new Script.Round(2, true)), c.rounds());
	}

	@Test void nobodyVotesForThemselves() {
		List<Category> both = List.of(new Category(1, "Biggest thief", Mode.PERSON), new Category(2, "Best photo", Mode.THING));
		List<Entry> entries = List.of(entry(1, A, B, "", ItemStack.EMPTY), entry(1, B, C, "", ItemStack.EMPTY), entry(2, A, B, "", new ItemStack(Items.MAP)), entry(2, C, C, "", new ItemStack(Items.MAP)));
		Contest thief = contest(Kind.AWARDS, both, entries, List.of(), new Step(Beat.VOTE, 0, 0)), photo = contest(Kind.AWARDS, both, entries, List.of(), new Step(Beat.VOTE, 1, 0));
		assertTrue(thief.fits(A, 0), "who names somebody may also vote for them");
		assertFalse(thief.fits(B, 0));
		assertTrue(thief.fits(B, 1));
		assertFalse(photo.fits(A, 0), "handed in by A");
		assertFalse(photo.fits(B, 0), "made by B");
		assertTrue(photo.fits(A, 1) && photo.fits(B, 1) && photo.fits(C, 0) && !photo.fits(C, 1));
		for (int wrong : new int[] {-1, 2, 99, Integer.MIN_VALUE, Integer.MAX_VALUE}) assertFalse(photo.fits(D, wrong), "a vote for " + wrong);
		assertFalse(contest(Kind.AWARDS, both, entries, List.of(), new Step(Beat.CANDIDATE, 1, 0)).fits(D, 0), "no vote is on");
		Contest alone = contest(Kind.AWARDS, both, List.of(entry(2, A, B, "", new ItemStack(Items.MAP)), entry(2, B, A, "", new ItemStack(Items.MAP))), List.of(), new Step(Beat.VOTE, 1, 0));
		assertFalse(alone.mayVote(A), "A has something to do with both photos");
	}

	@Test void pointsAreFromOneToTen() {
		Contest c = karaoke(new Step(Beat.VOTE, 1, 0), new Singer(A, "", 40, List.of()), new Singer(B, "", 40, List.of()));
		assertTrue(c.fits(A, 1) && c.fits(A, 10) && c.fits(C, 5));
		for (int wrong : new int[] {0, -1, 11, Integer.MAX_VALUE}) assertFalse(c.fits(A, wrong));
		assertFalse(c.fits(B, 5), "B sings");
		assertEquals(80, c.pot());
	}

	/** Asking for somebody who is not on the list is the normal case: everybody who signs up does it. */
	@Test void whoIsNotOnTheListHasNoPlace() {
		assertEquals(-1, contest(Kind.KARAOKE, List.of(), List.of(), List.of(), Step.PREPARE).at(A));
		Contest c = karaoke(Step.PREPARE, new Singer(B, "", 40, List.of())).singers(List.of(new Singer(B, "", 40, List.of()), new Singer(C, "", 40, List.of())));
		assertEquals(-1, c.at(A));
		assertEquals(0, c.at(B));
		assertEquals(1, c.at(C));
	}

	private static Tag save(Contest c) { return Contest.CODEC.listOf().encodeStart(ops, List.of(c)).getOrThrow(); }
	private static Contest load(Tag t) { return Contest.CODEC.listOf().parse(ops, t).getOrThrow().getFirst(); }

	@Test void savedAndReadAgain() {
		ItemStack photo = new ItemStack(Items.FILLED_MAP);
		photo.set(DataComponents.CUSTOM_NAME, Component.literal("Sunset"));
		Contest c = contest(Kind.AWARDS, List.of(new Category(3, "Best photo", Mode.THING), new Category(4, "Richest player", Mode.RICHEST)), List.of(entry(3, A, B, "Sunset", photo), new Entry(4, C, C, "", ItemStack.EMPTY, 1234567890123L)),
			List.of(new Singer(D, "A song", 40, List.of(3, 9))), new Step(Beat.OPEN, 1, 0));
		Contest back = load(save(c));
		assertEquals(save(c), save(back));
		assertEquals(c.show(), back.show());
		assertEquals(c.singers(), back.singers());
		assertEquals(c.categories(), back.categories());
		assertEquals(1234567890123L, back.entries().get(1).worth());
		assertTrue(ItemStack.matches(photo, back.entries().getFirst().thing()));
	}

	/** Somebody plays without Groovebox once, or a thing gets another name: the entry fees must survive that. */
	@Test void aThingThatIsGoneDoesNotTakeTheMoneyWithIt() {
		Contest c = contest(Kind.KARAOKE, List.of(new Category(1, "Best photo", Mode.THING)), List.of(entry(1, A, B, "Sunset", new ItemStack(Items.MAP))), List.of(new Singer(D, "A song", 40, List.of())), new Step(Beat.SING, 0, 0));
		CompoundTag saved = (CompoundTag) ((net.minecraft.nbt.ListTag) save(c)).get(0);
		((CompoundTag) saved.getListOrEmpty("entries").get(0)).getCompoundOrEmpty("thing").putString("id", "groovebox:photo");
		((CompoundTag) saved.getListOrEmpty("wins").get(0)).getCompoundOrEmpty("thing").putString("id", "nobody:knows");
		net.minecraft.nbt.ListTag all = new net.minecraft.nbt.ListTag();
		all.add(saved);
		assertTrue(all.toString().contains("groovebox:photo") && all.toString().contains("nobody:knows"));
		Contest back = load(all);
		assertEquals(40, back.pot());
		assertTrue(back.entries().getFirst().thing().isEmpty());
		assertEquals("Sunset", back.entries().getFirst().text());
		assertEquals(List.of(C), back.wins().getFirst().who());
	}

	@Test void whatIsInsideStaysPrivate() {
		ItemStack box = new ItemStack(Items.SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 64))));
		ItemStack shown = Slide.copy(box);
		assertFalse(shown.has(DataComponents.CONTAINER));
		assertTrue(box.has(DataComponents.CONTAINER), "the real one keeps everything");
		assertEquals(1, Slide.copy(new ItemStack(Items.DIAMOND, 64)).getCount());
	}

	@Test void slidesAreComparedByWhatOneSees() {
		Slide a = Slide.still(new ItemStack(Items.MAP), "Home"), b = Slide.still(new ItemStack(Items.MAP), "Home");
		assertTrue(a.same(b));
		assertFalse(a.same(Slide.still(new ItemStack(Items.CAKE), "Home")));
		assertFalse(a.same(b.rows(List.of(new Slide.Row("x", "", false)))));
		assertTrue(b.rows(List.of(new Slide.Row("x", "", false))).same(a.rows(List.of(new Slide.Row("x", "", false)))));
		assertFalse(a.same(null));
	}

	private static <M> void sameAfterTheWire(StreamCodec<RegistryFriendlyByteBuf, M> codec, M m) {
		RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
		codec.encode(b, m);
		assertEquals(m, codec.decode(b));
		assertEquals(0, b.readableBytes(), "read to the end");
	}
	@Test void clicksArriveAsTheyWereSent() {
		GlobalPos hall = GlobalPos.of(Level.NETHER, new BlockPos(-3000, 70, 12));
		sameAfterTheWire(Msg.Do.CODEC, new Msg.Do(7, Msg.Act.OUT, B));
		sameAfterTheWire(Msg.Do.CODEC, new Msg.Do(7, hall));
		sameAfterTheWire(Msg.Do.CODEC, new Msg.Do(Integer.MAX_VALUE, Msg.Act.VOTE, Integer.MIN_VALUE, "x".repeat(200)));
		sameAfterTheWire(Msg.HandIn.CODEC, new Msg.HandIn(7, 2, C, "Sunset", Msg.HandIn.KEEP));
		sameAfterTheWire(Msg.Open.CODEC, new Msg.Open(Kind.AWARDS, "Night", hall, -5, List.of(new Msg.Wish("Best photo", Mode.THING), new Msg.Wish("Biggest thief", Mode.PERSON))));
		assertThrows(RuntimeException.class, () -> sameAfterTheWire(Msg.Do.CODEC, new Msg.Do(7, Msg.Act.SIGN_UP, 0, "x".repeat(201))));
	}
}
