import com.example.source.SourceArchive;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.*;
class SourceArchiveTest {
  static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);System.out.println("PASS "+msg);}
  static byte[] zip(String path,String body)throws Exception{
    ByteArrayOutputStream b=new ByteArrayOutputStream();
    try(ZipOutputStream z=new ZipOutputStream(b)){z.putNextEntry(new ZipEntry(path));z.write(body.getBytes(StandardCharsets.UTF_8));z.closeEntry();}return b.toByteArray();
  }
  public static void main(String[] args)throws Exception{
    File temp=Files.createTempDirectory("source-test").toFile();
    File src=new File(temp,"source");src.mkdirs();
    SourceArchive.extract(new ByteArrayInputStream(zip("repo/settings.gradle.kts","rootProject.name = \"demo\"")),src);
    SourceArchive.extract(new ByteArrayInputStream(zip("repo/app/src/main/AndroidManifest.xml","<manifest/>")),src);
    check(SourceArchive.gradleRoot(src).equals("repo"),"nested Gradle root detected");
    File gradle=SourceArchive.resolve(src,"repo/settings.gradle.kts");
    SourceArchive.writeText(gradle,"rootProject.name = \"edited\"");
    check(SourceArchive.readText(gradle).contains("edited"),"atomic text edit");
    ByteArrayOutputStream out=new ByteArrayOutputStream();SourceArchive.pack(src,out);
    File copy=new File(temp,"copy");SourceArchive.extract(new ByteArrayInputStream(out.toByteArray()),copy);
    check(SourceArchive.readText(SourceArchive.resolve(copy,"repo/settings.gradle.kts")).contains("edited"),"source ZIP round-trip preserves edit");
    check(SourceArchive.gradleRoot(copy).equals("repo"),"source ZIP round-trip preserves project structure");
    for(String name:new String[]{"../escape","/absolute","repo/../../escape","C:/file","repo\\..\\escape"}){
      boolean rejected=false;try{SourceArchive.extract(new ByteArrayInputStream(zip(name,"bad")),new File(temp,"bad"));}catch(IOException e){rejected=true;}
      check(rejected,"unsafe path rejected: "+name);
    }
  }
}
