package mod.yadev.javamanager.parser;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts public method declarations from comment-masked source. */
public final class JavaMethodParser {
    private static final Pattern METHOD=Pattern.compile("\\bpublic\\s+"
            +"((?:(?:static|final|synchronized|native|strictfp|abstract|default)\\s+)*)"
            +"([\\w.$<>?,\\[\\] ]+?)\\s+(\\w+)\\s*\\(([^)]*)\\)\\s*"
            +"(?:throws\\s+[\\w.$,\\s]+)?[\\{;]");
    private JavaMethodParser(){}
    public static final class MethodInfo {
        public final String modifiers,returnType,methodName,parametersText;
        private MethodInfo(String m,String r,String n,String p){modifiers=m;returnType=r;methodName=n;parametersText=p;}
        public boolean isStatic(){return modifiers.matches("(?s).*\\bstatic\\b.*");}
        public boolean isAbstract(){return modifiers.contains("abstract");}
    }
    public static ArrayList<MethodInfo> parse(String source){
        ArrayList<MethodInfo> result=new ArrayList<>();
        if(source==null||source.isEmpty())return result;
        Matcher m=METHOD.matcher(source);
        while(m.find()){
            String modifiers=m.group(1)==null?"":m.group(1);
            result.add(new MethodInfo(modifiers,JavaSourceParser.normalizeType(m.group(2)),
                    m.group(3),m.group(4).trim()));
        }
        return result;
    }
}
