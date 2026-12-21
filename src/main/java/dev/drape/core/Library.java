package dev.drape.core;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.stream.Stream;

/** The capes folder and the saved choices. */
public final class Library {
    private final Path root;
    private final Path capes;
    private final Path settingsFile;
    private final Properties settings = new Properties();

    public Library(Path root) throws IOException {
        this.root = root;
        this.capes = root.resolve("capes");
        this.settingsFile = root.resolve("settings.properties");
        Files.createDirectories(capes);
        if (Files.exists(settingsFile)) {
            try (Reader in = Files.newBufferedReader(settingsFile, StandardCharsets.UTF_8)) {
                settings.load(in);
            } catch (IllegalArgumentException ignored) {
                settings.clear(); // unreadable settings: start fresh
            }
        }
    }

    public Path folder() { return capes; }

    public List<String> list() {
        try (Stream<Path> files = Files.list(capes)) {
            return files.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(n -> extension(n).equals("png") || extension(n).equals("gif"))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    public Path file(String name) { return capes.resolve(name); }

    /** The MP3 that belongs to a cape, whether or not it exists yet. */
    public Path soundFor(String cape) { return capes.resolve(cape + ".mp3"); }

    /** Validates the image, copies it in and returns its name in the library. */
    public String addImage(Path source) throws IOException {
        CapeImage.load(source);
        String original = source.getFileName().toString();
        String ext = extension(original);
        String base = original.substring(0, original.length() - ext.length() - 1);
        String name = base + "." + ext;
        for (int i = 2; Files.exists(file(name)) && !Files.isSameFile(source, file(name)); i++) {
            name = base + " " + i + "." + ext;
        }
        if (!Files.exists(file(name))) Files.copy(source, file(name));
        return name;
    }

    public void addSound(String cape, Path source) throws IOException {
        if (cape.isEmpty()) throw new IOException("Pick a cape first, then drop the MP3");
        if (Files.size(source) > CapeImage.MAX_BYTES) throw new IOException("MP3 is over 10 MB");
        Files.copy(source, soundFor(cape), StandardCopyOption.REPLACE_EXISTING);
    }

    public void setFont(Path source) throws IOException {
        if (Files.size(source) > CapeImage.MAX_BYTES) throw new IOException("Font is over 10 MB");
        try {
            java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, source.toFile());
        } catch (java.awt.FontFormatException e) {
            throw new IOException("That font file is damaged", e);
        }
        Files.copy(source, customFont(), StandardCopyOption.REPLACE_EXISTING);
    }

    public Path customFont() { return root.resolve("menu-font.ttf"); }

    public void delete(String cape) throws IOException {
        Files.deleteIfExists(soundFor(cape));
        Files.deleteIfExists(file(cape));
        if (cape.equals(selected())) select("");
    }

    public String selected() { return settings.getProperty("cape", ""); }

    public void select(String name) throws IOException {
        settings.setProperty("cape", name);
        try (Writer out = Files.newBufferedWriter(settingsFile, StandardCharsets.UTF_8)) {
            settings.store(out, "Drape");
        }
    }

    public static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
