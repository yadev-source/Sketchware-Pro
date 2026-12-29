package mod.yadev.javamanager.resolver;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import mod.yadev.javamanager.parser.JavaFieldDeclarationParser;

public class JavaProjectClassIndexTest {

    @Test
    public void resolvesClassInheritanceTransitively() {
        JavaProjectClassIndex index = createIndex();

        assertTrue(index.isAssignableTo(
                "sample.Puppy", "sample.Animal"));
        assertTrue(index.isAssignableTo(
                "sample.Dog", "sample.Animal"));
        assertFalse(index.isAssignableTo(
                "sample.Animal", "sample.Dog"));
    }

    @Test
    public void resolvesImplementedAndExtendedInterfacesTransitively() {
        JavaProjectClassIndex index = createIndex();

        assertTrue(index.isAssignableTo(
                "sample.Cat", "sample.Pet"));
        assertTrue(index.isAssignableTo(
                "sample.Cat", "sample.LivingThing"));
        assertFalse(index.isAssignableTo(
                "sample.LivingThing", "sample.Cat"));
    }

    @Test
    public void indexesPackagePrivateTopLevelClasses() {
        JavaProjectClassIndex index = new JavaProjectClassIndex();
        index.addParsedSource(
                "package sample; final class InternalAnimal {}",
                "InternalAnimal.java",
                "InternalAnimal.java");

        assertTrue(index.containsFullName("sample.InternalAnimal"));
    }

    @Test
    public void resolvesCustomFieldTypeForLogicPaletteAndMenuSockets() {
        JavaProjectClassIndex index = createIndex();
        JavaTypeResolver resolver = JavaTypeResolver.fromSource(
                "package sample; import sample.Dog; public class Main {}",
                "sample",
                "Main",
                index);

        List<JavaFieldDeclarationParser.FieldInfo> fields =
                JavaFieldDeclarationParser.parse("private Dog selectedDog;");

        assertEquals(1, fields.size());
        String resolvedType = resolver.resolveType(fields.get(0).type);
        assertEquals("sample.Dog", resolvedType);
        assertTrue(resolver.isProjectType(resolvedType));
        assertTrue(resolver.isAssignableTo(resolvedType, "sample.Animal"));
        assertFalse(resolver.isAssignableTo(resolvedType, "sample.Cat"));
    }

    @Test
    public void acceptsExactType() {
        JavaProjectClassIndex index = createIndex();

        assertTrue(index.isAssignableTo(
                "sample.Animal", "sample.Animal"));
    }

    private static JavaProjectClassIndex createIndex() {
        JavaProjectClassIndex index = new JavaProjectClassIndex();

        index.addParsedSource(
                "package sample; public class Animal {}", "Animal.java", "Animal.java");
        index.addParsedSource(
                "package sample; public class Dog extends Animal {}", "Dog.java", "Dog.java");
        index.addParsedSource(
                "package sample; public class Puppy extends Dog {}", "Puppy.java", "Puppy.java");
        index.addParsedSource(
                "package sample; public interface LivingThing {}", "LivingThing.java",
                "LivingThing.java");
        index.addParsedSource(
                "package sample; public interface Pet extends LivingThing {}", "Pet.java",
                "Pet.java");
        index.addParsedSource(
                "package sample; public class Cat implements Pet {}", "Cat.java", "Cat.java");

        index.addDeclaredRelationships(
                "package sample; public class Animal {}", "Animal.java");
        index.addDeclaredRelationships(
                "package sample; public class Dog extends Animal {}", "Dog.java");
        index.addDeclaredRelationships(
                "package sample; public class Puppy extends Dog {}", "Puppy.java");
        index.addDeclaredRelationships(
                "package sample; public interface LivingThing {}", "LivingThing.java");
        index.addDeclaredRelationships(
                "package sample; public interface Pet extends LivingThing {}", "Pet.java");
        index.addDeclaredRelationships(
                "package sample; public class Cat implements Pet {}", "Cat.java");

        return index;
    }
}
