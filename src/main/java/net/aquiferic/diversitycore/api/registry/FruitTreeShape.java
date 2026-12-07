package net.aquiferic.diversitycore.api.registry;

import java.util.Objects;
import net.minecraft.world.level.levelgen.feature.featuresize.FeatureSize;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;

public record FruitTreeShape(TrunkPlacer trunk, FoliagePlacer foliage, FeatureSize space) {
    public FruitTreeShape {
        Objects.requireNonNull(trunk);
        Objects.requireNonNull(foliage);
        Objects.requireNonNull(space);
    }
}
