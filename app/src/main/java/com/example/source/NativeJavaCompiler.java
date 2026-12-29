package com.example.source;

import java.io.*;
import java.util.*;
import com.android.tools.r8.D8;
import com.android.tools.r8.D8Command;
import com.android.tools.r8.OutputMode;
import org.eclipse.jdt.internal.compiler.batch.Main;

/** In-process Java 8 -> DEX; never executes imported classes or Gradle scripts. */
public final class NativeJavaCompiler {
    private NativeJavaCompiler(){}
    public static File[] compile(File androidJar, File work, List<File> sources, String entryClass) throws Exception {
        if(!entryClass.matches("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+")) throw new IOException("Invalid launcher class");
        File shim=new File(work,"GeneratedEntryActivity.java");
        try(Writer out=new OutputStreamWriter(new FileOutputStream(shim),"UTF-8")){
            out.write("package com.workshop.source; public class GeneratedEntryActivity extends "+entryClass+" {}");
        }
        File classes=new File(work,"classes"),dex=new File(work,"dex");classes.mkdirs();dex.mkdirs();
        List<String> args=new ArrayList<>(Arrays.asList("-1.8","-target","1.8","-proc:none","-encoding","UTF-8","-bootclasspath",androidJar.getAbsolutePath(),"-classpath",androidJar.getAbsolutePath(),"-d",classes.getAbsolutePath()));
        for(File f:sources)args.add(f.getAbsolutePath());args.add(shim.getAbsolutePath());
        StringWriter messages=new StringWriter();PrintWriter log=new PrintWriter(messages);
        boolean ok=Main.compile(args.toArray(new String[0]),log,log,null);log.flush();
        if(!ok)throw new IOException("Java compilation failed:\n"+messages.toString());
        List<java.nio.file.Path> compiled=new ArrayList<>();
        ArrayDeque<File> stack=new ArrayDeque<>();stack.push(classes);
        while(!stack.isEmpty()){File f=stack.pop();File[] children=f.listFiles();if(children!=null)for(File child:children){if(child.isDirectory())stack.push(child);else if(child.getName().endsWith(".class"))compiled.add(child.toPath());}}
        D8.run(D8Command.builder().addProgramFiles(compiled).addLibraryFiles(androidJar.toPath()).setMinApiLevel(26).setOutput(dex.toPath(),OutputMode.DexIndexed).build());
        File[] result=dex.listFiles((dir,name)->name.matches("classes[0-9]*\\.dex"));
        if(result==null||result.length==0)throw new IOException("DEX generation produced no output");
        Arrays.sort(result,Comparator.comparing(File::getName));return result;
    }
}
