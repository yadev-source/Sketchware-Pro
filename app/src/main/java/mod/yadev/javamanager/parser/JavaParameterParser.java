package mod.yadev.javamanager.parser;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Splits and parses method parameter declarations. */
public final class JavaParameterParser {
    private static final Pattern PARAMETER=Pattern.compile("(.+?)\\s+([A-Za-z_$][\\w$]*)$");
    private JavaParameterParser(){}
    public static final class ParameterInfo {
        public final String type,name;
        private ParameterInfo(String t,String n){type=t;name=n;}
    }
    public static ParameterInfo parse(String raw){
        if(raw==null)return null;
        String value=raw.trim().replaceAll("@[\\w.]+(?:\\([^)]*\\))?\\s*","");
        value=value.replaceFirst("^final\\s+","").trim().replace("...","[]");
        Matcher m=PARAMETER.matcher(value);
        if(!m.find())return null;
        String type=JavaSourceParser.normalizeType(m.group(1)),name=m.group(2);
        return type.isEmpty()||name.isEmpty()?null:new ParameterInfo(type,name);
    }
    public static ArrayList<String> split(String text){
        ArrayList<String> result=new ArrayList<>();
        if(text==null||text.trim().isEmpty())return result;
        int angle=0,paren=0,bracket=0,start=0;
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);
            if(c=='<')angle++;else if(c=='>')angle--;
            else if(c=='(')paren++;else if(c==')')paren--;
            else if(c=='[')bracket++;else if(c==']')bracket--;
            else if(c==','&&angle==0&&paren==0&&bracket==0){result.add(text.substring(start,i));start=i+1;}
        }
        result.add(text.substring(start));return result;
    }
}
