package dev.season.races;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Players;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** What stands on a board: the name of a track and its best times. */
public class BoardEntity extends BlockEntity {
	/** How many times fit on it, and how far away a track can be that it takes by itself. */
	public static final int ROWS = 6;
	private static final double AROUND = 64;

	public record Row(String name, int ticks) {
		static final Codec<Row> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("name").forGetter(Row::name), Codec.INT.fieldOf("ticks").forGetter(Row::ticks)).apply(i, Row::new));
	}
	/** Everything one can read from outside. @param below the small line below the name */
	public record Text(String name, String below, List<Row> rows) {
		static final Text NOTHING = new Text("", "", List.of());
		static final Codec<Text> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.optionalFieldOf("name", "").forGetter(Text::name), Codec.STRING.optionalFieldOf("below", "").forGetter(Text::below), Row.CODEC.listOf().optionalFieldOf("rows", List.of()).forGetter(Text::rows)).apply(i, Text::new));
	}

	private UUID owner, track;
	private Text text = Text.NOTHING;

	public BoardEntity(BlockPos pos, BlockState state) { super(Races.BOARD_ENTITY, pos, state); }

	public UUID owner() { return owner; }
	public Text text() { return text; }

	/** Somebody has put it up: it takes the nearest of their tracks. */
	void hang(ServerPlayer p) {
		owner = p.getUUID();
		Track near = Tracks.all(p.level().getServer()).values().stream().filter(t -> t.owner().equals(owner) && t.route().dim().equals(p.level().dimension()) && t.route().start().spot().distanceTo(worldPosition.getCenter()) <= AROUND)
			.min(Comparator.comparingDouble(t -> t.route().start().spot().distanceTo(worldPosition.getCenter()))).orElse(null);
		track(near == null ? null : near.id());
		Tracks.tell(p, near == null ? "Right-click it with a track book to show its best times." : "The board shows the best times of " + near.name() + ".");
	}

	void track(UUID id) { track = id; setChanged(); work(); }

	void tick() { if (level.getGameTime() % 20 == Math.floorMod(worldPosition.hashCode(), 20)) work(); }

	private void work() {
		if (!(level instanceof ServerLevel l)) return;
		MinecraftServer server = l.getServer();
		Track t = Tracks.get(server, track);
		Text now = t == null ? Text.NOTHING : new Text(t.name(), (t.route().boats() ? "Boats" : "On foot") + ", " + t.route().length() + " m" + (t.route().laps() > 1 ? ", " + t.route().laps() + " laps" : ""),
			t.best().stream().limit(ROWS).map(b -> new Row(Players.name(server, b.who()), b.ticks())).toList());
		if (now.equals(text)) return;
		text = now;
		setChanged();
		l.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	/** Somebody wants to see all times. */
	void read(ServerPlayer p) {
		Track t = Tracks.get(p.level().getServer(), track);
		if (Away.is(p)) return;
		if (t == null) Tracks.tell(p, p.getUUID().equals(owner) ? "Right-click the board with the book of a track." : "This board belongs to no track yet.");
		else if (Heats.of(p.getUUID()) == null) Heats.openView(p, t, true, "");
	}

	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.storeNullable("owner", UUIDUtil.STRING_CODEC, owner);
		out.storeNullable("track", UUIDUtil.STRING_CODEC, track);
		out.store("text", Text.CODEC, text);
	}

	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		owner = in.read("owner", UUIDUtil.STRING_CODEC).orElse(null);
		track = in.read("track", UUIDUtil.STRING_CODEC).orElse(null);
		text = in.read("text", Text.CODEC).orElse(Text.NOTHING);
	}

	@Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveCustomOnly(registries); }
	@Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
