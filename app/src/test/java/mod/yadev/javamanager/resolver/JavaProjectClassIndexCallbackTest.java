package mod.yadev.javamanager.resolver;

import org.junit.Test;

import java.util.List;

import mod.yadev.javamanager.parser.JavaCallbackInterfaceParser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class JavaProjectClassIndexCallbackTest {

    @Test
    public void indexesTopLevelCallbacksDeclaredInAnotherSourceFile() {
        JavaProjectClassIndex index = new JavaProjectClassIndex();

        index.addParsedSource(
                "package sample.callbacks; public interface OnResultCallback<T> {"
                + " void onResult(T value); }",
                "OnResultCallback.java", "/project/OnResultCallback.java");
        index.addParsedSource(
                "package sample; import sample.callbacks.OnResultCallback;"
                + " public class CallbackTask {"
                + " public static void run(OnResultCallback<String> callback) {} }",
                "CallbackTask.java", "/project/CallbackTask.java");

        List<JavaCallbackInterfaceParser.CallbackInterface> callbacks =
                index.findCallbacksByFullName("sample.callbacks.OnResultCallback");

        assertEquals(1, callbacks.size());
        assertEquals("OnResultCallback", callbacks.get(0).name);
        assertEquals("T", callbacks.get(0).typeParameters);
        assertEquals("onResult", callbacks.get(0).methods.get(0).methodName);
        assertEquals("/project/OnResultCallback.java",
                index.getCallbackSourcePath("sample.callbacks.OnResultCallback"));
    }

    @Test
    public void exposesSimpleNameLookupForAmbiguityChecks() {
        JavaProjectClassIndex index = new JavaProjectClassIndex();
        index.addParsedSource(
                "package one; public interface Listener { void onOne(); }",
                "Listener.java", "/one/Listener.java");
        index.addParsedSource(
                "package two; public interface Listener { void onTwo(); }",
                "Listener.java", "/two/Listener.java");

        assertEquals(2, index.findCallbacksBySimpleName("Listener").size());
        assertTrue(index.findCallbacksByFullName("one.Listener").size() == 1);
        assertTrue(index.findCallbacksByFullName("two.Listener").size() == 1);
    }
}
