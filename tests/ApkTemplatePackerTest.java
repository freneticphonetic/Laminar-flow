import com.example.build.ApkTemplatePacker;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

class ApkTemplatePackerTest {
    static void require(boolean ok,String message) { if (!ok) throw new AssertionError(message); System.out.println("PASS " + message); }
    static void entry(ZipOutputStream out,String path,byte[] data) throws Exception {
        out.putNextEntry(new ZipEntry(path)); out.write(data); out.closeEntry();
    }
    static byte[] get(ZipFile file,String path) throws Exception { try(InputStream in=file.getInputStream(file.getEntry(path))){return in.readAllBytes();} }
    static int u16(byte[] b,int p){return (b[p]&255)|((b[p+1]&255)<<8);}
    public static void main(String[] args) throws Exception {
        File dir=Files.createTempDirectory("packer-test").toFile();
        File tpl=new File(dir,"template.apk"), out=new File(dir,"out.apk");
        byte[] app="{\"name\":\"Test\"}".getBytes(StandardCharsets.UTF_8);
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(tpl))){
            entry(z,"AndroidManifest.xml",(ApkTemplatePacker.PACKAGE+" "+ApkTemplatePacker.LABEL).getBytes(StandardCharsets.UTF_8));
            entry(z,"resources.arsc",ApkTemplatePacker.PACKAGE.getBytes(StandardCharsets.UTF_16LE));
            entry(z,"classes.dex",new byte[]{1,2,3,4});
            entry(z,"assets/project.json",new byte[]{0});
            entry(z,"META-INF/OLD.SF",new byte[]{0});
        }
        ApkTemplatePacker.pack(tpl,out,"project-a","My App",app);
        String id=ApkTemplatePacker.packageFor("project-a");
        try(ZipFile z=new ZipFile(out)){
            require(new String(get(z,"AndroidManifest.xml"),StandardCharsets.UTF_8).contains(id),"manifest package patched");
            require(new String(get(z,"AndroidManifest.xml"),StandardCharsets.UTF_8).contains("My App"),"manifest label patched");
            require(new String(get(z,"resources.arsc"),StandardCharsets.UTF_16LE).equals(id),"UTF-16 package patched");
            require(z.getEntry("resources.arsc").getMethod()==ZipEntry.STORED,"resource table stored");
            require(Arrays.equals(get(z,"assets/project.json"),app),"project asset replaced");
            require(Arrays.equals(get(z,"classes.dex"),new byte[]{1,2,3,4}),"runtime bytecode preserved");
            require(z.getEntry("META-INF/OLD.SF")==null,"stale signature removed");
        }
        byte[] zip=Files.readAllBytes(out.toPath());
        boolean aligned=false;
        for(int p=0;p<zip.length-30;p++){
            if(zip[p]!=0x50 || zip[p+1]!=0x4b || zip[p+2]!=3 || zip[p+3]!=4) continue;
            int n=u16(zip,p+26), extra=u16(zip,p+28);
            if(p+30+n>zip.length)continue;
            if(new String(zip,p+30,n,StandardCharsets.UTF_8).equals("resources.arsc")) aligned=(p+30+n+extra)%4==0;
        }
        require(aligned,"resource table four-byte aligned");
        require(id.equals(ApkTemplatePacker.packageFor("project-a")) && !id.equals(ApkTemplatePacker.packageFor("project-b")),"stable distinct package identities");
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(tpl))){entry(z,"AndroidManifest.xml","invalid".getBytes());}
        boolean failed=false;try{ApkTemplatePacker.pack(tpl,out,"a","A",app);}catch(IOException e){failed=true;}
        require(failed && !out.exists(),"invalid template rejected without output");
    }
}
