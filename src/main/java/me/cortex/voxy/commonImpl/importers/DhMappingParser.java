package me.cortex.voxy.commonImpl.importers;

import me.cortex.voxy.common.Logger;
import me.cortex.voxy.common.world.other.Mapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;

//Parses distant horizons mapping strings (<biome>_DH-BSW_<block>[_STATE_{prop:val}...] or ..._DH-BSW_AIR) into voxy mapping ids.
// Results are cached per parser, which is only valid for the mapper it was created with
public class DhMappingParser {
    private static final String BLOCK_STATE_SEPARATOR_STRING = "_DH-BSW_";
    private static final String STATE_STRING_SEPARATOR = "_STATE_";

    private final Mapper mapper;
    private final Registry<Biome> biomeRegistry;
    private final Registry<Block> blockRegistry;
    private final RegistryEntry.Reference<Biome> defaultBiome;
    private final ConcurrentHashMap<String, Long> cache = new ConcurrentHashMap<>();

    public DhMappingParser(Mapper mapper, Registry<Biome> biomeRegistry, Registry<Block> blockRegistry) {
        this.mapper = mapper;
        this.biomeRegistry = biomeRegistry;
        this.blockRegistry = blockRegistry;
        this.defaultBiome = biomeRegistry.getOrThrow(BiomeKeys.PLAINS);
    }

    public Mapper getMapper() {
        return this.mapper;
    }

    private static String getSerialBlockState(BlockState state) {
        var props = new ArrayList<>(state.getProperties());
        props.sort((a, b) -> a.getName().compareTo(b.getName()));
        StringBuilder b = new StringBuilder();
        for (var prop : props) {
            String val = "NULL";
            if (state.contains(prop)) {
                val = state.get(prop).toString();
            }
            b.append("{").append(prop.getName()).append(":").append(val).append("}");
        }
        return b.toString();
    }

    //Reads the mapping blob: int count followed by count modified utf strings
    public long[] readMappings(InputStream in) throws IOException {
        var stream = new DataInputStream(in);
        int entries = stream.readInt();
        if (entries < 0)
            throw new IllegalStateException();
        long[] out = new long[entries];
        for (int i = 0; i < entries; i++) {
            out[i] = this.parse(stream.readUTF());
        }
        stream.close();
        return out;
    }

    public long parse(String encEntry) {
        var cached = this.cache.get(encEntry);
        if (cached != null) {
            return cached;
        }
        long val = this.parse0(encEntry);
        this.cache.put(encEntry, val);
        return val;
    }

    private long parse0(String encEntry) {
        int biomeId;
        int blockId;
        int idx = encEntry.indexOf(BLOCK_STATE_SEPARATOR_STRING);
        if (idx == -1)
            throw new IllegalStateException();
        {
            var biomeRes = Identifier.of(encEntry.substring(0, idx));
            var biome = this.biomeRegistry.getEntry(biomeRes).orElse(this.defaultBiome);
            biomeId = this.mapper.getIdForBiome(biome);
        }
        {
            int b = idx + BLOCK_STATE_SEPARATOR_STRING.length();
            if (encEntry.substring(b).equals("AIR")) {
                blockId = 0;
            } else {
                var sIdx = encEntry.indexOf(STATE_STRING_SEPARATOR, b);
                String bStateStr = null;
                if (sIdx != -1) {
                    bStateStr = encEntry.substring(sIdx + STATE_STRING_SEPARATOR.length());
                }
                var bId = Identifier.of(encEntry.substring(b, sIdx != -1 ? sIdx : encEntry.length()));
                var maybeBlock = this.blockRegistry.getEntry(bId);
                Block block = Blocks.AIR;
                if (maybeBlock.isPresent()) {
                    block = maybeBlock.get().value();
                }
                var state = block.getDefaultState();
                if (bStateStr != null && block != Blocks.AIR) {
                    boolean found = false;
                    for (BlockState bState : block.getStateManager().getStates()) {
                        if (getSerialBlockState(bState).equals(bStateStr)) {
                            state = bState;
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        Logger.warn("Could not find block state with data", encEntry.substring(b));
                    }
                }
                if (maybeBlock.isEmpty()) {
                    Logger.warn("Could not find block entry with id:", bId);
                }
                blockId = this.mapper.getIdForBlockState(state);
            }
        }
        return Mapper.composeMappingId((byte) 0, blockId, biomeId);
    }
}
