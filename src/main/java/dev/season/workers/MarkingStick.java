package dev.season.workers;

import dev.season.api.Away;
import dev.season.api.Players;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Handed out by workers. Right-click marks the two corners of a hole and the chest for what comes out, sneaking clears it, and pointing into the distance is a talk with its owner from afar. The marks
 * are on the stick ({@link Plan}), and whoever holds it sees them glow.
 */
public final class MarkingStick extends Item {
	/** Corners can be marked from so far away. */
	private static final int SIGHT = 48;

	public MarkingStick(Properties p) { super(p); }

	static void init() {
		// Before the block has its say: otherwise a right-click would open the chest instead of marking it.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player.isSpectator() || !(player.getItemInHand(hand).getItem() instanceof MarkingStick)) return InteractionResult.PASS;
			if (player instanceof ServerPlayer p && !Away.is(p)) { if (p.isSecondaryUseActive()) clear(p, hand); else mark(p, hand, hit.getBlockPos()); }
			return InteractionResult.SUCCESS;
		});
	}

	public static ItemStack of(Person p) { ItemStack s = new ItemStack(Workers.STICK); s.set(Workers.PLAN, Plan.EMPTY.of(p.id(), p.name())); return s; }
	public static Plan plan(ItemStack stack) { return stack.getOrDefault(Workers.PLAN, Plan.EMPTY); }

	/** The stick a player means: the one in the hand, else one from this worker, else any. Empty if they have none. */
	static ItemStack find(Player player, UUID worker) {
		for (InteractionHand h : InteractionHand.values()) if (player.getItemInHand(h).is(Workers.STICK)) return player.getItemInHand(h);
		Inventory inv = player.getInventory();
		ItemStack any = ItemStack.EMPTY;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (!s.is(Workers.STICK)) continue;
			if (worker.equals(plan(s).worker().orElse(null))) return s;
			if (any.isEmpty()) any = s;
		}
		return any;
	}

	/** Whether a player carries the stick of this worker, with which they hear each other from anywhere. */
	static boolean has(Player player, UUID worker) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Workers.STICK) && worker.equals(plan(inv.getItem(i)).worker().orElse(null))) return true;
		return false;
	}

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p) || Away.is(p)) return InteractionResult.SUCCESS;
		if (p.isSecondaryUseActive()) { clear(p, hand); return InteractionResult.SUCCESS_SERVER; }
		Plan plan = plan(p.getItemInHand(hand));
		HitResult far = p.pick(SIGHT, 1, false);
		// The corners of a big hole are far apart, so they can be marked from a distance. Once both are there, or into the sky, it is a call.
		if (!plan.complete() && far instanceof BlockHitResult hit && far.getType() == HitResult.Type.BLOCK) { mark(p, hand, hit.getBlockPos()); return InteractionResult.SUCCESS_SERVER; }
		p.getCooldowns().addCooldown(p.getItemInHand(hand), 20);
		sound(p, SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst().value(), 0.35f, 1.7f);
		String no = plan.worker().isEmpty() ? "This stick belongs to nobody. Ask for one in a village." : Talk.call(p, plan.worker().get());
		if (!no.isEmpty()) Talk.hint(p, no);
		return InteractionResult.SUCCESS_SERVER;
	}

	private static void clear(ServerPlayer p, InteractionHand hand) {
		ItemStack stack = p.getItemInHand(hand);
		stack.set(Workers.PLAN, plan(stack).cleared());
		sound(p, SoundEvents.UI_LOOM_TAKE_RESULT, 0.6f, 0.8f);
		Talk.hint(p, "Marks cleared");
	}

	private static void mark(ServerPlayer p, InteractionHand hand, BlockPos pos) {
		ItemStack stack = p.getItemInHand(hand);
		Plan plan = plan(stack);
		ServerLevel level = p.level();
		BlockState state = level.getBlockState(pos);
		String owner = level.getServer() == null ? "" : dev.season.api.Homes.ownerAt(level, pos).filter(o -> !o.equals(p.getUUID())).map(o -> Players.name(level.getServer(), o)).orElse("");
		if (!owner.isEmpty()) { Talk.hint(p, "This is the home of " + owner + ". Nobody digs here."); sound(p, SoundEvents.VILLAGER_NO, 0.5f, 1); return; }
		if (Rules.chest(state)) {
			stack.set(Workers.PLAN, plan.chest(level.dimension(), pos.immutable()));
			sound(p, SoundEvents.CHEST_LOCKED, 0.6f, 1.4f);
			sparkle(level, pos);
			// Work that already runs goes to the new chest too.
			boolean now = plan.worker().map(id -> rechest(p, id, level, pos)).orElse(false);
			Talk.hint(p, now ? "From now on " + plan.name() + " uses this chest" : "Everything goes into this chest");
			return;
		}
		Plan next = plan.corner(level.dimension(), pos.immutable());
		if (next.corners().filter(b -> !b.fits()).isPresent()) { Talk.hint(p, "Too big: nobody can see farther than " + Box.LONGEST + " blocks"); sound(p, SoundEvents.VILLAGER_NO, 0.5f, 1); return; }
		stack.set(Workers.PLAN, next);
		sound(p, SoundEvents.ITEM_FRAME_ADD_ITEM, 0.8f, next.complete() ? 1.3f : 1);
		sparkle(level, pos);
	}

	private static boolean rechest(ServerPlayer p, UUID worker, ServerLevel level, BlockPos pos) {
		Person w = Crew.person(level.getServer(), worker);
		Job job = w == null ? null : w.job().filter(j -> j.customer().equals(p.getUUID())).orElse(null);
		if (job == null || job.dig().filter(d -> job.dim().equals(level.dimension()) && Digging.away(d.box(), net.minecraft.world.phys.Vec3.atCenterOf(pos)) <= Digging.CHEST_FAR).isEmpty()) return false;
		Crew.save(level.getServer(), w.with(job.chest(pos.immutable())));
		return true;
	}

	private static void sparkle(ServerLevel level, BlockPos pos) { level.sendParticles(ParticleTypes.WAX_ON, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.4, 0.4, 0.4, 0); }
	private static void sound(ServerPlayer p, SoundEvent s, float volume, float pitch) { p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, volume, pitch); }

	@Override public Component getName(ItemStack stack) { String n = plan(stack).name(); return n.isEmpty() ? super.getName(stack) : Component.literal(n + "'s marking stick"); }

	@Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		Plan plan = plan(stack);
		plan.corners().ifPresent(b -> out.accept(Component.literal(b.w() + " x " + (b.h() + plan.up() + plan.down()) + " x " + b.d() + " blocks marked").withStyle(ChatFormatting.GOLD)));
		out.accept(Component.literal("Right-click two corners of the hole").withStyle(ChatFormatting.GRAY));
		out.accept(Component.literal("Right-click a chest: things go there").withStyle(ChatFormatting.GRAY));
		out.accept(Component.literal("Right-click into the sky: talk to " + (plan.name().isEmpty() ? "them" : plan.name())).withStyle(ChatFormatting.GRAY));
		out.accept(Component.literal("Sneak and right-click: start over").withStyle(ChatFormatting.GRAY));
	}
}
