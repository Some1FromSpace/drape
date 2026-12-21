package dev.drape.core;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.Node;

/** A decoded cape: one or more frames in Minecraft's 64x32 cape layout, scaled up for HD. */
public record CapeImage(List<BufferedImage> frames, int[] delaysMs, int scale) {
    public static final long MAX_BYTES = 10L * 1024 * 1024;
    public static final int MAX_SIDE = 4096;
    public static final int MAX_FRAMES = 120;

    public int width() { return 64 * scale; }
    public int height() { return 32 * scale; }

    /** Which frame to show after {@code ms} milliseconds. */
    public int frameAt(long ms) {
        long total = 0;
        for (int d : delaysMs) total += d;
        long t = Math.floorMod(ms, total);
        for (int i = 0; i < delaysMs.length; i++) {
            t -= delaysMs[i];
            if (t < 0) return i;
        }
        return 0;
    }

    public static CapeImage load(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        boolean gif = name.endsWith(".gif");
        if (!gif && !name.endsWith(".png")) throw new IOException("Use a PNG or GIF image");
        if (Files.size(file) > MAX_BYTES) throw new IOException("Image is over 10 MB");
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("That file is not a readable image");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, false, false);
                return gif ? loadGif(reader) : loadStill(reader);
            } catch (RuntimeException e) {
                throw new IOException("That image is damaged", e);
            } finally {
                reader.dispose();
            }
        }
    }

    private static void checkSize(int w, int h) throws IOException {
        if (w < 10 || h < 16) throw new IOException("Image must be at least 10x16");
        if (w > MAX_SIDE || h > MAX_SIDE) throw new IOException("Image must be 4096x4096 or smaller");
    }

    private static CapeImage loadStill(ImageReader reader) throws IOException {
        int w = reader.getWidth(0), h = reader.getHeight(0);
        checkSize(w, h);
        BufferedImage src = reader.read(0);
        int scale = chooseScale(w, h, 16);
        return new CapeImage(List.of(layout(src, scale)), new int[] {1000}, scale);
    }

    private static CapeImage loadGif(ImageReader reader) throws IOException {
        int count = reader.getNumImages(true);
        if (count > MAX_FRAMES) throw new IOException("GIF has more than " + MAX_FRAMES + " frames");
        int w = reader.getWidth(0), h = reader.getHeight(0);
        IIOMetadata stream = reader.getStreamMetadata();
        if (stream != null) {
            Node screen = child(stream.getAsTree(stream.getNativeMetadataFormatName()), "LogicalScreenDescriptor");
            if (screen != null) {
                w = Math.max(w, number(screen, "logicalScreenWidth"));
                h = Math.max(h, number(screen, "logicalScreenHeight"));
            }
        }
        checkSize(w, h);
        int scale = chooseScale(w, h, 8);
        BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        List<BufferedImage> frames = new ArrayList<>(count);
        int[] delays = new int[count];
        for (int i = 0; i < count; i++) {
            checkSize(Math.max(10, reader.getWidth(i)), Math.max(16, reader.getHeight(i)));
            BufferedImage frame = reader.read(i);
            IIOMetadata meta = reader.getImageMetadata(i);
            Node tree = meta.getAsTree(meta.getNativeMetadataFormatName());
            Node pos = child(tree, "ImageDescriptor");
            Node gce = child(tree, "GraphicControlExtension");
            int x = pos == null ? 0 : number(pos, "imageLeftPosition");
            int y = pos == null ? 0 : number(pos, "imageTopPosition");
            String disposal = gce == null ? "none" : attribute(gce, "disposalMethod");
            int delay = gce == null ? 10 : number(gce, "delayTime");

            BufferedImage before = disposal.equals("restoreToPrevious") ? copy(canvas) : null;
            Graphics2D g = canvas.createGraphics();
            g.drawImage(frame, x, y, null);
            g.dispose();
            frames.add(layout(canvas, scale));
            // Browsers treat very short delays as 100 ms; do the same.
            delays[i] = delay < 2 ? 100 : delay * 10;

            if (disposal.equals("restoreToBackgroundColor")) {
                Graphics2D clear = canvas.createGraphics();
                clear.setComposite(AlphaComposite.Clear);
                clear.fillRect(x, y, frame.getWidth(), frame.getHeight());
                clear.dispose();
            } else if (before != null) {
                canvas = before;
            }
        }
        return new CapeImage(List.copyOf(frames), delays, scale);
    }

    /** True for images that are already a cape texture sheet (2:1, such as 64x32). */
    static boolean isSheet(int w, int h) {
        return w == h * 2 && w % 64 == 0;
    }

    private static int chooseScale(int w, int h, int max) {
        int wanted = isSheet(w, h) ? w / 64 : Math.max(w / 10, h / 16);
        int scale = 1;
        while (scale < wanted && scale < max) scale *= 2;
        return scale;
    }

    private static BufferedImage layout(BufferedImage src, int s) {
        BufferedImage out = new BufferedImage(64 * s, 32 * s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if (isSheet(src.getWidth(), src.getHeight())) {
            g.drawImage(src, 0, 0, 64 * s, 32 * s, null);
        } else {
            // Any other picture: crop to the cape's 10:16 shape and paint every visible face.
            cover(g, src, 1 * s, 1 * s, 10 * s, 16 * s);   // cape, seen from behind
            cover(g, src, 12 * s, 1 * s, 10 * s, 16 * s);  // cape, inner side
            cover(g, src, 0, 1 * s, s, 16 * s);            // edges
            cover(g, src, 11 * s, 1 * s, s, 16 * s);
            cover(g, src, 1 * s, 0, 10 * s, s);
            cover(g, src, 11 * s, 0, 10 * s, s);
            cover(g, src, 36 * s, 2 * s, 10 * s, 20 * s);  // elytra wings
            cover(g, src, 24 * s, 2 * s, 10 * s, 20 * s);
            cover(g, src, 22 * s, 2 * s, 2 * s, 20 * s);
            cover(g, src, 34 * s, 2 * s, 2 * s, 20 * s);
            cover(g, src, 24 * s, 0, 20 * s, 2 * s);
        }
        g.dispose();
        return out;
    }

    private static void cover(Graphics2D g, BufferedImage src, int x, int y, int w, int h) {
        double want = (double) w / h;
        int cw = src.getWidth(), ch = src.getHeight();
        if ((double) cw / ch > want) cw = Math.max(1, (int) Math.round(ch * want));
        else ch = Math.max(1, (int) Math.round(cw / want));
        int sx = (src.getWidth() - cw) / 2, sy = (src.getHeight() - ch) / 2;
        g.drawImage(src, x, y, x + w, y + h, sx, sy, sx + cw, sy + ch, null);
    }

    private static BufferedImage copy(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static Node child(Node node, String name) {
        for (Node c = node.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (c.getNodeName().equals(name)) return c;
        }
        return null;
    }

    private static String attribute(Node node, String name) {
        return node.getAttributes().getNamedItem(name).getNodeValue();
    }

    private static int number(Node node, String name) {
        return Integer.parseInt(attribute(node, name));
    }
}
