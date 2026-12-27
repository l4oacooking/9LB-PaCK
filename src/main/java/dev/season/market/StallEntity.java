package dev.season.market;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.Season;
import dev.season.api.Give;
import dev.season.api.Players;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The goods, the price and the owner of a shop item or an old stall. The players' games only know the kind and how much there is, not the 27 slots. */
public final class StallEntity extends BlockEntity {
	public static final int SLOTS = 27;
	private static final Codec<Ledger<ItemStack>> LEDGER = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("sales").forGetter(Ledger::sales),
		RecordCodecBuilder.<Ledger.Sale<ItemStack>>create(j -> j.group(Codec.LONG.fieldOf("number").forGetter(Ledger.Sale::number), Codec.LONG.fieldOf("at").forGetter(Ledger.Sale::at),
			ItemStack.CODEC.fieldOf("what").forGetter(Ledger.Sale::what), Codec.INT.fieldOf("pieces").forGetter(Ledger.Sale::pieces)).apply(j, Ledger.Sale::new)).listOf().optionalFieldOf("recent", List.of()).forGetter(Ledger::recent)).apply(i, Ledger::new));

	private final SimpleContainer stock = new SimpleContainer(SLOTS) { @Override public void setChanged() { super.setChanged(); stockChanged(); } };
	private UUID owner;
	private String ownerName = "";
	/** One piece of what is sold. Stays when everything is sold, so the stall can say what was there. */
	private ItemStack kind = ItemStack.EMPTY;
	private Deal deal = Deal.NONE;
	/** Changes with every new kind or price, so nobody buys something else than they saw. */
	private int revision = ThreadLocalRandom.current().nextInt();
	private Ledger<ItemStack> ledger = Ledger.empty();
	private boolean quiet, going;
	// Only filled in the players' games.
	private int seenCount;
	private int seenMissing = -1;
	/** What the player's game has worked out for drawing this. Null on the server. */
	public Seen seen;
	public interface Seen { VoxelShape outline(); }

	public StallEntity(BlockPos pos, BlockState state) { super(state.is(Market.DISPLAY) ? Market.DISPLAY_ENTITY : Market.STALL_ENTITY, pos, state); }

	/** Whether this is a shop item and not one of the old stalls. */
	public boolean display() { return getType() == Market.DISPLAY_ENTITY; }
	String word() { return display() ? "shop item" : "stall"; }
	public Container stock() { return stock; }
	public UUID owner() { return owner; }
	public String ownerName() { return ownerName; }
	public ItemStack kind() { return kind; }
	public Deal deal() { return deal; }
	public int revision() { return revision; }
	/** How often something was bought here. */
	public long sales() { return ledger.sales(); }
	public boolean mine(Player player) { return player.getUUID().equals(owner); }

	/** Pieces that are there. */
	public int count() {
		if (level != null && level.isClientSide()) return seenCount;
		int n = 0;
		for (ItemStack s : stock.getItems()) if (same(s)) n += s.getCount();
		return n;
	}

	private boolean same(ItemStack s) { return !s.isEmpty() && ItemStack.isSameItemSameComponents(s, kind); }

	/** The first licence the owner needs for these goods and does not have. */
	public Optional<Group> missing() {
		if (level == null || level.isClientSide()) return seenMissing >= 0 && seenMissing < Group.values().length ? Optional.of(Group.values()[seenMissing]) : Optional.empty();
		if (!(level instanceof ServerLevel world) || owner == null) return Optional.empty();
		Licences all = LicenceDesk.state(world.getServer());
		return Goods.groups(kind).stream().filter(g -> !all.mayUse(owner, g)).findFirst();
	}

	/** Whether this may go into this slot: a stall sells one kind of thing. */
	public static boolean fits(Container stock, int slot, ItemStack stack) {
		for (int i = 0; i < stock.getContainerSize(); i++) {
			ItemStack there = stock.getItem(i);
			if (i != slot && !there.isEmpty() && !ItemStack.isSameItemSameComponents(there, stack)) return false;
		}
		return true;
	}

	void setOwner(UUID who, String name) { owner = who; ownerName = name; changed(); }

	void setDeal(Deal d) {
		if (d.equals(deal)) return;
		deal = d;
		revision++;
		changed();
	}

	private void stockChanged() {
		if (quiet || going) return;
		ItemStack first = stock.getItems().stream().filter(s -> !s.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
		if (!first.isEmpty() && stock.getItems().stream().noneMatch(this::same)) {
			kind = first.copyWithCount(1);
			deal = Deal.NONE;
			revision++;
		}
		changed();
	}

	/** Takes out what somebody has just paid for, as stacks that fit into slots. Ask {@link #count()} first. */
	List<ItemStack> sell(int pieces, long now) {
		ledger = ledger.with(kind, pieces, now);
		List<ItemStack> out = take(pieces);
		changed();
		return out;
	}

	private List<ItemStack> take(int pieces) {
		List<ItemStack> out = new ArrayList<>();
		quiet = true;
		for (int i = SLOTS - 1; i >= 0 && pieces > 0; i--) {
			if (!same(stock.getItem(i))) continue;
			ItemStack part = stock.removeItem(i, Math.min(pieces, stock.getItem(i).getCount()));
			pieces -= part.getCount();
			out.add(part);
		}
		quiet = false;
		return out;
	}

	/**
	 * Makes the goods fit the money again after a crash, see {@link Ledger}. Does nothing if both are from the same moment.
	 * @param saved the number of sales the money knows of @param count the pieces that were there then; a very large number if that is not known
	 */
	public void settle(long saved, int count, long now) {
		if (!(level instanceof ServerLevel world) || saved == ledger.sales()) return;
		Season.LOG.info("The shop at {} knows of {} sales, the money of {}: putting it right", worldPosition, ledger.sales(), saved);
		if (saved > ledger.sales()) {
			// The other way round, the money is newer: what was paid for is not here any more.
			ledger = new Ledger<>(saved, ledger.recent());
			take(count() - count);
		} else {
			List<Ledger.Sale<ItemStack>> lost = ledger.lost(saved, now);
			ledger = ledger.upTo(saved);
			quiet = true;
			for (Ledger.Sale<ItemStack> s : lost) for (int left = s.pieces(); left > 0; ) {
				ItemStack part = s.what().copyWithCount(Math.min(left, s.what().getMaxStackSize()));
				left -= part.getCount();
				// Sells something else by now, or is full: then the owner gets it.
				ItemStack rest = same(part) ? stock.addItem(part) : part;
				if (!rest.isEmpty() && owner != null) Give.to(world.getServer(), owner, rest);
			}
			quiet = false;
		}
		changed();
	}

	/** Saves it, shows it to everybody near and keeps the list in the app right. */
	void changed() {
		setChanged();
		if (level instanceof ServerLevel world && !isRemoved() && !going) {
			show();
			Stalls.list(world, this);
		}
	}

	/** Sends the present state to everybody who sees it. */
	void show() { if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS); }

	@Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		going = true;
		if (level instanceof ServerLevel world) {
			Stalls.unlist(world, pos);
			// A shop item lies in the owner's pockets again, wherever they are. In the copy of the world for a tournament they would have everything twice.
			if (display() && owner != null && Stalls.real(world)) for (int i = 0; i < SLOTS; i++) Give.to(world.getServer(), owner, stock.removeItemNoUpdate(i));
			else Containers.dropContents(world, pos, stock);
		}
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		common(out);
		if (ledger.sales() > 0) out.store("ledger", LEDGER, ledger);
		ContainerHelper.saveAllItems(out, stock.getItems());
	}

	private void common(ValueOutput out) {
		if (owner != null) out.store("owner", UUIDUtil.CODEC, owner);
		out.putString("owner_name", ownerName);
		if (!kind.isEmpty()) out.store("kind", ItemStack.CODEC, kind);
		out.putInt("amount", deal.amount());
		out.putLong("price", deal.price());
	}

	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
		ownerName = in.getStringOr("owner_name", "");
		kind = in.read("kind", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		deal = new Deal(Math.max(1, in.getIntOr("amount", 1)), Math.clamp(in.getLongOr("price", 0), 0, Deal.MOST));
		ledger = in.read("ledger", LEDGER).orElse(Ledger.empty());
		seenCount = in.getIntOr("count", 0);
		seenMissing = in.getIntOr("missing", -1);
		revision = in.getIntOr("revision", revision);
		quiet = true;
		stock.getItems().clear();
		ContainerHelper.loadAllItems(in, stock.getItems());
		quiet = false;
	}

	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(problemPath(), Season.LOG)) {
			TagValueOutput out = TagValueOutput.createWithContext(problems, registries);
			// The name may have changed since the stall was built.
			if (level instanceof ServerLevel world && owner != null && Players.all(world.getServer()).containsKey(owner)) ownerName = Players.name(world.getServer(), owner);
			common(out);
			out.putInt("count", count());
			out.putInt("missing", missing().map(Enum::ordinal).orElse(-1));
			out.putInt("revision", revision);
			return out.buildResult();
		}
	}

	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
