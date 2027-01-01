package mod.yadev.javamanager.generator;

import mod.yadev.javamanager.model.JavaMethodInfo;
import mod.yadev.javamanager.model.JavaMethodSignature;
import mod.yadev.javamanager.diagnostics.JavaMethodValidator;
import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.resolver.JavaProjectClassIndex;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class JavaBlockGeneratorTest {

    @Test
    public void keepsProjectFqnAsMenuSocketTypeAndParameterNameAsMenuValue() {
        JavaProjectClassIndex index = new JavaProjectClassIndex();
        index.addClass("sample", "Animal", "sample.Animal", "Animal.java");

        JavaMethodInfo method = new JavaMethodInfo(
                "public static",
                "void",
                "consume",
                Collections.singletonList(
                        new JavaParameterParser.ParameterInfo("sample.Animal", "animal")));

        JavaMethodSignature signature = new JavaMethodSignature(
                "sample.Target",
                "consume",
                Collections.singletonList("sample.Animal"));

        HashMap<String, Object> definition = JavaBlockGenerator.generate(
                "Target", "sample.Target", method, true, false,
                "java_method_consume", signature, "_sample.Animal", index);

        assertEquals("Target.consume animal %m.sample~Animal", definition.get("spec"));
        assertEquals("sample.Target.consume(%1$s);", definition.get("code"));
        assertEquals(" ", definition.get("type"));
    }

    @Test
    public void instanceMethodUsesSelectedObjectReceiverInsteadOfConstructingObject() {
        JavaProjectClassIndex index = new JavaProjectClassIndex();
        index.addClass("sample", "Animal", "sample.Animal", "Animal.java");

        JavaMethodInfo method = new JavaMethodInfo(
                "public",
                "void",
                "feed",
                Collections.singletonList(
                        new JavaParameterParser.ParameterInfo("String", "food")));

        JavaMethodSignature signature = new JavaMethodSignature(
                "sample.Animal", "feed", Collections.singletonList("String"));

        HashMap<String, Object> definition = JavaBlockGenerator.generate(
                "Animal", "sample.Animal", method, false, false,
                "java_method_feed", signature, "_String", index);

        assertNotNull(definition);
        assertEquals("Animal.feed this %m.Animal food %s", definition.get("spec"));
        assertEquals("%1$s.feed(%2$s);", definition.get("code"));
    }

    @Test
    public void usesEncodedFqnWhenProjectClassesShareSimpleName() {
        JavaProjectClassIndex index = new JavaProjectClassIndex();
        index.addClass("one", "Animal", "one.Animal", "one/Animal.java");
        index.addClass("two", "Animal", "two.Animal", "two/Animal.java");

        JavaMethodInfo method = new JavaMethodInfo(
                "public", "void", "feed", Collections.emptyList());
        JavaMethodSignature signature = new JavaMethodSignature(
                "one.Animal", "feed", Collections.emptyList());

        HashMap<String, Object> definition = JavaBlockGenerator.generate(
                "Animal", "one.Animal", method, false, false,
                "java_method_feed", signature, "", index);

        assertNotNull(definition);
        assertEquals("Animal.feed this %m.one~Animal", definition.get("spec"));
    }

    @Test
    public void instanceMethodSupportsContextParameterWithoutCreatingReceiver() {
        JavaProjectClassIndex index = new JavaProjectClassIndex();
        index.addClass("sample", "Animal", "sample.Animal", "Animal.java");

        JavaMethodInfo method = new JavaMethodInfo(
                "public",
                "void",
                "bind",
                Arrays.asList(
                        new JavaParameterParser.ParameterInfo("android.content.Context", "context"),
                        new JavaParameterParser.ParameterInfo("String", "name")));

        JavaMethodSignature signature = new JavaMethodSignature(
                "sample.Animal", "bind", Arrays.asList("Context", "String"));

        HashMap<String, Object> definition = JavaBlockGenerator.generate(
                "Animal", "sample.Animal", method, false, false,
                "java_method_bind", signature, "_Context_String", index);

        assertNotNull(definition);
        assertEquals("Animal.bind this %m.Animal context %s name %s",
                definition.get("spec"));
        assertEquals("%1$s.bind(getApplicationContext(), %2$s);",
                definition.get("code"));
    }
    @Test
    public void validatorDoesNotRequireConstructorForInstanceMethod() {
        JavaMethodInfo method = new JavaMethodInfo(
                "public", "void", "run", Collections.emptyList());

        assertEquals(null, JavaMethodValidator.validate(
                "Animal.java", "Animal", method, false, false));
    }

    @Test
    public void validatorAllowsAbstractMethodForRuntimeReceiverDispatch() {
        JavaMethodInfo method = new JavaMethodInfo(
                "public abstract", "void", "move", Collections.emptyList());

        assertEquals(null, JavaMethodValidator.validate(
                "Animal.java", "Animal", method, false, false));
    }

}
