package net.aquiferic.diversitycore.datapack;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.server.packs.resources.Resource;

/** 以严格 UTF-8 读取并限制手册 JSON 文件尺寸。 */
public final class DefinitionJson {
    private static final int MAX_BYTES = 1024 * 1024;

    private DefinitionJson() {}

    public static JsonElement read(Resource resource) throws IOException {
        try (var input = resource.open()) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("Definition JSON exceeds 1 MiB");
            var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            return parse(text);
        }
    }

    static JsonElement parse(String text) throws IOException {
        try (var reader = new JsonReader(new StringReader(text))) {
            reader.setStrictness(Strictness.STRICT);
            var json = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("Definition JSON contains trailing input");
            }
            return json;
        }
    }
}
