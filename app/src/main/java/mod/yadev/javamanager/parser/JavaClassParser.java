package mod.yadev.javamanager.parser;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts public class identity and constructor capabilities. */
public final class JavaClassParser {
    private JavaClassParser() {}
    public static final class ClassInfo {
        public final String packageName,className,fullClassName;
        public final boolean canCreateDefaultInstance,canCreateContextInstance;
        private ClassInfo(String p,String c,String f,boolean d,boolean x){
            packageName=p;className=c;fullClassName=f;
            canCreateDefaultInstance=d;canCreateContextInstance=x;
        }
    }
    public static ClassInfo parse(String source,String fileName){
        if(source==null||source.trim().isEmpty()||fileName==null||!fileName.endsWith(".java"))return null;
        if(isAndroidComponent(source))return null;
        String className=fileName.substring(0,fileName.length()-5);
        if(!Pattern.compile("\\bpublic\\s+(?:(?:final|abstract)\\s+)*class\\s+"
                +Pattern.quote(className)+"\\b").matcher(source).find())return null;
        String packageName=JavaSourceParser.getPackageName(source);
        String full=packageName.isEmpty()?className:packageName+"."+className;
        return new ClassInfo(packageName,className,full,
                hasAccessibleNoArgConstructor(source,className),
                hasAccessibleContextConstructor(source,className));
    }
    public static boolean isAndroidComponent(String source){
        return Pattern.compile("\\bextends\\s+(?:[\\w.]+\\.)?"
                +"(?:AppCompatActivity|Activity|Fragment|Service|BroadcastReceiver|ContentProvider)\\b")
                .matcher(source).find();
    }
    private static boolean hasAccessibleNoArgConstructor(String source,String className){
        Matcher m=Pattern.compile("(?m)\\b(public|protected|private)?\\s*"+Pattern.quote(className)
                +"\\s*\\(([^)]*)\\)\\s*(?:throws\\s+[\\w.$,\\s]+)?\\{").matcher(source);
        boolean found=false;
        while(m.find()){
            found=true;String visibility=m.group(1);String params=m.group(2).trim();
            if(params.isEmpty()&&(visibility==null||visibility.equals("public")))return true;
        }
        return !found
                &&!Pattern.compile("\\bpublic\\s+abstract\\s+class\\s+"+Pattern.quote(className)+"\\b").matcher(source).find()
                &&Pattern.compile("\\bpublic\\s+(?:(?:final)\\s+)*class\\s+"+Pattern.quote(className)+"\\b").matcher(source).find();
    }
    private static boolean hasAccessibleContextConstructor(String source,String className){
        Matcher m=Pattern.compile("(?m)\\b(public|protected)?\\s*"+Pattern.quote(className)
                +"\\s*\\(\\s*(?:final\\s+)?(?:[\\w.$]+\\.)?Context\\s+[\\w$]+\\s*\\)"
                +"\\s*(?:throws\\s+[\\w.$,\\s]+)?\\{").matcher(source);
        return m.find();
    }
}
