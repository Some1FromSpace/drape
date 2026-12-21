package dev.drape.mc;

import com.mojang.blaze3d.platform.NativeImage;
import dev.drape.core.CapeImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;

/** The equipped cape as a game texture. Render thread only. */
public final class CapeTexture {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("drape", "cape");
    private static final ClientAsset.Texture ASSET = new ClientAsset.ResourceTexture(ID, ID);

    private static CapeImage cape;
    private static DynamicTexture texture;
    private static int frame;

    private CapeTexture() {}

    /** Shows the named cape from the library; an empty name removes it. */
    public static void show(String name) throws IOException {
        CapeImage next = name.isEmpty() ? null : CapeImage.load(DrapeClient.library.file(name));
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(ID);
            texture = null;
        }
        cape = next;
        if (cape == null) return;
        frame = 0;
        texture = new DynamicTexture(() -> "Drape cape",
                new NativeImage(cape.width(), cape.height(), true));
        Minecraft.getInstance().getTextureManager().register(ID, texture);
        upload(texture, cape.frames().get(0));
    }

    static void upload(DynamicTexture target, BufferedImage source) {
        int w = source.getWidth(), h = source.getHeight();
        int[] argb = source.getRGB(0, 0, w, h, null, 0, w);
        NativeImage pixels = target.getPixels();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) pixels.setPixel(x, y, argb[y * w + x]);
        }
        target.upload();
    }

    static void tick() {
        if (cape == null || cape.frames().size() < 2) return;
        int next = cape.frameAt(System.currentTimeMillis());
        if (next != frame) {
            frame = next;
            upload(texture, cape.frames().get(frame));
        }
    }

    public static ClientAsset.Texture asset() {
        return cape == null ? null : ASSET;
    }

    static CapeImage cape() {
        return cape;
    }
}
