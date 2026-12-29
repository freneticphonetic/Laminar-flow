import com.example.source.NativeJavaCompiler;
import com.example.build.ApkTemplatePacker;
import java.io.File;
import java.util.Collections;
class NativeSourcePackTest {
  public static void main(String[] args)throws Exception {
    File work=new File(args[1]);work.mkdirs();
    File[] dex=NativeJavaCompiler.compile(new File(args[0]),work,Collections.singletonList(new File(args[2])),"com.example.hello.HelloActivity");
    ApkTemplatePacker.packWithDex(new File(args[3]),new File(args[4]),"native-hello-demo","Hello Workshop",new byte[]{123,125},dex);
    System.out.println("PASS compiled Java and replaced DEX in real native APK template");
  }
}
