package mod.yadev.javamanager.resolver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Project-scoped cache and lookup service for generated Java block definitions.
 *
 * The resolver does not scan files or parse Java source. Callers provide a
 * project fingerprint and a factory that creates definitions when the cache
 * is stale.
 */
public final class JavaBlockDefinitionResolver {

    private static final Map<String, CacheEntry> CACHE = new HashMap<>();

    private JavaBlockDefinitionResolver() {}

    /** Creates or returns the cached definitions for a project. */
    public static synchronized ArrayList<HashMap<String, Object>> resolve(
            String projectId,
            long sourceSignature,
            DefinitionFactory factory) {
        if (isEmpty(projectId) || factory == null) return new ArrayList<>();

        CacheEntry cached = CACHE.get(projectId);
        if (cached != null && cached.sourceSignature == sourceSignature) {
            return copyDefinitions(cached.definitions);
        }

        ArrayList<HashMap<String, Object>> generated = factory.create();
        if (generated == null) generated = new ArrayList<>();

        ArrayList<HashMap<String, Object>> snapshot = copyDefinitions(generated);
        CACHE.put(projectId, new CacheEntry(sourceSignature, snapshot));
        return copyDefinitions(snapshot);
    }

    /** Finds one definition by its exact generated block ID. */
    public static HashMap<String, Object> find(
            ArrayList<HashMap<String, Object>> definitions,
            String blockName) {
        if (definitions == null || isEmpty(blockName)) return null;

        for (HashMap<String, Object> definition : definitions) {
            if (definition == null) continue;
            Object name = definition.get("name");
            if (blockName.equals(name)) return new HashMap<>(definition);
        }
        return null;
    }

    /** Invalidates one project's generated definitions. */
    public static synchronized void invalidate(String projectId) {
        if (!isEmpty(projectId)) CACHE.remove(projectId);
    }

    /** Invalidates all project definitions, for example after a global refresh. */
    public static synchronized void invalidateAll() {
        CACHE.clear();
    }

    private static ArrayList<HashMap<String, Object>> copyDefinitions(
            ArrayList<HashMap<String, Object>> source) {
        ArrayList<HashMap<String, Object>> copy = new ArrayList<>();
        if (source == null) return copy;
        for (HashMap<String, Object> definition : source) {
            if (definition != null) copy.add(new HashMap<>(definition));
        }
        return copy;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }

    /** Factory invoked only when the cached source fingerprint has changed. */
    public interface DefinitionFactory {
        ArrayList<HashMap<String, Object>> create();
    }

    private static final class CacheEntry {
        final long sourceSignature;
        final ArrayList<HashMap<String, Object>> definitions;

        CacheEntry(long sourceSignature, ArrayList<HashMap<String, Object>> definitions) {
            this.sourceSignature = sourceSignature;
            this.definitions = definitions;
        }
    }
}
