package pl.kping;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;

public class Config {
    public int color = 0x8B5CF6;
    public boolean beacon = true;
    public String code = "";

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("spoconyping.json");

    static Config load() {
        try {
            Config c = new Gson().fromJson(Files.readString(FILE), Config.class);
            if (c != null) return c;
        } catch (Exception ignored) { }
        return new Config();
    }

    void save() {
        try { Files.writeString(FILE, new Gson().toJson(this)); } catch (Exception ignored) { }
    }
}
