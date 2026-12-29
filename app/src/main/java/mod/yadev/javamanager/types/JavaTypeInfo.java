package mod.yadev.javamanager.types;

/**
 * Immutable description of a Java type as represented by a Sketchware block.
 */
public final class JavaTypeInfo {

    private final String javaType;
    private final String blockType;
    private final String typeName;
    private final String parameterPlaceholder;
    private final String argumentCast;
    private final boolean contextType;

    JavaTypeInfo(
            String javaType,
            String blockType,
            String typeName,
            String parameterPlaceholder,
            String argumentCast,
            boolean contextType) {
        this.javaType = javaType;
        this.blockType = blockType;
        this.typeName = typeName;
        this.parameterPlaceholder = parameterPlaceholder;
        this.argumentCast = argumentCast;
        this.contextType = contextType;
    }

    public String getJavaType() {
        return javaType;
    }

    /** Sketchware block socket type (s, b, d, a, l, v, or statement space). */
    public String getBlockType() {
        return blockType;
    }

    /** Custom type label passed to the Logic Editor, or empty for built-in types. */
    public String getTypeName() {
        return typeName;
    }

    /** Parameter socket placeholder, or null when this type is not a supported parameter. */
    public String getParameterPlaceholder() {
        return parameterPlaceholder;
    }

    public boolean isContextType() {
        return contextType;
    }

    /**
     * Formats a Sketchware positional argument token for this Java parameter.
     * The index is the original Java parameter position, not the visible socket index.
     */
    public String formatArgument(int index) {
        String value = "%" + index + "$s";
        return argumentCast.isEmpty() ? value : argumentCast + value;
    }
}
