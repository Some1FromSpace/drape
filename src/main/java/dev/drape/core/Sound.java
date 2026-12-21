package dev.drape.core;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.SourceDataLine;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

/** Plays one MP3 once, on its own thread. */
public final class Sound {
    private static volatile Thread current;

    private Sound() {}

    public static boolean isPlaying() {
        Thread t = current;
        return t != null && t.isAlive();
    }

    public static synchronized void stop() {
        Thread t = current;
        current = null;
        if (t != null) t.interrupt();
    }

    /** @param volume 0 to 1, taken from the game's master volume */
    public static synchronized void play(Path file, float volume) {
        stop();
        if (volume <= 0 || !Files.exists(file)) return;
        Thread t = new Thread(() -> run(file, volume), "Drape sound");
        t.setDaemon(true);
        current = t;
        t.start();
    }

    private static void run(Path file, float volume) {
        SourceDataLine line = null;
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            Bitstream stream = new Bitstream(in);
            Decoder decoder = new Decoder();
            Header header;
            while (current == Thread.currentThread() && (header = stream.readFrame()) != null) {
                SampleBuffer out = (SampleBuffer) decoder.decodeFrame(header, stream);
                if (line == null) {
                    AudioFormat format = new AudioFormat(out.getSampleFrequency(), 16, out.getChannelCount(), true, false);
                    line = AudioSystem.getSourceDataLine(format);
                    line.open(format);
                    if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                        FloatControl gain = (FloatControl) line.getControl(FloatControl.Type.MASTER_GAIN);
                        float db = (float) (20 * Math.log10(volume));
                        gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
                    }
                    line.start();
                }
                short[] samples = out.getBuffer();
                byte[] bytes = new byte[out.getBufferLength() * 2];
                for (int i = 0; i < out.getBufferLength(); i++) {
                    bytes[i * 2] = (byte) samples[i];
                    bytes[i * 2 + 1] = (byte) (samples[i] >> 8);
                }
                line.write(bytes, 0, bytes.length);
                stream.closeFrame();
            }
            if (line != null && current == Thread.currentThread()) line.drain();
        } catch (Exception e) {
            System.err.println("[Drape] Could not play " + file.getFileName() + ": " + e);
        } finally {
            if (line != null) line.close();
        }
    }
}
