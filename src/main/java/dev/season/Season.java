package dev.season;

import com.mojang.serialization.Codec;
import dev.season.api.Apps;
import dev.season.api.Backups;
import dev.season.api.Clock;
import dev.season.api.Fights;
import dev.season.api.Give;
import dev.season.api.Money;
import dev.season.api.Net;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.phone.PhoneItem;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Registration for every part of the mod. Each part has an entrypoint of its own in fabric.mod.json, this one comes first. */
public class Season implements ModInitializer {
	public static final String ID = "season";
	public static final Logger LOG = LoggerFactory.getLogger(ID);
	private static final List<ItemLike> TAB = new ArrayList<>();

	/** Minimaps know this message (Xaero's and those that follow it): no caves and no players on the map. Nobody may find hidden chests or each other with it. */
	private static final String FAIR_MAP = "\u00a7f\u00a7a\u00a7i\u00a7r\u00a7x\u00a7a\u00a7e\u00a7r\u00a7o";

	/** Only a picture, see {@link PhoneItem}. */
	public static final PhoneItem PHONE = hiddenItem("phone", PhoneItem::new, new Item.Properties().stacksTo(1));

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(ID, path); }

	/** A block with its item, shown in the creative tab. */
	public static <T extends Block> T block(String name, Function<BlockBehaviour.Properties, T> make, BlockBehaviour.Properties p) {
		T block = blockOnly(name, make, p);
		item(name, q -> new BlockItem(block, q), new Item.Properties().useBlockDescriptionPrefix());
		return block;
	}

	/** A block without an item. */
	public static <T extends Block> T blockOnly(String name, Function<BlockBehaviour.Properties, T> make, BlockBehaviour.Properties p) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, make.apply(p.setId(key)));
	}

	/** An item, shown in the creative tab. */
	public static <T extends Item> T item(String name, Function<Item.Properties, T> make, Item.Properties p) {
		T item = hiddenItem(name, make, p);
		TAB.add(item);
		return item;
	}

	/** An item that is not in the creative tab: tickets, trophies and other things with a story. */
	public static <T extends Item> T hiddenItem(String name, Function<Item.Properties, T> make, Item.Properties p) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, make.apply(p.setId(key)));
	}

	public static <T extends BlockEntity> BlockEntityType<T> blockEntity(String name, FabricBlockEntityTypeBuilder.Factory<T> make, Block... blocks) {
		return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id(name), FabricBlockEntityTypeBuilder.create(make, blocks).build());
	}

	/** Living entities also need their attributes: {@code FabricDefaultAttributeRegistry.register}. */
	public static <T extends Entity> EntityType<T> entity(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	/** Data that stays on an item. */
	public static <T> DataComponentType<T> component(String name, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> stream) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id(name), DataComponentType.<T>builder().persistent(codec).networkSynchronized(stream).build());
	}

	@Override public void onInitialize() {
		Backups.init();
		Clock.init();
		Players.init();
		Net.init();
		Apps.init();
		Notify.init();
		Money.init();
		Give.init();
		Fights.init();
		Players.onJoin(p -> p.sendSystemMessage(Component.literal(FAIR_MAP)));
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("main"), FabricItemGroup.builder().title(Component.translatable("itemGroup." + ID))
			.icon(() -> new ItemStack(PHONE)).displayItems((params, out) -> TAB.forEach(out::accept)).build());
	}
}
