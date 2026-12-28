package pl.kping;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class KPing implements ClientModInitializer {
    public record Ping(String name, double x, double y, double z, String dim, long time) { }

    public static final Map<String, Ping> PINGS = new ConcurrentHashMap<>();
    public static Config config;
    public static KeyBinding guiKey, pingKey;
    public static final Relay RELAY = new Relay();
    private static long lastPing;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        guiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.kping.gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_N, "category.kping"));
        pingKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.kping.ping", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "category.kping"));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(PingRenderer::render);
        RELAY.start();
    }

    private void tick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) {
            RELAY.setRoom("", "");
            PINGS.clear();
            return;
        }
        String server = mc.getCurrentServerEntry() == null ? "singleplayer" : mc.getCurrentServerEntry().address.toLowerCase();
        RELAY.setRoom(config.code, server);
        PINGS.values().removeIf(p -> System.currentTimeMillis() - p.time() > 15000);
        while (guiKey.wasPressed()) mc.setScreen(new MenuScreen());
        while (pingKey.wasPressed()) sendPing(mc);
    }

    private void sendPing(MinecraftClient mc) {
        Entity cam = mc.getCameraEntity();
        if (cam == null || System.currentTimeMillis() - lastPing < 500) return;
        HitResult hit = cam.raycast(256, 1f, false);
        if (hit.getType() == HitResult.Type.MISS) return;
        lastPing = System.currentTimeMillis();
        Vec3d v = hit.getPos();
        Ping p = new Ping(mc.getSession().getUsername(), v.x, v.y, v.z,
                mc.world.getRegistryKey().getValue().toString(), lastPing);
        add(p);
        RELAY.send(p);
    }

    static void add(Ping p) {
        PINGS.put(p.name(), p);
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 1.6f)));
    }
}
