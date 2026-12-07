package net.aquiferic.diversitycore.compat.jade;

import java.util.List;
import java.util.Optional;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.content.blockentity.MachineBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.view.ClientViewGroup;
import snownee.jade.api.view.IClientExtensionProvider;
import snownee.jade.api.view.IServerExtensionProvider;
import snownee.jade.api.view.ProgressView;
import snownee.jade.api.view.ViewGroup;

/** Publishes the same progress fraction used by the machine menus through Jade's native progress API. */
final class MachineProgressProvider implements IServerExtensionProvider<ProgressView.Data> {
    static final MachineProgressProvider INSTANCE = new MachineProgressProvider();
    private static final Identifier UID = Identifier.fromNamespaceAndPath(DiversityCore.MODID, "machine_progress");
    private static final String FUEL = "fuel";

    @Override
    public @Nullable List<ViewGroup<ProgressView.Data>> getGroups(Accessor<?> accessor) {
        if (!(accessor instanceof BlockAccessor block) || !(block.getBlockEntity() instanceof MachineBlockEntity machine)) {
            return null;
        }
        int progress = machine.progress();
        if (progress == 0) return null;
        var data = new ProgressView.Data(progress / 1000.0f);
        var label = machine.remainingBurnTicks() >= 0 ? Optional.of(FUEL) : Optional.<String>empty();
        return List.of(new ViewGroup<>(List.of(data), label, Optional.empty()));
    }

    @Override public Identifier getUid() { return UID; }

    static final class Client implements IClientExtensionProvider<ProgressView.Data, ProgressView> {
        static final Client INSTANCE = new Client();

        @Override
        public List<ClientViewGroup<ProgressView>> getClientGroups(Accessor<?> accessor, List<ViewGroup<ProgressView.Data>> groups) {
            return ClientViewGroup.map(groups, ProgressView::read, (source, target) -> {
                var label = Component.translatable(FUEL.equals(source.id)
                    ? "jade.diversitycore.fuel_remaining" : "jade.diversitycore.machine_progress");
                for (var view : target.views) {
                    view.text = label;
                    view.style.canDecrease(true);
                }
            });
        }

        @Override public Identifier getUid() { return UID; }
    }
}
