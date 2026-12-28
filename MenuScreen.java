package pl.kping;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.List;

public class MenuScreen extends Screen {
    private record Btn(int x, int y, int w, int h, String label, boolean active, int fill, Runnable action) { }

    private static final int[] COLORS = {0x8B5CF6, 0x3B82F6, 0x06B6D4, 0x22C55E, 0xEAB308, 0xF97316, 0xEF4444, 0xEC4899};
    private static int tab = 0;
    private final List<Btn> buttons = new ArrayList<>();
    private KeyBinding waiting;
    private int left, top;

    public MenuScreen() { super(Text.literal("spoconyping")); }

    @Override
    protected void init() {
        left = width / 2 - 150;
        top = height / 2 - 90;
        if (tab == 2) {
            TextFieldWidget field = new TextFieldWidget(textRenderer, left + 90, top + 140, 195, 20, Text.literal("kod"));
            field.setMaxLength(12);
            field.setTextPredicate(s -> s.matches("\\d*"));
            field.setText(KPing.config.code);
            field.setPlaceholder(Text.literal("WPISZ NUMERKI"));
            field.setChangedListener(s -> KPing.config.code = s);
            addDrawableChild(field);
            setInitialFocus(field);
        }
    }

    private void layout() {
        buttons.clear();
        String[] tabs = {"Visuals", "Settings", "Panel"};
        for (int i = 0; i < 3; i++) {
            int n = i;
            buttons.add(new Btn(left + 8, top + 30 + i * 24, 68, 20, tabs[i], tab == i, 0, () -> { tab = n; clearAndInit(); }));
        }
        int x = left + 90;
        if (tab == 0) {
            for (int i = 0; i < COLORS.length; i++) {
                int c = COLORS[i];
                buttons.add(new Btn(x + i * 25, top + 45, 20, 20, KPing.config.color == c ? "✔" : "", false, c, () -> KPing.config.color = c));
            }
            buttons.add(new Btn(x, top + 95, 95, 20, "Na ziemi", !KPing.config.beacon, 0, () -> KPing.config.beacon = false));
            buttons.add(new Btn(x + 100, top + 95, 95, 20, "Słup (beacon)", KPing.config.beacon, 0, () -> KPing.config.beacon = true));
        } else if (tab == 1) {
            bind(x, top + 45, KPing.guiKey);
            bind(x, top + 95, KPing.pingKey);
        }
    }

    private void bind(int x, int y, KeyBinding key) {
        String label = waiting == key ? "> naciśnij klawisz <" : key.getBoundKeyLocalizedText().getString();
        buttons.add(new Btn(x, y, 195, 20, label, waiting == key, 0, () -> waiting = key));
    }

    @Override
    public void renderBackground(DrawContext g, int mouseX, int mouseY, float delta) {
        int accent = 0xFF000000 | KPing.config.color;
        g.fill(0, 0, width, height, 0x80000000);
        g.fill(left, top, left + 300, top + 180, 0xF0121218);
        g.fill(left, top, left + 300, top + 2, accent);
        g.fill(left + 82, top + 24, left + 83, top + 172, 0x40FFFFFF);
    }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        layout();
        int accent = 0xFF000000 | KPing.config.color;
        g.drawTextWithShadow(textRenderer, "spoconyping", left + 10, top + 10, accent);
        for (Btn b : buttons) {
            boolean hover = mouseX >= b.x && mouseX < b.x + b.w && mouseY >= b.y && mouseY < b.y + b.h;
            int fill = b.fill != 0 ? 0xFF000000 | b.fill : b.active ? accent : hover ? 0xFF34343F : 0xFF22222B;
            g.fill(b.x, b.y, b.x + b.w, b.y + b.h, fill);
            g.drawCenteredTextWithShadow(textRenderer, b.label, b.x + b.w / 2, b.y + 6, 0xFFFFFFFF);
        }
        int x = left + 90;
        if (tab == 0) {
            text(g, "Kolor GUI i pingów", x, top + 32);
            text(g, "Wygląd pingu", x, top + 82);
        } else if (tab == 1) {
            text(g, "Otwieranie GUI", x, top + 32);
            text(g, "Stawianie pingu", x, top + 82);
        } else {
            text(g, "Ten sam kod + ten sam serwer", x, top + 32);
            text(g, "= widzicie swoje pingi.", x, top + 44);
            String status = KPing.config.code.isEmpty() ? "Brak kodu"
                    : client.world == null ? "Wejdź do świata"
                    : KPing.RELAY.connected ? "Połączono: " + KPing.config.code : "Łączenie...";
            text(g, status, x, top + 70);
            text(g, "WPISZ NUMERKI", x, top + 128);
        }
    }

    private void text(DrawContext g, String s, int x, int y) {
        g.drawTextWithShadow(textRenderer, s, x, y, 0xFFCCCCDD);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (waiting != null) {
            set(InputUtil.Type.MOUSE.createFromCode(button));
            return true;
        }
        for (Btn b : List.copyOf(buttons)) {
            if (button == 0 && mx >= b.x && mx < b.x + b.w && my >= b.y && my < b.y + b.h) {
                b.action.run();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (waiting != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) waiting = null;
            else set(InputUtil.fromKeyCode(keyCode, scanCode));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void set(InputUtil.Key key) {
        waiting.setBoundKey(key);
        KeyBinding.updateKeysByCode();
        client.options.write();
        waiting = null;
    }

    @Override
    public void removed() { KPing.config.save(); }

    @Override
    public boolean shouldPause() { return false; }
}
