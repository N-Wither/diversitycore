package net.aquiferic.diversitycore.api.datapack;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Bottom-up Y layers, each containing rows from north to south, written west to east. */
public record GuidebookStructure(List<List<String>> layers, Map<String, BlockState> palette) {
    private static final int LIMIT = 32;
    private static final int MAX_VOLUME = 4096;
    private static final int MAX_STATES = 128;

    private static final Codec<BlockState> STATE = Codec.string(1, 1024).comapFlatMap(value -> {
        var reader = new StringReader(value);
        try {
            var state = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, reader, false).blockState();
            if (!reader.canRead()) return DataResult.success(state);
        } catch (CommandSyntaxException ignored) {
            // Report the complete offending palette entry below.
        }
        return DataResult.error(() -> "Invalid guidebook block state: " + value);
    }, BlockStateParser::serialize);

    public static final Codec<GuidebookStructure> CODEC = RecordCodecBuilder.<GuidebookStructure>create(b -> b.group(
        Codec.string(1, LIMIT).listOf(1, LIMIT).listOf(1, LIMIT).fieldOf("layers").forGetter(GuidebookStructure::layers),
        Codec.unboundedMap(Codec.string(1, 1), STATE).fieldOf("palette").forGetter(GuidebookStructure::palette)
    ).apply(b, GuidebookStructure::new)).validate(GuidebookStructure::validate);

    public GuidebookStructure {
        layers = layers.stream().map(List::copyOf).toList();
        palette = Map.copyOf(palette);
    }

    public int width() { return layers.getFirst().getFirst().length(); }
    public int height() { return layers.size(); }
    public int depth() { return layers.getFirst().size(); }

    private DataResult<GuidebookStructure> validate() {
        if (width() * height() * depth() > MAX_VOLUME || palette.size() > MAX_STATES) {
            return DataResult.error(() -> "Guidebook structure exceeds volume or palette limit");
        }
        if (palette.containsKey(".") || palette.containsKey(" ")) {
            return DataResult.error(() -> "Dot and space are reserved for empty cells");
        }
        boolean visible = false;
        for (var layer : layers) {
            if (layer.size() != depth()) return DataResult.error(() -> "Inconsistent structure depth");
            for (var row : layer) {
                if (row.length() != width()) return DataResult.error(() -> "Inconsistent structure width");
                for (int x = 0; x < width(); x++) {
                    char symbol = row.charAt(x);
                    if (symbol == '.' || symbol == ' ') continue;
                    var state = palette.get(String.valueOf(symbol));
                    if (state == null) return DataResult.error(() -> "Unknown structure symbol: " + symbol);
                    if (!state.isAir() && !state.is(Blocks.STRUCTURE_VOID)) visible = true;
                }
            }
        }
        return visible ? DataResult.success(this) : DataResult.error(() -> "Empty guidebook structure");
    }

    /** Decode only the blocks of a vanilla structure. Entity and block entity NBT never enter the book. */
    public static GuidebookStructure fromNbt(CompoundTag root) {
        var size = root.getListOrEmpty("size");
        int w = size.getIntOr(0, 0), h = size.getIntOr(1, 0), d = size.getIntOr(2, 0);
        if (size.size() != 3 || w < 1 || h < 1 || d < 1 || w > LIMIT || h > LIMIT || d > LIMIT || w * h * d > MAX_VOLUME) {
            throw new IllegalArgumentException("Invalid guidebook structure dimensions");
        }
        var states = root.getList("palette").orElseGet(() -> root.getListOrEmpty("palettes").getListOrEmpty(0));
        var blocks = root.getListOrEmpty("blocks");
        if (states.isEmpty() || states.size() > MAX_STATES || blocks.size() > w * h * d) {
            throw new IllegalArgumentException("Invalid structure palette or block count");
        }
        var palette = new LinkedHashMap<String, BlockState>();
        for (int i = 0; i < states.size(); i++) {
            var entry = states.get(i);
            if (entry instanceof CompoundTag old && old.contains("Name") && !old.contains("id")) {
                var normalized = new CompoundTag();
                normalized.putString("id", old.getStringOr("Name", ""));
                old.getCompound("Properties").ifPresent(properties -> normalized.put("properties", properties));
                entry = normalized;
            }
            var state = BlockState.CODEC.parse(NbtOps.INSTANCE, entry).getOrThrow();
            if (!state.isAir() && !state.is(Blocks.STRUCTURE_VOID)) palette.put(String.valueOf(symbol(i)), state);
        }
        char[] cells = new char[w * d * h];
        for (int i = 0; i < blocks.size(); i++) {
            var block = blocks.getCompoundOrEmpty(i);
            var pos = block.getListOrEmpty("pos");
            int x = pos.getIntOr(0, -1), y = pos.getIntOr(1, -1), z = pos.getIntOr(2, -1);
            int state = block.getIntOr("state", -1);
            if (pos.size() != 3 || x < 0 || x >= w || y < 0 || y >= h || z < 0 || z >= d || state < 0 || state >= states.size()) {
                throw new IllegalArgumentException("Invalid structure block at index " + i);
            }
            int index = (y * d + z) * w + x;
            if (cells[index] != 0) throw new IllegalArgumentException("Duplicate structure block position");
            cells[index] = palette.containsKey(String.valueOf(symbol(state))) ? symbol(state) : '.';
        }
        for (int i = 0; i < cells.length; i++) if (cells[i] == 0) cells[i] = '.';
        var layers = new ArrayList<List<String>>();
        for (int y = 0; y < h; y++) {
            var rows = new ArrayList<String>();
            for (int z = 0; z < d; z++) rows.add(new String(cells, (y * d + z) * w, w));
            layers.add(rows);
        }
        var result = new GuidebookStructure(layers, palette);
        return result.validate().getOrThrow();
    }

    private static char symbol(int index) {
        return (char) ((index < 26 ? 'A' : 0x100) + index);
    }
}
