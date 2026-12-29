import com.example.build.ApkTemplatePacker;
import java.io.File;
import java.nio.file.Files;

class PackRunner {
    public static void main(String[] args) throws Exception {
        if (args.length != 5) throw new IllegalArgumentException("template output project-id display-name project.json");
        ApkTemplatePacker.pack(new File(args[0]), new File(args[1]), args[2], args[3], Files.readAllBytes(new File(args[4]).toPath()));
        System.out.println(ApkTemplatePacker.packageFor(args[2]));
    }
}
