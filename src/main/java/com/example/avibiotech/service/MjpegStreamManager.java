package com.example.avibiotech.service;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps one long-lived MJPEG connection per camera URL and caches the latest decoded frame. */
@Service
public class MjpegStreamManager {

    private final Map<String, byte[]> latestFrame  = new ConcurrentHashMap<>();
    private final Map<String, Thread>  readerThreads = new ConcurrentHashMap<>();
    private final Map<String, Long>    lastFrameTime = new ConcurrentHashMap<>();

    private static final long STALE_FRAME_MS = 8000;

    // Returns the latest frame only if it's fresh; returns empty if the camera is disconnected.
    public byte[] getLatestFrame(String url) {
        ensureReaderRunning(url);
        if (getLastFrameAge(url) > STALE_FRAME_MS) return new byte[0];
        return latestFrame.getOrDefault(url, new byte[0]);
    }

    public long getLastFrameAge(String url) {
        Long t = lastFrameTime.get(url);
        return t == null ? Long.MAX_VALUE : System.currentTimeMillis() - t;
    }

    private void ensureReaderRunning(String url) {
        Thread t = readerThreads.get(url);
        if (t != null && t.isAlive()) return;
        Thread reader = new Thread(() -> runReaderLoop(url), "mjpeg-reader-" + url.hashCode());
        reader.setDaemon(true);
        readerThreads.put(url, reader);
        reader.start();
    }

    /** Opens the stream once, decodes frames continuously, reconnects only on real drop. */
    private void runReaderLoop(String url) {
        while (true) {
            try {
                URL camUrl = new URL(url);
                URLConnection conn = camUrl.openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "AVIBIOTECH-Stream/1.0");
                try (InputStream is = conn.getInputStream()) {
                    System.out.println("[MJPEG] Connected to " + url);
                    while (true) {
                        byte[] frame = readOneJpegFrame(is);
                        if (frame.length < 1000) break;
                        latestFrame.put(url, frame);
                        lastFrameTime.put(url, System.currentTimeMillis());
                    }
                }
            } catch (Exception e) {
                System.err.println("[MJPEG] " + url + " dropped: " + e.getMessage());
            }
            try { Thread.sleep(2000); } catch (InterruptedException ignored) { return; }
        }
    }

    /** Reads one JPEG frame (FF D8 ... FF D9) out of the open MJPEG multipart stream. */
    private byte[] readOneJpegFrame(InputStream is) throws IOException {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        int prev = -1, b, total = 0;
        boolean started = false;
        while ((b = is.read()) != -1 && total < 2_000_000) {
            total++;
            if (!started) {
                if (prev == 0xFF && b == 0xD8) { started = true; buf.write(0xFF); buf.write(0xD8); }
            } else {
                buf.write(b);
                if (prev == 0xFF && b == 0xD9) break;
            }
            prev = b;
        }
        return buf.toByteArray();
    }
}
