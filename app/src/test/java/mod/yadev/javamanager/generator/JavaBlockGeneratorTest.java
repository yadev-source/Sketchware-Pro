package mod.yadev.javamanager.generator;

import mod.yadev.javamanager.model.JavaMethodInfo;
import mod.yadev.javamanager.model.JavaMethodSignature;
import mod.yadev.javamanager.parser.JavaParameterParser;
import mod.yadev.javamanager.resolver.JavaProjectClassIndex;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;

import static org.junit.Assert.assertEquals;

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
                "Target",
                "sample.Target",
                method,
                true,
                false,
                "java_method_consume",
                signature,
                "_sample.Animal",
                index);

        assertEquals("Target.consume animal %m.sample.Animal.animal",
                definition.get("spec"));
        assertEquals("sample.Target.consume(%1$s);",
                definition.get("code"));
        assertEquals(" ",
                definition.get("type"));
    }
}
