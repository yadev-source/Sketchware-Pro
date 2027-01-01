package mod.yadev.javamanager.generator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import mod.yadev.javamanager.resolver.JavaProjectClassIndex;
import mod.yadev.javamanager.types.JavaTypeInfo;
import mod.yadev.javamanager.types.JavaTypeRegistry;

/**
 * Generates native-style operations for fields declared as List<T> or
 * ArrayList<T>. The receiver and element use separate typed menu sockets.
 */
public final class JavaGenericListBlockGenerator {

    private static final String COLOR = "#7B1FA2";

    private JavaGenericListBlockGenerator() {}

    public static List<HashMap<String, Object>> generate(
            String listName,
            String declaredType,
            String elementType,
            JavaProjectClassIndex projectIndex) {
        ArrayList<HashMap<String, Object>> result = new ArrayList<>();
        if (empty(listName) || empty(declaredType) || empty(elementType)) return result;

        JavaTypeInfo element = JavaTypeRegistry.forParameterType(elementType);
        if (element == null) {
            element = JavaTypeRegistry.forProjectParameterType(elementType, projectIndex);
        }
        if (element == null) return result;

        String elementSocket = element.getParameterPlaceholder();
        if (projectIndex != null && projectIndex.containsFullName(elementType)) {
            elementSocket = "%m." + nativeMenuType(elementType, projectIndex);
        }
        if (elementSocket == null) return result;

        // Each custom list owns a palette section. Its receiver is therefore
        // fixed to the declared field instead of using the generic %m.list menu.
        String prefix = "yadev_java_list_" + safe(listName) + "_";
        add(result, prefix + "contains", "b",
                elementSocket + " in " + listName + " contains",
                listName + ".contains(%1$s)", "", listName, declaredType, elementType);
        add(result, prefix + "index_of", "d",
                "index " + elementSocket + " in " + listName,
                listName + ".indexOf(%1$s)", "", listName, declaredType, elementType);
        add(result, prefix + "get", "v",
                "get at %d of " + listName,
                listName + ".get(%1$s)", elementType, listName, declaredType, elementType);
        add(result, prefix + "add", " ",
                "add " + elementSocket + " to " + listName,
                listName + ".add(%1$s);", "", listName, declaredType, elementType);
        add(result, prefix + "insert", " ",
                "insert " + elementSocket + " at %d to " + listName,
                listName + ".add(%2$s, %1$s);", "", listName, declaredType, elementType);
        add(result, prefix + "set", " ",
                "set %d of " + listName + " to " + elementSocket,
                listName + ".set(%1$s, %2$s);", "", listName, declaredType, elementType);
        add(result, prefix + "remove", " ",
                "remove at %d of " + listName,
                listName + ".remove(%1$s);", "", listName, declaredType, elementType);
        add(result, prefix + "size", "d",
                "size of " + listName,
                listName + ".size()", "", listName, declaredType, elementType);
        add(result, prefix + "clear", " ",
                "clear " + listName,
                listName + ".clear();", "", listName, declaredType, elementType);
        return result;
    }

    private static void add(
            ArrayList<HashMap<String, Object>> target,
            String name, String type, String spec, String code,
            String typeName, String listName, String declaredType, String elementType) {
        HashMap<String, Object> block = new HashMap<>();
        block.put("name", name);
        block.put("type", type);
        block.put("typeName", typeName);
        block.put("spec", spec);
        block.put("code", code);
        block.put("color", COLOR);
        block.put("palette", "-1");
        block.put("javaGenericList", true);
        block.put("javaListVariable", listName);
        block.put("javaListType", declaredType);
        block.put("javaListElementType", elementType);
        target.add(block);
    }

    private static String nativeMenuType(
            String fullName, JavaProjectClassIndex index) {
        int dot = fullName.lastIndexOf('.');
        String simple = dot >= 0 ? fullName.substring(dot + 1) : fullName;
        return index.findAllBySimpleName(simple).size() == 1
                ? simple : fullName.replace('.', '~');
    }

    private static String safe(String value) {
        return value.replaceAll("[^A-Za-z0-9_]", "_");
    }

    private static boolean empty(String value) {
        return value == null || value.trim().isEmpty();
    }
}
