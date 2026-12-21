package dev.drape.mc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.drape.core.CapeImage;
import dev.drape.core.Library;
import dev.drape.core.MenuPainter;
import dev.drape.core.Sound;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;

public final class CapeScreen extends Screen {
    private static final Identifier MENU = Identifier.fromNamespaceAndPath("drape", "menu");

    private final Library library = DrapeClient.library;
    private MenuPainter painter = new MenuPainter(library.customFont());
    private DynamicTexture texture;
    private List<String> capes = library.list();
    private List<MenuPainter.Hit> hits = List.of();
    private MenuPainter.State drawn;
    private int left, top, panelW, panelH, textureW, textureH;
    private int scroll;
    private boolean capturingKey, confirmDelete, error;
    private String hover = "";
    private static final long OPEN_MS = 220, CLOSE_MS = 150;
    private long openedAt = -1, closingAt = -1;
    private boolean gallery;
    private String status = "Only you can see this cape. Press F5 to look at it.";

    public CapeScreen() {
        super(Component.literal("Drape"));
    }

    @Override
    protected void init() {
        double fit = Math.min(1.0, Math.min((width - 8.0) / MenuPainter.WIDTH, (height - 8.0) / MenuPainter.HEIGHT));
        panelW = (int) Math.round(MenuPainter.WIDTH * fit);
        panelH = (int) Math.round(MenuPainter.HEIGHT * fit);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        drawn = null; // repaint at the new size
    }

    private void repaint() {
        String selected = library.selected();
        MenuPainter.State state = new MenuPainter.State(capes, selected, scroll,
                DrapeClient.openKey.getTranslatedKeyMessage().getString(), capturingKey,
                !selected.isEmpty() && Files.exists(library.soundFor(selected)), Sound.isPlaying(),
                confirmDelete, status, error, hover, gallery);
        if (state.equals(drawn)) return;
        drawn = state;

        int guiScale = (int) minecraft.getWindow().getGuiScale();
        double px = (double) panelW * guiScale / MenuPainter.WIDTH;
        MenuPainter.Result result = painter.paint(state, px);
        hits = result.hits();
        int w = result.image().getWidth(), h = result.image().getHeight();
        if (texture == null || w != textureW || h != textureH) {
            releaseTexture();
            textureW = w;
            textureH = h;
            texture = new DynamicTexture(() -> "Drape menu", new NativeImage(w, h, true));
            minecraft.getTextureManager().register(MENU, texture);
        }
        CapeTexture.upload(texture, result.image());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // The game has already blurred the world behind this screen.
        long now = System.currentTimeMillis();
        if (openedAt < 0) openedAt = now;
        hover = closingAt < 0 ? hitAt(mouseX, mouseY) : "";
        repaint();

        // 0 = hidden, 1 = fully open. Eases out on the way in, eases in on the way out.
        float shown = closingAt < 0
                ? 1 - cube(1 - Math.min(1f, (now - openedAt) / (float) OPEN_MS))
                : 1 - cube(Math.min(1f, (now - closingAt) / (float) CLOSE_MS));
        int tint = (Math.round(shown * 255) << 24) | 0xFFFFFF;
        float scale = 0.9f + 0.1f * shown;
        float centerX = left + panelW / 2f, centerY = top + panelH / 2f;
        graphics.pose().pushMatrix();
        graphics.pose().translate(centerX, centerY + (1 - shown) * 10);
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-centerX, -centerY);
        graphics.blit(RenderPipelines.GUI_TEXTURED, MENU, left, top, 0, 0,
                panelW, panelH, textureW, textureH, textureW, textureH, tint);

        CapeImage cape = CapeTexture.cape();
        if (cape != null && !gallery) {
            double unit = (double) panelW / MenuPainter.WIDTH;
            int s = cape.scale();
            graphics.blit(RenderPipelines.GUI_TEXTURED, CapeTexture.ID,
                    left + (int) Math.round(MenuPainter.PREVIEW_X * unit),
                    top + (int) Math.round(MenuPainter.PREVIEW_Y * unit),
                    s, s,
                    (int) Math.round(MenuPainter.PREVIEW_W * unit),
                    (int) Math.round(MenuPainter.PREVIEW_H * unit),
                    10 * s, 16 * s, cape.width(), cape.height(), tint);
        }
        graphics.pose().popMatrix();
    }

    private static float cube(float v) {
        return v * v * v;
    }

    /** Plays the closing animation first; tick() then really closes. */
    @Override
    public void onClose() {
        if (closingAt < 0) closingAt = System.currentTimeMillis();
    }

    @Override
    public void tick() {
        if (closingAt >= 0 && System.currentTimeMillis() - closingAt >= CLOSE_MS) super.onClose();
    }

    private String hitAt(double mouseX, double mouseY) {
        double x = (mouseX - left) * MenuPainter.WIDTH / panelW;
        double y = (mouseY - top) * MenuPainter.HEIGHT / panelH;
        for (MenuPainter.Hit hit : hits) {
            if (hit.contains(x, y)) return hit.id();
        }
        return "";
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closingAt >= 0 || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        String id = hitAt(event.x(), event.y());
        if (!id.equals("delete")) confirmDelete = false;
        if (!id.equals("key")) capturingKey = false;
        try {
            if (id.startsWith("cape:")) {
                equip(id.substring(5));
            } else if (id.startsWith("tab:")) {
                gallery = id.equals("tab:gallery");
            } else if (id.equals("browse")) {
                Util.getPlatform().openUri("https://mcprofiles.me");
                say("Opened in your browser.");
            } else if (id.equals("close")) {
                onClose();
            } else if (id.equals("folder")) {
                Util.getPlatform().openPath(library.folder());
                say("Add files there, then reopen this menu.");
            } else if (id.equals("key")) {
                capturingKey = true;
                say("Press the new key, or Escape to cancel.");
            } else if (id.equals("sound")) {
                if (Sound.isPlaying()) Sound.stop();
                else playSound(library.selected());
            } else if (id.equals("delete")) {
                if (!confirmDelete) {
                    confirmDelete = true;
                } else {
                    confirmDelete = false;
                    String name = library.selected();
                    Sound.stop();
                    CapeTexture.show("");
                    library.delete(name);
                    capes = library.list();
                    scroll = 0;
                    say("Deleted " + name);
                }
            }
        } catch (IOException e) {
            fail(e);
        }
        return true;
    }

    private void equip(String name) throws IOException {
        Sound.stop();
        CapeTexture.show(name);
        library.select(name);
        if (name.isEmpty()) {
            say("Cape removed. Your normal cape is back.");
        } else {
            say("Equipped " + name);
            playSound(name);
        }
    }

    private void playSound(String cape) {
        Sound.play(library.soundFor(cape), minecraft.options.getSoundSourceVolume(SoundSource.MASTER));
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        gallery = false; // show what was just added
        // Images first, so an MP3 dropped with them attaches to the new cape.
        List<Path> ordered = files.stream()
                .sorted((a, b) -> Boolean.compare(isSound(a), isSound(b)))
                .toList();
        for (Path file : ordered) {
            try {
                String type = Library.extension(file.getFileName().toString());
                switch (type) {
                    case "png", "gif" -> {
                        equip(library.addImage(file));
                        capes = library.list();
                        scroll = Math.max(0, capes.indexOf(library.selected()) + 2 - MenuPainter.ROWS);
                    }
                    case "mp3" -> {
                        library.addSound(library.selected(), file);
                        playSound(library.selected());
                        say("Sound added");
                    }
                    case "ttf", "otf" -> {
                        library.setFont(file);
                        painter = new MenuPainter(library.customFont());
                        drawn = null;
                        say("Menu font changed");
                    }
                    default -> throw new IOException("Use PNG, GIF, MP3 or TTF files");
                }
            } catch (IOException e) {
                fail(e);
            }
        }
    }

    private static boolean isSound(Path file) {
        return Library.extension(file.getFileName().toString()).equals("mp3");
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (closingAt >= 0) return true;
        if (capturingKey) {
            InputConstants.Key key = InputConstants.getKey(event);
            capturingKey = false;
            if (key.getValue() == InputConstants.KEY_ESCAPE) {
                say("Key unchanged");
            } else {
                DrapeClient.openKey.setKey(key);
                KeyMapping.resetMapping();
                minecraft.options.save();
                say("Menu key saved");
            }
            return true;
        }
        if (DrapeClient.openKey.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event); // Escape closes
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (gallery || closingAt >= 0) return false;
        int max = Math.max(0, capes.size() + 1 - MenuPainter.ROWS);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
        return true;
    }

    private void say(String message) {
        status = message;
        error = false;
    }

    private void fail(IOException e) {
        status = e.getMessage() == null ? "That did not work" : e.getMessage();
        error = true;
    }

    private void releaseTexture() {
        if (texture != null) {
            minecraft.getTextureManager().release(MENU);
            texture = null;
        }
    }

    @Override
    public void removed() {
        releaseTexture();
        drawn = null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
