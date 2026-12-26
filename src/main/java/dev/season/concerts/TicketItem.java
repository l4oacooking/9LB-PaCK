package dev.season.concerts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Money;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** A concert ticket. Whoever carries it may go, so it can be given away; the server knows every number and lets each one in once. */
public final class TicketItem extends Item {
	/** What is printed on it. */
	public record Info(int stop, int number, String tour, String name, String host, int design, long price) {
		public static final Codec<Info> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("stop").forGetter(Info::stop), Codec.INT.fieldOf("number").forGetter(Info::number),
			Codec.STRING.fieldOf("tour").forGetter(Info::tour), Codec.STRING.fieldOf("name").forGetter(Info::name), Codec.STRING.fieldOf("host").forGetter(Info::host),
			Codec.INT.optionalFieldOf("design", 0).forGetter(Info::design), Codec.LONG.optionalFieldOf("price", 0L).forGetter(Info::price)).apply(i, Info::new));
		public static final StreamCodec<ByteBuf, Info> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, Info::stop, ByteBufCodecs.VAR_INT, Info::number, ByteBufCodecs.STRING_UTF8, Info::tour,
			ByteBufCodecs.STRING_UTF8, Info::name, ByteBufCodecs.STRING_UTF8, Info::host, ByteBufCodecs.VAR_INT, Info::design, ByteBufCodecs.VAR_LONG, Info::price, Info::new);
	}
	/** Why the tear-off part is gone: used, cancelled, or the concert is over. */
	public static final int USED = 1, CANCELLED = 2, OVER = 3;

	public TicketItem(Properties p) { super(p); }

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide()) Concerts.client.ticket(player.getItemInHand(hand));
		return InteractionResult.SUCCESS;
	}

	@Override public void inventoryTick(ItemStack stack, ServerLevel level, Entity holder, EquipmentSlot slot) {
		Info info = stack.get(Concerts.TICKET_INFO);
		if (info == null || stack.has(Concerts.TORN) || (level.getServer().getTickCount() + holder.getId()) % 20 != 0 || !(holder instanceof ServerPlayer p) || Away.is(p)) return;
		int torn = Tours.carried(level.getServer(), p, info);
		if (torn > 0) stack.set(Concerts.TORN, torn);
	}

	@Override public Component getName(ItemStack stack) {
		Info info = stack.get(Concerts.TICKET_INFO);
		return info == null ? super.getName(stack) : Component.literal("Ticket: " + info.name);
	}
	@Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		Info info = stack.get(Concerts.TICKET_INFO);
		if (info == null) return;
		out.accept(Component.literal(info.tour).withStyle(ChatFormatting.GOLD));
		out.accept(Component.literal("Live: " + info.host).withStyle(ChatFormatting.GRAY));
		out.accept(Component.literal("No. " + info.number + (info.price > 0 ? "  -  " + Money.text(info.price) : "  -  free")).withStyle(ChatFormatting.DARK_GRAY));
		int torn = stack.getOrDefault(Concerts.TORN, 0);
		out.accept(Component.literal(switch (torn) { case USED -> "You were there"; case CANCELLED -> "Cancelled, the money went back"; case OVER -> "This concert is over"; default -> "Right-click: go to the concert"; })
			.withStyle(torn == 0 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
	}
}
