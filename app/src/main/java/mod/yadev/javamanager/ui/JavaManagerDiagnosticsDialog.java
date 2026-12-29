package mod.yadev.javamanager.ui;

import android.app.Activity;
import android.graphics.Color;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;

import mod.yadev.JavaManagerBlocks;
import mod.yadev.javamanager.diagnostics.JavaMethodDiagnostic;
import pro.sketchware.R;
import pro.sketchware.utility.ThemeUtils;

/**
 * Diagnostic panel for Java Manager block generation.
 *
 * The panel is intentionally built programmatically so it does not add
 * resource or view-binding dependencies to the existing project.
 */
public final class JavaManagerDiagnosticsDialog {

    private JavaManagerDiagnosticsDialog() {}

    public static void show(Activity activity, String projectId) {
        if (activity == null || activity.isFinishing()) return;

        int primaryTextColor = ThemeUtils.getColor(activity, R.attr.colorOnSurface);
        int secondaryTextColor = primaryTextColor;
        int generatedCount = JavaManagerBlocks.getGeneratedBlockCount(projectId);
        ArrayList<JavaMethodDiagnostic> diagnostics =
                JavaManagerBlocks.getDiagnostics(projectId);

        int errors = 0;
        int warnings = 0;
        int unsupportedTypes = 0;
        for (JavaMethodDiagnostic diagnostic : diagnostics) {
            if (diagnostic.getSeverity() == JavaMethodDiagnostic.Severity.ERROR) {
                errors++;
            } else if (diagnostic.getSeverity()
                    == JavaMethodDiagnostic.Severity.WARNING) {
                warnings++;
            }
            if ("UNSUPPORTED_PARAMETER_TYPE".equals(diagnostic.getCode())
                    || "PROJECT_CLASS_PARAMETER_UNSUPPORTED".equals(diagnostic.getCode())) {
                unsupportedTypes++;
            }
        }

        java.util.Map<String, java.util.List<String>> dependencies =
                JavaManagerBlocks.getProjectDependencies(projectId);
        int dependencyCount = 0;
        for (java.util.List<String> targets : dependencies.values()) {
            dependencyCount += targets.size();
        }

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 20), dp(activity, 8),
                dp(activity, 20), dp(activity, 8));

        TextView summary = text(activity,
                "Generated blocks: " + generatedCount
                        + "\nFailed / flagged: " + diagnostics.size()
                        + "  •  Errors: " + errors
                        + "  •  Warnings: " + warnings
                        + "\nUnsupported parameter types: " + unsupportedTypes
                        + "\nProject class dependencies: " + dependencyCount,
                15, primaryTextColor);
        summary.setPadding(0, dp(activity, 8), 0, dp(activity, 14));
        content.addView(summary, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scrollView = new ScrollView(activity);
        LinearLayout entries = new LinearLayout(activity);
        entries.setOrientation(LinearLayout.VERTICAL);

        if (diagnostics.isEmpty()) {
            TextView empty = text(activity,
                    "No diagnostics. All detected methods passed validation.",
                    14, Color.rgb(46, 125, 50));
            empty.setPadding(0, dp(activity, 12), 0, dp(activity, 12));
            entries.addView(empty);
        } else {
            for (JavaMethodDiagnostic diagnostic : diagnostics) {
                entries.addView(createDiagnosticView(activity, diagnostic,
                    primaryTextColor, secondaryTextColor));
            }
        }

        scrollView.addView(entries);
        content.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 360)));

        new MaterialAlertDialogBuilder(activity)
                .setTitle("Java Manager Diagnostics")
                .setView(content)
                .setPositiveButton("Refresh", (dialog, which) -> {
                    JavaManagerBlocks.invalidateProjectCache(projectId);
                    show(activity, projectId);
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private static LinearLayout createDiagnosticView(
            Activity activity,
            JavaMethodDiagnostic diagnostic,
            int primaryTextColor,
            int secondaryTextColor) {
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(0, dp(activity, 10), 0, dp(activity, 12));

        int severityColor;
        switch (diagnostic.getSeverity()) {
            case ERROR:
                severityColor = Color.rgb(198, 40, 40);
                break;
            case INFO:
                severityColor = Color.rgb(21, 101, 192);
                break;
            case WARNING:
            default:
                severityColor = Color.rgb(239, 108, 0);
                break;
        }

        String target = diagnostic.getClassName();
        if (!diagnostic.getMethodName().isEmpty()) {
            target += (target.isEmpty() ? "" : ".") + diagnostic.getMethodName();
        }
        if (target.isEmpty()) target = "Source-level diagnostic";

        item.addView(text(activity,
                diagnostic.getSeverity() + "  •  " + diagnostic.getCode(),
                13, severityColor));
        item.addView(text(activity, target, 15, primaryTextColor));

        if (!diagnostic.getSourceFile().isEmpty()) {
            item.addView(text(activity,
                    new File(diagnostic.getSourceFile()).getPath(),
                    12, secondaryTextColor));
        }

        item.addView(text(activity, diagnostic.getMessage(), 13, secondaryTextColor));

        ViewGroup.LayoutParams dividerParams = new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1));
        android.view.View divider = new android.view.View(activity);
        divider.setBackgroundColor(Color.LTGRAY);
        item.addView(divider, dividerParams);
        return item;
    }

    private static TextView text(
            Activity activity, String value, float sizeSp, int color) {
        TextView view = new TextView(activity);
        view.setText(value == null ? "" : value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setLineSpacing(dp(activity, 2), 1f);
        return view;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value
                * activity.getResources().getDisplayMetrics().density);
    }
}
