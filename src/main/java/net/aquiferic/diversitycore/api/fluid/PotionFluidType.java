package net.aquiferic.diversitycore.api.fluid;

import com.mojang.serialization.Codec;
import net.aquiferic.diversitycore.registry.ModFluids;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.jspecify.annotations.Nullable;

/** Potion liquid stores the vanilla potion contents and preserves its original bottle form. */
public final class PotionFluidType extends FluidType {
    public PotionFluidType(Properties properties) {
        super(properties);
    }

    public static FluidResource fromBottle(ItemStack bottle) {
        var form = Form.fromItem(bottle.getItem());
        var contents = bottle.get(DataComponents.POTION_CONTENTS);
        if (form == null || contents == null) return FluidResource.EMPTY;

        var durationScale = bottle.get(DataComponents.POTION_DURATION_SCALE);
        if (form == Form.DRINKABLE && contents.equals(new PotionContents(Potions.WATER))
                && (durationScale == null || durationScale == 1.0F)) {
            return FluidResource.of(Fluids.WATER);
        }
        var resource = FluidResource.of(ModFluids.POTION.source().get()).with(DataComponents.POTION_CONTENTS, contents);
        if (form != Form.DRINKABLE) resource = resource.with(ModFluids.POTION_FORM, form);
        return resource.with(DataComponents.POTION_DURATION_SCALE, durationScale);
    }

    public static ItemStack toBottle(FluidResource resource) {
        if (resource.equals(FluidResource.of(Fluids.WATER))) {
            return PotionContents.createItemStack(Items.POTION, Potions.WATER);
        }
        if (!(resource.getFluidType() instanceof PotionFluidType)) return ItemStack.EMPTY;
        var contents = resource.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return ItemStack.EMPTY;

        var form = resource.getOrDefault(ModFluids.POTION_FORM.get(), Form.DRINKABLE);
        var bottle = new ItemStack(form.item);
        bottle.set(DataComponents.POTION_CONTENTS, contents);
        var durationScale = resource.get(DataComponents.POTION_DURATION_SCALE);
        if (durationScale != null) bottle.set(DataComponents.POTION_DURATION_SCALE, durationScale);
        return bottle;
    }

    @Override
    public Component getDescription(FluidStack stack) {
        var bottle = toBottle(FluidResource.of(stack));
        return bottle.isEmpty() ? super.getDescription(stack) : bottle.getHoverName();
    }

    public enum Form implements StringRepresentable {
        DRINKABLE("drinkable", Items.POTION),
        SPLASH("splash", Items.SPLASH_POTION),
        LINGERING("lingering", Items.LINGERING_POTION);

        public static final Codec<Form> CODEC = StringRepresentable.fromEnum(Form::values);

        private final String name;
        private final Item item;

        Form(String name, Item item) {
            this.name = name;
            this.item = item;
        }

        private static @Nullable Form fromItem(Item item) {
            for (var form : values()) {
                if (form.item == item) return form;
            }
            return null;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
