package dev.season.races;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** The track book: right-click the start, the checkpoints in order and the finish to make a track of them. In the air it opens the settings. */
public final class BookItem extends Item {
	/** The track a book is for, with the name it had when it was written down. */
	public record Link(UUID track, String name) {
		static final Codec<Link> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("track").forGetter(Link::track), Codec.STRING.optionalFieldOf("name", "").forGetter(Link::name)).apply(i, Link::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Link> STREAM = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Link::track, ByteBufCodecs.STRING_UTF8, Link::name, Link::new);
	}

	public BookItem(Properties p) { super(p); }

	static UUID track(ItemStack stack) { Link l = stack.get(Races.LINK); return l == null ? null : l.track; }

	@Override public Component getName(ItemStack stack) {
		Link l = stack.get(Races.LINK);
		return l == null || l.name.isEmpty() ? super.getName(stack) : Component.translatable("item.season.races_track_book.of", l.name);
	}

	@Override public InteractionResult useOn(UseOnContext c) {
		BlockPos pos = c.getClickedPos();
		BlockState s = c.getLevel().getBlockState(pos);
		if (!(s.getBlock() instanceof PlateBlock) && !(s.getBlock() instanceof BoardBlock)) return InteractionResult.PASS;
		if (c.getPlayer() instanceof ServerPlayer p) Tracks.write(p, c.getItemInHand(), pos, s);
		return InteractionResult.SUCCESS;
	}

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer p) Tracks.openBook(p, player.getItemInHand(hand));
		return InteractionResult.SUCCESS;
	}
}
