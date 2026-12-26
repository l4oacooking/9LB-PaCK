package dev.season.workers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * What is marked with a marking stick; it stays on the stick, so the glowing box needs no messages of its own.
 * @param worker whose stick it is @param dim where the marks are @param up blocks added above the corners @param down below them @param chest where the things go
 */
public record Plan(Optional<UUID> worker, String name, Optional<ResourceKey<Level>> dim, Optional<BlockPos> a, Optional<BlockPos> b, int up, int down, Optional<BlockPos> chest) {
	public static final Codec<Plan> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.optionalFieldOf("worker").forGetter(Plan::worker), Codec.STRING.optionalFieldOf("name", "").forGetter(Plan::name),
		Level.RESOURCE_KEY_CODEC.optionalFieldOf("dim").forGetter(Plan::dim), BlockPos.CODEC.optionalFieldOf("a").forGetter(Plan::a), BlockPos.CODEC.optionalFieldOf("b").forGetter(Plan::b),
		Codec.INT.optionalFieldOf("up", 0).forGetter(Plan::up), Codec.INT.optionalFieldOf("down", 0).forGetter(Plan::down), BlockPos.CODEC.optionalFieldOf("chest").forGetter(Plan::chest)).apply(i, Plan::new));
	public static final StreamCodec<ByteBuf, Plan> STREAM = ByteBufCodecs.fromCodec(CODEC);
	public static final Plan EMPTY = new Plan(Optional.empty(), "", Optional.empty(), Optional.empty(), Optional.empty(), 0, 0, Optional.empty());

	public Plan of(UUID worker, String name) { return new Plan(Optional.of(worker), name, dim, a, b, up, down, chest); }
	public Plan cleared() { return new Plan(worker, name, Optional.empty(), Optional.empty(), Optional.empty(), 0, 0, Optional.empty()); }
	/** The hole is done or paid, the chest may stay for the next time. */
	public Plan withoutCorners() { return new Plan(worker, name, dim, Optional.empty(), Optional.empty(), 0, 0, chest); }
	public Plan tall(int up, int down) { return new Plan(worker, name, dim, a, b, up, down, chest); }

	/** The next corner: the first, then the second, and after that the second moves. Marks in another world are forgotten. */
	public Plan corner(ResourceKey<Level> level, BlockPos pos) {
		if (!level.equals(dim.orElse(null))) return new Plan(worker, name, Optional.of(level), Optional.of(pos), Optional.empty(), 0, 0, Optional.empty());
		if (a.isEmpty()) return new Plan(worker, name, dim, Optional.of(pos), Optional.empty(), 0, 0, chest);
		int[] more = Box.room(Math.abs(a.get().getY() - pos.getY()) + 1, up, down);
		return new Plan(worker, name, dim, a, Optional.of(pos), more[0], more[1], chest);
	}

	public Plan chest(ResourceKey<Level> level, BlockPos pos) {
		if (!level.equals(dim.orElse(null))) return new Plan(worker, name, Optional.of(level), Optional.empty(), Optional.empty(), 0, 0, Optional.of(pos));
		return new Plan(worker, name, dim, a, b, up, down, Optional.of(pos));
	}

	public boolean complete() { return dim.isPresent() && a.isPresent() && b.isPresent(); }

	/** The two corners without the added height, or nothing while one is missing. */
	public Optional<Box> corners() { return complete() ? Optional.of(Box.of(a.get().getX(), a.get().getY(), a.get().getZ(), b.get().getX(), b.get().getY(), b.get().getZ())) : Optional.empty(); }
	public Optional<Box> box(Level level) { return corners().map(x -> x.grown(up, down, level.getMinY(), level.getMaxY())); }
}
