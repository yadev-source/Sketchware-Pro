package mod.jbk.util;

import android.content.Context;
import android.view.ViewGroup;

import androidx.annotation.Nullable;

import a.a.a.FB;
import a.a.a.Rs;
import a.a.a.Ts;
import a.a.a.kq;
import mod.hey.studios.moreblock.ReturnMoreblockManager;

public class BlockUtil {
    public static void loadMoreblockPreview(ViewGroup blockArea, String spec) {
        var moreblock = new Rs(blockArea.getContext(), 0, ReturnMoreblockManager.getMbName(spec), ReturnMoreblockManager.getMoreblockType(spec), "definedFunc");
        blockArea.addView(moreblock);

        loadPreviewBlockVariables(blockArea, moreblock, spec);
        moreblock.k();
    }

    /**
     * Loads the Variable Blocks of a Block that's for preview only.
     */
    public static void loadPreviewBlockVariables(ViewGroup blockArea, Rs previewBlock, String spec) {
        int id = 0;
        for (var specPart : FB.c(spec)) {
            if (specPart.charAt(0) != '%') {
                continue;
            }

            var variable = getVariableBlock(blockArea.getContext(), id + 1, specPart, "getVar");
            if (variable != null) {
                blockArea.addView(variable);
                previewBlock.a((Ts) previewBlock.V.get(id), variable);
                id++;
            }
        }
    }

    /**
     * @param opCode Block op code like <code>"getArg"</code> (used in Events' heading/start Block)
     *               or <code>"getVar"</code> (type of Blocks in the Palette)
     * @return The Variable Block that's part of for example a MoreBlock or an Event,
     * or <code>null</code> if its spec wasn't recognized.
     */
    @Nullable
    public static Rs getVariableBlock(Context context, int id, String spec, String opCode) {
        if (spec == null || spec.length() < 3 || spec.charAt(0) != '%') {
            return null;
        }
        var type = spec.charAt(1);
        return switch (type) {
            case 'b', 'd', 's' ->
                    new Rs(context, id, spec.substring(3), Character.toString(type), opCode);
            case 'm' -> {
                if (spec.charAt(2) != '.' || spec.length() == 3) yield null;
                String menuType = spec.substring(3);

                String projectType = getQualifiedMenuType(menuType);
                if (projectType != null) {
                    if (projectType.equals(menuType) || isEncodedQualifiedMenuType(menuType)) {
                        // Java Manager method sockets carry only the FQN:
                        // "%m.sample.Animal".
                        String simpleName =
                                projectType.substring(projectType.lastIndexOf('.') + 1);
                        yield new Rs(context, id, simpleName, "v", encodeQualifiedMenuType(projectType), opCode);
                    }

                    // More Block declarations append the parameter name:
                    // "%m.sample.Animal.animal". Split only the final segment.
                    String variableName = menuType.substring(menuType.lastIndexOf('.') + 1);
                    yield new Rs(context, id, variableName, "v", encodeQualifiedMenuType(projectType), opCode);
                }

                String specLast = spec.substring(spec.lastIndexOf(".") + 1);
                String specFirst = spec.substring(spec.indexOf(".") + 1, spec.lastIndexOf("."));
                yield new Rs(context, id, specLast, kq.a(specFirst), kq.b(specFirst), opCode);
            }
            default -> null;
        };
    }

    /**
     * Encodes a project FQN for a native %m socket. Ts truncates menu names at
     * the first dot, so "com.example.Animal" otherwise arrives as only "com".
     * Tilde is not valid in Java identifiers and survives the menu parser.
     */
    public static String encodeQualifiedMenuType(String fullName) {
        return isQualifiedTypeName(fullName) ? fullName.replace('.', '~') : null;
    }

    public static boolean isEncodedQualifiedMenuType(String menuType) {
        return menuType != null && menuType.indexOf('~') > 0
                && isQualifiedTypeName(menuType.replace('~', '.'));
    }

    public static String decodeQualifiedMenuType(String menuType) {
        return isEncodedQualifiedMenuType(menuType)
                ? menuType.replace('~', '.') : null;
    }

    public static String getQualifiedMenuType(String menuType) {
        if (menuType == null) return null;
        if (isQualifiedTypeName(menuType)) return menuType;

        String decoded = decodeQualifiedMenuType(menuType);
        if (decoded != null) return decoded;

        int lastSeparator = menuType.lastIndexOf('.');
        if (lastSeparator <= 0 || lastSeparator == menuType.length() - 1) return null;

        String candidate = menuType.substring(0, lastSeparator);
        return isQualifiedTypeName(candidate) ? candidate : null;
    }

    public static boolean isQualifiedTypeName(String value) {
        if (value == null || value.isEmpty()) return false;

        int segmentStart = 0;
        boolean hasPackageSeparator = false;
        for (int i = 0; i <= value.length(); i++) {
            if (i != value.length() && value.charAt(i) != '.') continue;
            if (i == segmentStart
                    || !Character.isJavaIdentifierStart(value.charAt(segmentStart))) {
                return false;
            }
            for (int j = segmentStart + 1; j < i; j++) {
                if (!Character.isJavaIdentifierPart(value.charAt(j))) return false;
            }
            if (i < value.length()) {
                hasPackageSeparator = true;
                segmentStart = i + 1;
            }
        }
        return hasPackageSeparator;
    }

}
