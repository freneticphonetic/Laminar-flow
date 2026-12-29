package com.example.build;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Repackages a trusted, unsigned runner template. No compiler or network is required on device. */
public final class ApkTemplatePacker {
    public static final String PACKAGE = "com.workshop.export.p00000000000000000000000000000000";
    public static final String LABEL = "WORKSHOP_EXPORT_LABEL_PLACEHOLDER_0123456789ABCDE";
    private ApkTemplatePacker() {}
    public static String packageFor(String id) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (int i = 0; i < 16; i++) hex.append(String.format(Locale.ROOT, "%02x", digest[i] & 255));
        return "com.workshop.export.p" + hex;
    }
    public static String labelFor(String name) {
        String label = name.replaceAll("[^ -~]", " ").trim();
        if (label.isEmpty()) label = "Workshop project";
        if (label.length() > LABEL.length()) label = label.substring(0, LABEL.length());
        return String.format(Locale.ROOT, "%-" + LABEL.length() + "s", label);
    }
    static int replace(byte[] data, String from, String to) {
        if (from.length() != to.length()) throw new IllegalArgumentException("Replacement length differs");
        int count = 0;
        for (java.nio.charset.Charset encoding : new java.nio.charset.Charset[]{StandardCharsets.UTF_8, StandardCharsets.UTF_16LE}) {
            byte[] a = from.getBytes(encoding), b = to.getBytes(encoding);
            for (int i = 0; i <= data.length - a.length; i++) {
                boolean match = true;
                for (int j = 0; j < a.length; j++) if (data[i+j] != a[j]) { match = false; break; }
                if (match) { System.arraycopy(b, 0, data, i, b.length); count++; i += a.length - 1; }
            }
        }
        return count;
    }
    private static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[65536]; int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }
    private static final class Count extends FilterOutputStream {
        long count;
        Count(OutputStream out) { super(out); }
        @Override public void write(int b) throws IOException { out.write(b); count++; }
        @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b,off,len); count += len; }
    }
    public static void pack(File template, File output, String id, String name, byte[] json) throws Exception {
        packWithDex(template, output, id, name, json, null);
    }
    public static void packWithDex(File template, File output, String id, String name, byte[] json, File[] dexFiles) throws Exception {
        String packageName = packageFor(id);
        boolean manifest = false, project = false;
        try (ZipFile src = new ZipFile(template); Count count = new Count(new BufferedOutputStream(new FileOutputStream(output))); ZipOutputStream dst = new ZipOutputStream(count)) {
            Enumeration<? extends ZipEntry> entries = src.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String path = e.getName();
                if (dexFiles != null && path.matches("classes[0-9]*\\.dex")) continue;
                if (e.isDirectory() || path.matches("(?i)META-INF/[^/]+\\.(SF|RSA|DSA|EC)") || path.equals("META-INF/MANIFEST.MF")) continue;
                byte[] bytes;
                try (InputStream in = src.getInputStream(e)) { bytes = read(in); }
                if (path.equals("AndroidManifest.xml")) {
                    if (replace(bytes, PACKAGE, packageName) == 0) throw new IOException("Runner package marker missing");
                    if (replace(bytes, LABEL, labelFor(name)) == 0) throw new IOException("Runner label marker missing");
                    manifest = true;
                } else if (path.equals("resources.arsc")) {
                    replace(bytes, PACKAGE, packageName);
                } else if (path.equals("assets/project.json")) {
                    bytes = json;
                    project = true;
                }
                ZipEntry next = new ZipEntry(path);
                // Android 11+ requires uncompressed, aligned resources.arsc.
                if (path.equals("resources.arsc")) {
                    next.setMethod(ZipEntry.STORED);
                    CRC32 crc = new CRC32(); crc.update(bytes);
                    next.setSize(bytes.length); next.setCompressedSize(bytes.length); next.setCrc(crc.getValue());
                    int pad = (int)((4 - (count.count + 30 + path.getBytes(StandardCharsets.UTF_8).length + 4) % 4) % 4);
                    byte[] extra = new byte[4 + pad];
                    extra[0] = 0x35; extra[1] = (byte)0xd9; extra[2] = (byte)pad;
                    next.setExtra(extra);
                }
                dst.putNextEntry(next); dst.write(bytes); dst.closeEntry();
            }
            if (dexFiles != null) {
                if (dexFiles.length == 0) throw new IOException("No compiled DEX");
                for (File dex : dexFiles) {
                    ZipEntry next = new ZipEntry(dex.getName());
                    dst.putNextEntry(next);
                    try (InputStream in = new FileInputStream(dex)) { byte[] buf = new byte[32768]; int n; while ((n = in.read(buf)) != -1) dst.write(buf,0,n); }
                    dst.closeEntry();
                }
            }
            if (!manifest || !project) throw new IOException("Incomplete runner template");
        } catch (Exception e) {
            output.delete();
            throw e;
        }
    }
}
