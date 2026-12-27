package dev.season.concerts;

import com.mojang.serialization.Codec;
import dev.season.api.Away;
import dev.season.api.Money;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Price, guests and who has paid. The money of somebody who has paid waits in the {@link Till} until they have gone through; if the gate is taken away before that, they get it back.
 * Players' games know all of it, too, because they decide themselves where their player can walk.
 */
public final class GateBlockEntity extends BlockEntity {
	public static final int NAME = 20, MOST_PRICE = 1_000_000;
	private static final Codec<List<UUID>> IDS = UUIDUtil.STRING_CODEC.listOf();

	/** Stays the same when a truck brings the gate somewhere else. */
	private UUID id;
	private UUID owner;
	private String name = "";
	private long price, earned;
	private List<UUID> guests = List.of();
	/** A copy of what the till says, for the players' games. */
	private Set<UUID> paid = Set.of();
	private final Map<UUID, Integer> steps = new HashMap<>();
	/** Where those who have paid were in the last tick, see {@link #place}. */
	private final Map<UUID, double[]> stood = new HashMap<>();
	/** How the arms stand, for the picture: a third of a turn for everybody who goes through. */
	public int thirds;
	public double angle, angleBefore;
	private final Map<Integer, Double> passing = new HashMap<>();

	public GateBlockEntity(BlockPos pos, BlockState s) { super(Concerts.GATE_ENTITY, pos, s); }

	public boolean ownerless() { return owner == null; }
	public boolean owns(UUID player) { return player.equals(owner); }
	public UUID owner() { return owner; }
	public String name() { return name.isEmpty() ? "Tickets" : name; }
	public long price() { return price; }
	public long earned() { return earned; }
	public List<UUID> guests() { return guests; }
	public boolean free(UUID player) { return price == 0 || owns(player) || guests.contains(player); }
	public boolean paid(UUID player) { return paid.contains(player); }

	/** How far somebody stands in front of the middle; below 0 they are inside. */
	public double before(Entity e) {
		Direction f = getBlockState().getValue(TallBlock.FACING);
		return (e.getX() - worldPosition.getX() - .5) * f.getStepX() + (e.getZ() - worldPosition.getZ() - .5) * f.getStepZ();
	}
	/** In front of the middle, beside it, above the foot. */
	private double[] place(Entity e) {
		Direction f = getBlockState().getValue(TallBlock.FACING);
		return new double[] {before(e), (e.getX() - worldPosition.getX() - .5) * f.getStepZ() + (e.getZ() - worldPosition.getZ() - .5) * f.getStepX(), e.getY() - worldPosition.getY()};
	}
	private static boolean inside(double[] at) { return Passes.in(at[0], at[1], at[2]); }
	public boolean open(Entity e) { boolean p = e instanceof Player; return Passes.open(p && free(e.getUUID()), p && paid(e.getUUID()), before(e), e.getBbWidth() / 2); }

	public void owner(UUID player) { owner = player; id = UUID.randomUUID(); changed(); }
	public void set(String name, long price, List<UUID> guests) { this.name = name; this.price = price; this.guests = List.copyOf(guests); changed(); }

	/** Takes the money and lets them through once. Returns null, or why not. @param seen the price they have read */
	public String pay(ServerPlayer player, long seen) {
		MinecraftServer server = player.level().getServer();
		UUID id = player.getUUID();
		if (Away.is(player)) return "Not during a tournament.";
		if (ownerless() || before(player) < 0) return "You can walk out.";
		if (free(id)) return price == 0 ? "Free entry. Walk in!" : owns(id) ? "It is your gate. Walk in!" : "You are a guest here. Walk in!";
		if (paid(id)) return "You have paid. Walk in!";
		if (price > seen) return "The price is " + Money.text(price) + " now. Click again if that is fine.";
		if (!Till.pay(server, this.id, id, price, name())) return "A ticket costs " + Money.text(price) + ". You have " + Money.text(Money.balance(server, id)) + ".";
		till(server);
		// From here on, also if they are already behind it when the next tick comes.
		steps.remove(id);
		stood.put(id, place(player));
		level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, .6f, 1.5f);
		return null;
	}

	public void tick(Level level) {
		if (level.isClientSide()) { turn(level); return; }
		if (!(level instanceof ServerLevel here)) return;
		// Gates from before 0.3.0 forgot theirs at every restart.
		if (id == null) { if (owner == null) return; id = UUID.randomUUID(); changed(); }
		till(here.getServer());
		if (!stood.isEmpty()) { steps.keySet().retainAll(paid); stood.keySet().retainAll(paid); }
		for (UUID id : paid) {
			ServerPlayer p = here.getServer().getPlayerList().getPlayer(id);
			// Leaving the game in the middle of the gate changes nothing, or that would be a way in for nothing.
			if (p == null) continue;
			if (p.level() != here || p.isSpectator()) { steps.remove(id); stood.remove(id); continue; }
			double[] now = place(p), was = stood.put(id, now);
			int step = Passes.step(steps.getOrDefault(id, Passes.AWAY), inside(now), was != null && Passes.crossed(was, now), now[0]);
			if (step != Passes.THROUGH) { steps.put(id, step); continue; }
			steps.remove(id);
			stood.remove(id);
			long amount = Till.through(here.getServer(), this.id, id);
			earned += amount;
			till(here.getServer());
			if (owner != null) Money.earn(here.getServer(), owner, amount, Money.Source.SHOP, "Ticket gate: " + name());
			break;
		}
	}
	/** Looks into the till, and tells the players' games if somebody has paid, gone in or got the money back. */
	private void till(MinecraftServer server) {
		Set<UUID> now = Till.paid(server, id);
		if (now.equals(paid)) return;
		paid = now;
		changed();
	}

	/** Gives back what was paid for nothing. */
	@Override public void preRemoveSideEffects(BlockPos pos, BlockState s) {
		super.preRemoveSideEffects(pos, s);
		if (id != null && level instanceof ServerLevel here) Till.giveBack(here.getServer(), id);
	}

	/** Lets the arms turn in the picture whenever somebody crosses the middle. */
	private void turn(Level level) {
		angleBefore = angle;
		angle += (thirds * 120 - angle) * .25;
		Map<Integer, Double> now = new HashMap<>();
		for (Player p : level.players()) if (inside(place(p)) && !p.isSpectator()) {
			double d = before(p);
			Double was = passing.get(p.getId());
			if (was != null && was > 0 != d > 0) {
				thirds += d > 0 ? -1 : 1;
				level.playLocalSound(worldPosition.getX() + .5, worldPosition.getY() + 1, worldPosition.getZ() + .5, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, .5f, 1.7f, false);
			}
			now.put(p.getId(), d);
		}
		passing.clear();
		passing.putAll(now);
	}

	private void changed() { setChanged(); if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3); }

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		// Not "id": there Minecraft writes what kind of block this is.
		out.storeNullable("gate", UUIDUtil.STRING_CODEC, id);
		out.storeNullable("owner", UUIDUtil.STRING_CODEC, owner);
		out.putString("name", name);
		out.putLong("price", price);
		out.putLong("earned", earned);
		out.store("guests", IDS, guests);
	}
	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		id = in.read("gate", UUIDUtil.STRING_CODEC).orElse(null);
		owner = in.read("owner", UUIDUtil.STRING_CODEC).orElse(null);
		name = in.getStringOr("name", "");
		price = Math.clamp(in.getLongOr("price", 0), 0, MOST_PRICE);
		earned = in.getLongOr("earned", 0);
		guests = in.read("guests", IDS).orElse(List.of());
		paid = Set.copyOf(in.read("paid", IDS).orElse(List.of()));
	}
	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { CompoundTag t = saveCustomOnly(registries); t.store("paid", IDS, List.copyOf(paid)); return t; }
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
