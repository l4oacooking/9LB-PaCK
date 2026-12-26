package dev.season.concerts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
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

/** Packs a stage and unfolds it somewhere else. The item only names a load in the {@link Depot}; copies of it are worth nothing. */
public final class TruckItem extends Item {
	/** @param issue a load can be put into another truck if this one is lost, then the old number does not count any more */
	public record Cargo(UUID id, int issue, String name, int w, int h, int d, int blocks) {
		public static final Codec<Cargo> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Cargo::id), Codec.INT.fieldOf("issue").forGetter(Cargo::issue),
			Codec.STRING.fieldOf("name").forGetter(Cargo::name), Codec.INT.fieldOf("w").forGetter(Cargo::w), Codec.INT.fieldOf("h").forGetter(Cargo::h), Codec.INT.fieldOf("d").forGetter(Cargo::d),
			Codec.INT.fieldOf("blocks").forGetter(Cargo::blocks)).apply(i, Cargo::new));
		public static final StreamCodec<ByteBuf, Cargo> STREAM = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Cargo::id, ByteBufCodecs.VAR_INT, Cargo::issue, ByteBufCodecs.STRING_UTF8, Cargo::name,
			ByteBufCodecs.VAR_INT, Cargo::w, ByteBufCodecs.VAR_INT, Cargo::h, ByteBufCodecs.VAR_INT, Cargo::d, ByteBufCodecs.VAR_INT, Cargo::blocks, Cargo::new);
		static Cargo of(Depot.Load l) { return new Cargo(l.id(), l.issue(), l.name(), l.w(), l.h(), l.d(), l.blocks()); }
	}

	public TruckItem(Properties p) { super(p); }

	/** The load of this truck, or null if it is empty. */
	public static Depot.Load load(ItemStack truck) {
		Cargo c = truck.get(Concerts.CARGO);
		Depot.Load l = c == null ? null : Depot.get(c.id);
		return l == null || l.issue() != c.issue || l.leaving() ? null : l;
	}

	/** Clicks on blocks are handled in {@link Concerts}, before a chest would open. This is a click into the air. */
	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (level.isClientSide()) Concerts.client.truck(player.getItemInHand(hand), null);
		return InteractionResult.SUCCESS;
	}

	@Override public void inventoryTick(ItemStack stack, ServerLevel level, Entity holder, EquipmentSlot slot) {
		Cargo c = stack.get(Concerts.CARGO);
		if (c == null || (level.getServer().getTickCount() + holder.getId()) % 20 != 0 || !(holder instanceof ServerPlayer p) || Away.is(p)) return;
		Depot.Load l = load(stack);
		if (l == null) stack.remove(Concerts.CARGO);
		// Whoever has the truck has the load, also when it was a present.
		else if (!l.owner().equals(p.getUUID()) && !Depot.busy(l)) Depot.change(l.owner(p.getUUID()));
	}

	@Override public Component getName(ItemStack stack) {
		Cargo c = stack.get(Concerts.CARGO);
		return c == null ? super.getName(stack) : Component.literal("Tour truck: " + c.name);
	}
	@Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		Cargo c = stack.get(Concerts.CARGO);
		if (c == null) {
			out.accept(Component.literal("Packs a stage and unfolds it").withStyle(ChatFormatting.GRAY));
			out.accept(Component.literal("somewhere else, chests and all.").withStyle(ChatFormatting.GRAY));
			out.accept(Component.literal("Right-click two corners to start").withStyle(ChatFormatting.YELLOW));
		} else {
			out.accept(Component.literal(c.blocks + " blocks, " + c.w + " x " + c.h + " x " + c.d).withStyle(ChatFormatting.GRAY));
			out.accept(Component.literal("Right-click the ground to unfold it").withStyle(ChatFormatting.YELLOW));
		}
	}
}
