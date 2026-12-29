package com.example.source;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Offline, bounded, non-executing source archive operations. */
public final class SourceArchive {
    public static final long MAX_BYTES = 512L * 1024 * 1024;
    public static final int MAX_ENTRIES = 20000;
    public static final int MAX_TEXT = 1024 * 1024;
    private SourceArchive() {}
    public static File resolve(File root, String relative) throws IOException {
        if (relative.isEmpty()) return root.getCanonicalFile();
        if (relative.indexOf('\\') >= 0 || relative.indexOf('\0') >= 0 || relative.startsWith("/") || relative.matches("^[A-Za-z]:.*"))
            throw new IOException("Unsafe archive path");
        for (String part : relative.split("/", -1))
            if (part.equals("..") || part.equals(".") || part.isEmpty()) throw new IOException("Unsafe archive path");
        File result = new File(root, relative).getCanonicalFile();
        if (!result.getPath().startsWith(root.getCanonicalPath() + File.separator)) throw new IOException("Path outside source workspace");
        return result;
    }
    public static void extract(InputStream input, File root) throws IOException {
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Could not create repository");
        long total = 0; int count = 0;
        Set<String> seen = new HashSet<>();
        byte[] b = new byte[32768];
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > MAX_ENTRIES) throw new IOException("Archive contains too many entries");
                String path = entry.getName();
                if (entry.isDirectory() && path.endsWith("/")) path = path.substring(0,path.length()-1);
                File out = resolve(root, path);
                if (path.isEmpty() || !seen.add(path)) throw new IOException("Duplicate or empty archive entry");
                if (entry.isDirectory()) {
                    if (!out.isDirectory() && !out.mkdirs()) throw new IOException("Could not create directory");
                } else {
                    if (out.exists()) throw new IOException("Archive entry collides with directory");
                    File parent = out.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Could not create directory");
                    try (OutputStream dest = new BufferedOutputStream(new FileOutputStream(out))) {
                        int n;
                        while ((n = zip.read(b)) != -1) {
                            total += n;
                            if (total > MAX_BYTES) throw new IOException("Archive exceeds 512 MiB extracted limit");
                            dest.write(b,0,n);
                        }
                    }
                }
                zip.closeEntry();
            }
        }
        if (count == 0) throw new IOException("ZIP archive is empty or invalid");
    }
    public static String gradleRoot(File root) throws IOException {
        List<String> candidates = new ArrayList<>();
        boolean manifest = false;
        ArrayDeque<File> stack = new ArrayDeque<>(); stack.push(root);
        while (!stack.isEmpty()) {
            File f = stack.pop();
            File[] children = f.listFiles();
            if (children == null) continue;
            for (File child: children) {
                if (child.isDirectory()) stack.push(child);
                else if (child.getName().equals("AndroidManifest.xml")) manifest = true;
                else if (child.getName().equals("settings.gradle") || child.getName().equals("settings.gradle.kts"))
                    candidates.add(relative(root, f));
            }
        }
        if (!manifest || candidates.isEmpty()) throw new IOException("No Android Gradle project found (settings.gradle and AndroidManifest.xml required)");
        candidates.sort(Comparator.comparingInt(String::length));
        String first = candidates.get(0);
        for (String c:candidates) if (!c.equals(first) && !first.isEmpty() && !c.startsWith(first+"/"))
            throw new IOException("Multiple independent Gradle projects; import one project at a time");
        return first;
    }
    public static String relative(File root, File f) throws IOException {
        String base=root.getCanonicalPath(), dest=f.getCanonicalPath();
        if(dest.equals(base)) return "";
        if(!dest.startsWith(base+File.separator)) throw new IOException("Outside workspace");
        return dest.substring(base.length()+1).replace(File.separatorChar,'/');
    }
    public static void pack(File root, OutputStream output) throws IOException {
        byte[] buf = new byte[32768]; long total=0; int count=0;
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(output))) {
            ArrayDeque<File> queue = new ArrayDeque<>(); queue.push(root);
            while(!queue.isEmpty()){
                File dir=queue.pop(); File[] children=dir.listFiles(); if(children==null) throw new IOException("Unreadable directory");
                Arrays.sort(children, Comparator.comparing(File::getName));
                for(File f:children){
                    if(++count>MAX_ENTRIES) throw new IOException("Too many files");
                    String rel=relative(root,f);
                    zip.putNextEntry(new ZipEntry(rel+(f.isDirectory()?"/":"")));
                    if(f.isDirectory()) queue.push(f); else {
                        try(InputStream in=new FileInputStream(f)){int n;while((n=in.read(buf))!=-1){total+=n;if(total>MAX_BYTES)throw new IOException("Workspace exceeds size limit");zip.write(buf,0,n);}}
                    }
                    zip.closeEntry();
                }
            }
        }
    }
    public static String readText(File file) throws IOException {
        if (!file.isFile() || file.length()>MAX_TEXT) throw new IOException("Choose a text file up to 1 MiB");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=new FileInputStream(file)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>MAX_TEXT)throw new IOException("Text file too large");out.write(b,0,n);}}
        byte[] bytes=out.toByteArray(); for(byte b:bytes) if(b==0)throw new IOException("Binary file; preserved without editing");
        try { return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString(); }
        catch(CharacterCodingException e){ throw new IOException("Non-UTF-8 file; preserved without editing"); }
    }
    public static void writeText(File file, String text) throws IOException {
        if(!file.isFile()) throw new IOException("Source file missing");
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8); if(bytes.length>MAX_TEXT)throw new IOException("Text file too large");
        File tmp=File.createTempFile(".workshop-edit-", ".tmp",file.getParentFile());
        try {
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
            // Same-directory rename is atomic on Android's private filesystem.
            if(!tmp.renameTo(file))throw new IOException("Could not replace source file");
        } finally { if(tmp.exists())tmp.delete(); }
    }
}
