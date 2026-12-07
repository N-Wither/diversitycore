package net.aquiferic.diversitycore.compat.jade;

import java.util.ArrayList;
import java.util.List;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.content.blockentity.MachineBlockEntity;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import org.jspecify.annotations.Nullable;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.view.ClientViewGroup;
import snownee.jade.api.view.FluidView;
import snownee.jade.api.view.IClientExtensionProvider;
import snownee.jade.api.view.IServerExtensionProvider;
import snownee.jade.api.view.ItemView;
import snownee.jade.api.view.ViewGroup;

final class MachineContentsProvider {
    private static final Identifier ITEMS = Identifier.fromNamespaceAndPath(DiversityCore.MODID, "machine_items");
    private static final Identifier FLUIDS = Identifier.fromNamespaceAndPath(DiversityCore.MODID, "machine_fluids");

    private MachineContentsProvider() {}

    static void register(IWailaCommonRegistration registration) {
        registration.registerItemStorage(new Items(), MachineBlockEntity.class);
        registration.registerFluidStorage(new Fluids(), MachineBlockEntity.class);
    }

    static void registerClient(IWailaClientRegistration registration) {
        registration.registerItemStorageClient(new IClientExtensionProvider<ItemStack, ItemView>() {
            @Override public Identifier getUid() { return ITEMS; }
            @Override
            public List<ClientViewGroup<ItemView>> getClientGroups(Accessor<?> accessor, List<ViewGroup<ItemStack>> groups) {
                return ClientViewGroup.map(groups, ItemView::new, null);
            }
        });
        registration.registerFluidStorageClient(new IClientExtensionProvider<FluidView.Data, FluidView>() {
            @Override public Identifier getUid() { return FLUIDS; }
            @Override
            public List<ClientViewGroup<FluidView>> getClientGroups(Accessor<?> accessor, List<ViewGroup<FluidView.Data>> groups) {
                return ClientViewGroup.map(groups, FluidView::readDefault, null);
            }
        });
    }

    private static final class Items implements IServerExtensionProvider<ItemStack> {
        @Override public Identifier getUid() { return ITEMS; }

        @Override
        public @Nullable List<ViewGroup<ItemStack>> getGroups(Accessor<?> accessor) {
            if (!(accessor instanceof BlockAccessor block) || !(block.getBlockEntity() instanceof MachineBlockEntity machine)) {
                return null;
            }
            var stacks = new ArrayList<ItemStack>();
            for (int i = 0; i < machine.getContainerSize(); i++) {
                var stack = machine.getItem(i);
                if (!stack.isEmpty()) stacks.add(stack.copy());
            }
            return stacks.isEmpty() ? List.of() : List.of(new ViewGroup<>(stacks));
        }
    }

    private static final class Fluids implements IServerExtensionProvider<FluidView.Data> {
        @Override public Identifier getUid() { return FLUIDS; }

        @Override
        public @Nullable List<ViewGroup<FluidView.Data>> getGroups(Accessor<?> accessor) {
            if (!(accessor instanceof BlockAccessor block) || !(block.getBlockEntity() instanceof MachineBlockEntity machine)) {
                return null;
            }
            var tanks = new ArrayList<FluidView.Data>();
            for (var tank : machine.definition().tanks()) {
                var stack = FluidUtil.getStack(machine.tank(tank.name()), 0);
                if (!stack.isEmpty()) {
                    var jadeFluid = JadeFluidObject.of(stack.getFluid(), stack.getAmount(), stack.getComponentsPatch());
                    tanks.add(new FluidView.Data(jadeFluid, tank.capacity()));
                }
            }
            return tanks.isEmpty() ? List.of() : List.of(new ViewGroup<>(tanks));
        }
    }
}
