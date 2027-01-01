package dev.season.cars;

import dev.season.Season;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** Real cars: bought on the phone, driven by whoever has a key. */
public final class Cars implements ModInitializer {
	/** What is owned is in {@link Garage}. Not {@code noSave()}: nobody may sit in such an entity. {@link Car} itself refuses to be saved. */
	public static final EntityType<Car> CAR = Season.entity("cars_car", EntityType.Builder.<Car>of(Car::new, MobCategory.MISC).sized(1.9f, 1.5f).clientTrackingRange(12).updateInterval(1).noSummon().fireImmune().noLootTable());
	public static final SoundEvent ENGINE = sound("cars_engine"), DEEP = sound("cars_engine_deep"), HORN = sound("cars_horn"), TYRES = sound("cars_tyres"), BUMP = sound("cars_bump"), DOOR = sound("cars_door");

	private static SoundEvent sound(String name) { return Registry.register(BuiltInRegistries.SOUND_EVENT, Season.id(name), SoundEvent.createVariableRangeEvent(Season.id(name))); }

	@Override public void onInitialize() { Garage.init(); CarsNet.init(); }
}
