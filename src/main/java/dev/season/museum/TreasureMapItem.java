package dev.season.museum;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** The map to one buried chest. It only knows the number of the hunt; the picture comes from the server when somebody unfolds it. */
public final class TreasureMapItem extends Item {
	public record Paper(int hunt, String title, String by) {
		public static final Codec<Paper> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("hunt").forGetter(Paper::hunt), Codec.STRING.fieldOf("title").forGetter(Paper::title), Codec.STRING.optionalFieldOf("by", "").forGetter(Paper::by)).apply(i, Paper::new));
		public static final StreamCodec<ByteBuf, Paper> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, Paper::hunt, ByteBufCodecs.STRING_UTF8, Paper::title, ByteBufCodecs.STRING_UTF8, Paper::by, Paper::new);
	}

	public TreasureMapItem(Properties p) { super(p); }

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer p) Hunts.look(p, player.getItemInHand(hand));
		return InteractionResult.SUCCESS;
	}

	@Override public Component getName(ItemStack stack) {
		Paper p = stack.get(Museum.MAP);
		return p == null ? super.getName(stack) : Component.literal("Map: " + p.title);
	}

	@Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		Paper p = stack.get(Museum.MAP);
		if (p == null) return;
		out.accept(Component.literal("Drawn by " + p.by).withStyle(ChatFormatting.GRAY));
		out.accept(Component.literal("Carry it, dig at the X, and the chest opens.").withStyle(ChatFormatting.DARK_GRAY));
		out.accept(Component.literal("Right-click: unfold it").withStyle(ChatFormatting.YELLOW));
	}
}
