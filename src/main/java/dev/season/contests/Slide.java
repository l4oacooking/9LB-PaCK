package dev.season.contests;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * What a showcase screen shows. The players' games make a picture of it.
 * @param top a small line at the top @param big the words that matter @param small a line below them @param thing shown as large as it fits
 * @param start and @param end times of the world ({@code getGameTime}), for things that move and for the countdown; end 0 = none
 * @param done and @param of "2 of 5", or how many have voted
 */
public record Slide(Look look, String top, String big, String small, ItemStack thing, List<Row> rows, long start, long end, int done, int of) {
	public enum Look {
		/** Something somebody has put on the screen. */ STILL,
		/** A curtain with a title. */ TITLE,
		/** A candidate. */ CANDIDATE,
		/** Everybody votes: the candidates by number. */ VOTE,
		/** Everybody gives points. */ RATE,
		/** The envelope, before it opens. */ DRUM,
		/** The envelope opens and the card comes out. */ OPEN,
		/** The winner in the light. */ WINNER,
		/** Who sings now. */ SING,
		/** The cards of the jury. */ SCORE,
		/** A list. */ TABLE
	}

	/** @param gold stands out @param thing a small picture beside it */
	public record Row(String left, String right, boolean gold, ItemStack thing) {
		public Row(String left, String right, boolean gold) { this(left, right, gold, ItemStack.EMPTY); }
		static final Codec<Row> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("left").forGetter(Row::left), Codec.STRING.optionalFieldOf("right", "").forGetter(Row::right),
			Codec.BOOL.optionalFieldOf("gold", false).forGetter(Row::gold), Named.THING.forGetter(Row::thing)).apply(i, Row::new));
		boolean same(Row o) { return left.equals(o.left) && right.equals(o.right) && gold == o.gold && ItemStack.matches(thing, o.thing); }
	}

	public static final Codec<Slide> CODEC = RecordCodecBuilder.create(i -> i.group(Named.of(Look.values(), Look.STILL).fieldOf("look").forGetter(Slide::look),
		Codec.STRING.optionalFieldOf("top", "").forGetter(Slide::top), Codec.STRING.optionalFieldOf("big", "").forGetter(Slide::big), Codec.STRING.optionalFieldOf("small", "").forGetter(Slide::small),
		Named.THING.forGetter(Slide::thing), Row.CODEC.listOf().optionalFieldOf("rows", List.of()).forGetter(Slide::rows),
		Codec.LONG.optionalFieldOf("start", 0L).forGetter(Slide::start), Codec.LONG.optionalFieldOf("end", 0L).forGetter(Slide::end),
		Codec.INT.optionalFieldOf("done", 0).forGetter(Slide::done), Codec.INT.optionalFieldOf("of", 0).forGetter(Slide::of)).apply(i, Slide::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, Slide> STREAM = ByteBufCodecs.fromCodecWithRegistriesTrusted(CODEC);

	/** A thing or a line of text without a show. */
	public static Slide still(ItemStack thing, String text) { return new Slide(Look.STILL, "", text, "", thing, List.of(), 0, 0, 0, 0); }
	Slide words(Look look, String top, String big, String small) { return new Slide(look, top, big, small, thing, rows, start, end, done, of); }
	Slide thing(ItemStack stack) { return new Slide(look, top, big, small, stack, rows, start, end, done, of); }
	Slide rows(List<Row> list) { return new Slide(look, top, big, small, thing, list, start, end, done, of); }
	Slide count(int done, int of) { return new Slide(look, top, big, small, thing, rows, start, end, done, of); }
	/** Whether nothing would look different. Two stacks are never equal by themselves. */
	public boolean same(Slide o) {
		return o != null && look == o.look && top.equals(o.top) && big.equals(o.big) && small.equals(o.small) && ItemStack.matches(thing, o.thing) && sameRows(o) && start == o.start && end == o.end && done == o.done && of == o.of;
	}

	private boolean sameRows(Slide o) {
		if (rows.size() != o.rows.size()) return false;
		for (int i = 0; i < rows.size(); i++) if (!rows.get(i).same(o.rows.get(i))) return false;
		return true;
	}

	/** A copy to look at: what is inside is nobody's business and would make every message large. */
	public static ItemStack copy(ItemStack stack) {
		ItemStack s = stack.copyWithCount(1);
		s.remove(DataComponents.CONTAINER);
		s.remove(DataComponents.CONTAINER_LOOT);
		s.remove(DataComponents.BUNDLE_CONTENTS);
		s.remove(DataComponents.BLOCK_ENTITY_DATA);
		s.remove(DataComponents.WRITABLE_BOOK_CONTENT);
		s.remove(DataComponents.WRITTEN_BOOK_CONTENT);
		s.remove(DataComponents.BEES);
		return s;
	}
}
