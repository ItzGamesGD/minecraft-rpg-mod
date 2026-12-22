package dev.itzgamesgd.rpgmod.gametest.playloop;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Optional screen recording of the X display with ffmpeg, for the play loop workflow. Records only when
 * {@code -Drpgmod.playloop.video.dir} is set and a display exists; anything missing just skips the video.
 */
final class E1Video {
    private final Process process;
    private final String name;

    private E1Video(Process process, String name) {
        this.process = process;
        this.name = name;
    }

    static E1Video start(String name) {
        String dir = System.getProperty("rpgmod.playloop.video.dir", "");
        String display = System.getenv("DISPLAY");
        if (dir.isBlank() || display == null || display.isBlank()) {
            System.out.println("RPG_PLAYLOOP_VIDEO_SKIPPED " + name + " (no video dir or display)");
            return null;
        }
        try {
            Path out = Path.of(dir);
            Files.createDirectories(out);
            ProcessBuilder builder = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error", "-y",
                    "-f", "x11grab", "-framerate", "15", "-video_size", "1280x720", "-i", display,
                    "-c:v", "libx264", "-preset", "ultrafast", "-crf", "30", "-pix_fmt", "yuv420p",
                    out.resolve(name).toString());
            builder.redirectErrorStream(true);
            builder.redirectOutput(out.resolve(name + ".log").toFile());
            Process process = builder.start();
            System.out.println("RPG_PLAYLOOP_VIDEO_START " + name);
            return new E1Video(process, name);
        } catch (IOException | RuntimeException e) {
            System.out.println("RPG_PLAYLOOP_VIDEO_SKIPPED " + name + " (" + e.getMessage() + ")");
            return null;
        }
    }

    /** Asks ffmpeg to finish the file ("q"), then waits for it. */
    void stop() {
        try (OutputStream in = process.getOutputStream()) {
            in.write('q');
            in.flush();
        } catch (IOException ignored) {
            // ffmpeg may already have exited; the exit code below says so.
        }
        try {
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroy();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroy();
        }
        System.out.println("RPG_PLAYLOOP_VIDEO " + name + " exit=" + (process.isAlive() ? "killed" : process.exitValue()));
    }
}
