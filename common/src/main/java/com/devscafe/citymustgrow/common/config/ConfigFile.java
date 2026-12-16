package com.devscafe.citymustgrow.common.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.util.GsonHelper;

/** Reads (and, on first start, writes) the server config file; holds the config in force. */
public final class ConfigFile {

    public static final String PATH = "serverconfig/citymustgrow.json";

    private final AtomicReference<ServerConfig> current = new AtomicReference<>(ServerConfig.DEFAULTS);

    private static String pretty(JsonObject json) throws IOException {
        var text = new StringWriter();
        try (var writer = new JsonWriter(text)) {
            writer.setIndent("  ");
            new Gson().toJson(json, writer);
        }
        return text + "\n";
    }

    /** The config in force. */
    public ServerConfig config() {
        return current.get();
    }

    /** Puts {@code config} in force until the next reload, the file left as it is (tests). */
    public void use(ServerConfig config) {
        current.set(java.util.Objects.requireNonNull(config, "config"));
    }

    /**
     * (Re)loads the file in {@code worldFolder}: a missing file is written with the defaults; a file
     * that cannot be read or parsed is reported and the config in force stays as it was.
     *
     * @return whether the file was read
     */
    public boolean reload(Path worldFolder, Consumer<String> problems) {
        var file = worldFolder.resolve(PATH);
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, pretty(ServerConfig.DEFAULTS.toJson()), StandardCharsets.UTF_8);
                current.set(ServerConfig.DEFAULTS);
                return true;
            }
            try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                current.set(ServerConfig.parse(GsonHelper.parse(reader), problems));
                return true;
            }
        } catch (IOException | JsonParseException failure) {
            problems.accept("config " + file + " could not be read, keeping the current one: " + failure.getMessage());
            return false;
        }
    }
}
