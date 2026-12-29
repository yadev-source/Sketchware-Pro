package mod.hey.studios.activity.managers.java;

import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.PopupMenu;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.Gson;

import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.pranav.filepicker.FilePickerCallback;
import dev.pranav.filepicker.FilePickerDialogFragment;
import dev.pranav.filepicker.FilePickerOptions;
import mod.hey.studios.code.SrcCodeEditor;
import mod.hey.studios.util.Helper;
import mod.yadev.SrcMainJava;
import mod.yadev.javamanager.ui.JavaManagerDiagnosticsDialog;
import pro.sketchware.R;
import pro.sketchware.databinding.DialogCreateNewFileLayoutBinding;
import pro.sketchware.databinding.DialogInputLayoutBinding;
import pro.sketchware.databinding.ManageFileBinding;
import pro.sketchware.databinding.ManageJavaItemHsBinding;
import pro.sketchware.utility.FilePathUtil;
import pro.sketchware.utility.FileResConfig;
import pro.sketchware.utility.FileUtil;
import pro.sketchware.utility.SketchwareUtil;

public class ManageJavaActivity extends BaseAppCompatActivity {

    private static final Pattern PACKAGE_DECL_PATTERN =
            Pattern.compile("(?m)^[ \\t]*package[ \\t]+([\\w.]+)[ \\t]*;?");

    private static final Pattern IDENTIFIER_PATTERN =
            Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");

    private static final Set<String> RESERVED_WORDS = new HashSet<>(Arrays.asList(
            "_", "abstract", "as", "assert", "boolean", "break", "byte", "case", "catch",
            "char", "class", "const", "continue", "default", "do", "double", "else", "enum",
            "exports", "extends", "false", "final", "finally", "float", "for", "fun", "goto",
            "if", "implements", "import", "in", "instanceof", "int", "interface", "is", "long",
            "module", "native", "new", "null", "object", "package", "private", "protected",
            "public", "requires", "return", "short", "static", "strictfp", "super", "switch",
            "synchronized", "this", "throw", "throws", "transient", "true", "try", "typealias",
            "typeof", "val", "var", "void", "volatile", "when", "while"
    ));

    private final ArrayList<String> currentTree = new ArrayList<>();
    ManageFileBinding binding;
    private String current_path;
    private FilePathUtil fpu;
    private FileResConfig frc;
    private String sc_id;
    private FilesAdapter filesAdapter;
    private boolean showSrcMain = false;
    private boolean firstResume = true;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        enableEdgeToEdgeNoContrast();
        super.onCreate(savedInstanceState);
        binding = ManageFileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sc_id = getIntent().getStringExtra("sc_id");
        if (sc_id == null || sc_id.isEmpty()) {
            SketchwareUtil.toastError("Invalid project");
            finish();
            return;
        }
        Helper.fixFileprovider();

        frc = new FileResConfig(sc_id);
        fpu = new FilePathUtil();

        if (savedInstanceState != null) {
            showSrcMain = savedInstanceState.getBoolean("showSrcMain", false);
            current_path = savedInstanceState.getString("current_path");
        }
        if (current_path == null) {
            current_path = getJavaRoot();
        }

        setupUI();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                String root = getJavaRoot();
                if (current_path == null || current_path.equals(root)) {
                    finish();
                } else {
                    int index = current_path.lastIndexOf('/');
                    String parent = index > 0 ? current_path.substring(0, index) : root;
                    if (parent.length() < root.length() || !parent.startsWith(root)) {
                        parent = root;
                    }
                    current_path = parent;
                    refresh();
                }
            }
        });

        refresh();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding == null || sc_id == null || sc_id.isEmpty()) return;
        if (firstResume) {
            firstResume = false;
            return;
        }
        frc = new FileResConfig(sc_id);
        refresh();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("showSrcMain", showSrcMain);
        outState.putString("current_path", current_path);
    }

    private void setupUI() {
        binding.topAppBar.setNavigationOnClickListener(Helper.getBackPressedClickListener(this));
        binding.topAppBar.setTitle(R.string.text_title_menu_java);

        binding.topAppBar.getMenu().clear();
        binding.topAppBar.getMenu()
                .add(Menu.NONE, 1001, Menu.NONE, showSrcMain ? "Default" : "SrcMain")
                .setIcon(R.drawable.ic_mtrl_folder)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        binding.topAppBar.getMenu()
                .add(Menu.NONE, 1002, Menu.NONE, "Diagnostics")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);

        binding.topAppBar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1001) {
                showSrcMain = !showSrcMain;
                item.setTitle(showSrcMain ? "Default" : "SrcMain");
                current_path = getJavaRoot();
                refresh();
                return true;
            } else if (item.getItemId() == 1002) {
                JavaManagerDiagnosticsDialog.show(this, sc_id);
                return true;
            }
            return false;
        });

        binding.showOptionsButton.setOnClickListener(view -> hideShowOptionsButton(false));
        binding.closeButton.setOnClickListener(view -> hideShowOptionsButton(true));
        binding.createNewButton.setOnClickListener(v -> {
            showCreateDialog();
            hideShowOptionsButton(true);
        });
        binding.importNewButton.setOnClickListener(v -> {
            showImportDialog();
            hideShowOptionsButton(true);
        });

        updateSubtitle();
    }

    private void updateSubtitle() {
        String pkgName = getCurrentPkgName();
        String subtitle;
        if (showSrcMain) {
            subtitle = pkgName.isEmpty()
                    ? "src_main/java"
                    : "src_main/java/" + pkgName.replace('.', '/');
        } else {
            subtitle = pkgName.isEmpty() ? "Default" : pkgName;
        }
        binding.topAppBar.setSubtitle(subtitle);
    }

    private void hideShowOptionsButton(boolean isHide) {
        if (isHide) {
            binding.optionsLayout.setClickable(false);
            binding.optionsLayout.animate()
                    .translationY(300)
                    .alpha(0)
                    .setInterpolator(new OvershootInterpolator())
                    .withEndAction(() -> binding.optionsLayout.setVisibility(View.GONE));
            binding.showOptionsButton.setVisibility(View.VISIBLE);
            binding.showOptionsButton.setClickable(true);
            binding.showOptionsButton.animate()
                    .translationY(0)
                    .alpha(1)
                    .setInterpolator(new OvershootInterpolator());
        } else {
            binding.optionsLayout.setVisibility(View.VISIBLE);
            binding.optionsLayout.setClickable(true);
            binding.optionsLayout.animate()
                    .translationY(0)
                    .alpha(1)
                    .setInterpolator(new OvershootInterpolator());
            binding.showOptionsButton.setClickable(false);
            binding.showOptionsButton.animate()
                    .translationY(300)
                    .alpha(0)
                    .setInterpolator(new OvershootInterpolator())
                    .withEndAction(() -> binding.showOptionsButton.setVisibility(View.GONE));
        }
    }

    // ─────────────────────────── Path and package helpers ───────────────────────────

    private String normalizePath(String path) {
        if (path == null) return "";
        String normalized = path.replace('\\', '/');
        while (normalized.length() > 1 && normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private String getJavaRoot() {
        String root = showSrcMain
                ? SrcMainJava.getInjectJavaDir(sc_id).getAbsolutePath()
                : fpu.getPathJava(sc_id);
        return normalizePath(root);
    }

    private String getProjectPackageName() {
        String pkgName = getIntent().getStringExtra("pkgName");
        return pkgName == null ? "" : pkgName.trim();
    }

    private String expectedPackageForDirectory(String dirPath) {
        String root = getJavaRoot();
        String dir = normalizePath(dirPath);
        String relative;

        if (dir.equals(root)) {
            relative = "";
        } else if (dir.startsWith(root + "/")) {
            relative = dir.substring(root.length() + 1);
        } else {
            return showSrcMain ? "" : getProjectPackageName();
        }

        String folderPackage = relative.isEmpty() ? "" : relative.replace('/', '.');
        if (showSrcMain) return folderPackage;

        String pkgName = getProjectPackageName();
        if (folderPackage.isEmpty()) return pkgName;
        return pkgName.isEmpty() ? folderPackage : pkgName + "." + folderPackage;
    }

    private String expectedPackageForFile(File file) {
        File parent = file.getParentFile();
        if (parent == null) return showSrcMain ? "" : getProjectPackageName();
        return expectedPackageForDirectory(parent.getAbsolutePath());
    }

    private String getCurrentPkgName() {
        return expectedPackageForDirectory(current_path);
    }

    // Yadev root only allows folders, files must live inside a folder.
    private boolean isYadevFolderOnly() {
        return showSrcMain && normalizePath(current_path).equals(getJavaRoot());
    }

    private boolean isValidName(String name) {
        return name != null
                && IDENTIFIER_PATTERN.matcher(name).matches()
                && !RESERVED_WORDS.contains(name);
    }

    private boolean isValidPackage(String packageName) {
        if (packageName == null) return false;
        if (packageName.isEmpty()) return true;
        String[] parts = packageName.split("\\.", -1);
        for (String part : parts) {
            if (!isValidName(part)) return false;
        }
        return true;
    }

    private boolean isSourceFileName(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".java") || lower.endsWith(".kt");
    }

    private String getExtension(String fileName) {
        int index = fileName.lastIndexOf('.');
        return index > 0 ? fileName.substring(index) : "";
    }

    private String stripExtension(String fileName) {
        int index = fileName.lastIndexOf('.');
        return index > 0 ? fileName.substring(0, index) : fileName;
    }

    private boolean writeTextFile(File file, String content) {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return false;
        }
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(content.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            file.delete();
            return false;
        }
    }

    private String updatePackageDeclaration(String fileContent, String packageName, boolean isJava) {
        String content = fileContent == null ? "" : fileContent;
        String pkg = packageName == null ? "" : packageName;
        Matcher matcher = PACKAGE_DECL_PATTERN.matcher(content);

        if (matcher.find()) {
            String header = pkg.isEmpty()
                    ? ""
                    : "package " + pkg + (isJava ? ";" : "") + "\n";
            return matcher.replaceFirst(Matcher.quoteReplacement(header));
        }
        if (pkg.isEmpty()) return content;
        return "package " + pkg + (isJava ? ";" : "") + "\n\n" + content;
    }

    private void collectSourceFiles(File file, ArrayList<File> result) {
        if (file == null || Files.isSymbolicLink(file.toPath())) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    collectSourceFiles(child, result);
                }
            }
        } else if (isSourceFileName(file.getName())) {
            result.add(file);
        }
    }

    private String getFullNameForFile(File file) {
        if (file == null) return "";
        String baseName = stripExtension(file.getName());
        if (file.isDirectory()) return baseName;

        String content = FileUtil.readFile(file.getAbsolutePath());
        if (content != null) {
            Matcher matcher = PACKAGE_DECL_PATTERN.matcher(content);
            if (matcher.find()) {
                String pkg = matcher.group(1);
                if (pkg != null && isValidPackage(pkg)) {
                    return pkg.isEmpty() ? baseName : pkg + "." + baseName;
                }
            }
        }

        String pkg = expectedPackageForFile(file);
        return pkg.isEmpty() ? baseName : pkg + "." + baseName;
    }

    private void saveManifestLists() {
        FileUtil.writeFile(fpu.getManifestJava(sc_id),
                new Gson().toJson(frc.listJavaManifest));
        FileUtil.writeFile(fpu.getManifestService(sc_id),
                new Gson().toJson(frc.listServiceManifest));
    }

    private boolean updateManifestName(String oldFullName, String newFullName) {
        if (oldFullName == null || newFullName == null || oldFullName.equals(newFullName)) {
            return false;
        }
        boolean changed = false;
        while (frc.getJavaManifestList().remove(oldFullName)) {
            changed = true;
            if (!frc.getJavaManifestList().contains(newFullName)) {
                frc.getJavaManifestList().add(newFullName);
            }
        }
        while (frc.getServiceManifestList().remove(oldFullName)) {
            changed = true;
            if (!frc.getServiceManifestList().contains(newFullName)) {
                frc.getServiceManifestList().add(newFullName);
            }
        }
        return changed;
    }

    private boolean removeManifestName(String fullName) {
        if (fullName == null) return false;
        boolean changed = false;
        while (frc.getJavaManifestList().remove(fullName)) changed = true;
        while (frc.getServiceManifestList().remove(fullName)) changed = true;
        return changed;
    }

    // ─────────────────────────── Create ───────────────────────────

    private void showCreateDialog() {
        DialogCreateNewFileLayoutBinding dialogBinding =
                DialogCreateNewFileLayoutBinding.inflate(getLayoutInflater());
        var inputText = dialogBinding.inputText;

        boolean folderOnly = isYadevFolderOnly();
        int fileChipVisibility = folderOnly ? View.GONE : View.VISIBLE;

        dialogBinding.chipFolder.setVisibility(View.VISIBLE);
        dialogBinding.chipJavaClass.setVisibility(fileChipVisibility);
        dialogBinding.chipJavaActivity.setVisibility(fileChipVisibility);
        dialogBinding.chipKotlinClass.setVisibility(fileChipVisibility);
        dialogBinding.chipKotlinActivity.setVisibility(fileChipVisibility);

        final int[] selectedChipId = new int[]{-1};
        dialogBinding.chipGroupTypes.setOnCheckedChangeListener((group, checkedId) ->
                selectedChipId[0] = checkedId);

        if (folderOnly) {
            dialogBinding.chipGroupTypes.check(R.id.chip_folder);
            selectedChipId[0] = R.id.chip_folder;
        }

        var dialog = new MaterialAlertDialogBuilder(this)
                .setView(dialogBinding.getRoot())
                .setTitle(R.string.assets_manager_add_new)
                .setMessage(folderOnly
                        ? "Create a package folder first. Files can only be created inside a folder."
                        : "File extension will be added automatically based on the file type you select")
                .setNegativeButton("Cancel", (d, i) -> d.dismiss())
                .setPositiveButton("Create", null)
                .create();

        dialog.setOnShowListener(dialogInterface -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
            inputText.requestFocus();

            Button positiveButton = ((androidx.appcompat.app.AlertDialog) dialogInterface)
                    .getButton(DialogInterface.BUTTON_POSITIVE);

            positiveButton.setOnClickListener(view -> {
                String name = Helper.getText(inputText);
                if (name == null) name = "";
                name = name.trim();

                if (!isValidName(name)) {
                    SketchwareUtil.toastError("Invalid name");
                    return;
                }

                int checkedChipId = selectedChipId[0];
                if (checkedChipId == -1) {
                    checkedChipId = dialogBinding.chipGroupTypes.getCheckedChipId();
                }

                if (checkedChipId == R.id.chip_folder) {
                    if (showSrcMain) {
                        SrcMainJava.ensureProjectInjectJavaDir(sc_id);
                    }
                    File target = new File(current_path, name);
                    if (target.exists()) {
                        SketchwareUtil.toastError("Folder already exists");
                        return;
                    }
                    if (!target.mkdirs() && !target.isDirectory()) {
                        SketchwareUtil.toastError("Failed to create folder");
                        return;
                    }
                    refresh();
                    SketchwareUtil.toast("Folder was created successfully");
                    dialog.dismiss();
                    return;
                }

                if (folderOnly) {
                    SketchwareUtil.toastError(
                            "Create a folder first. Files can only be created inside a folder.");
                    return;
                }

                String format;
                boolean isActivity;
                if (checkedChipId == R.id.chip_java_class) {
                    format = "java";
                    isActivity = false;
                } else if (checkedChipId == R.id.chip_java_activity) {
                    format = "java";
                    isActivity = true;
                } else if (checkedChipId == R.id.chip_kotlin_class) {
                    format = "kt";
                    isActivity = false;
                } else if (checkedChipId == R.id.chip_kotlin_activity) {
                    format = "kt";
                    isActivity = true;
                } else {
                    SketchwareUtil.toast("Select a file type");
                    return;
                }

                String packageName = getCurrentPkgName();
                if (!isValidPackage(packageName)) {
                    SketchwareUtil.toastError("Invalid package folder");
                    return;
                }

                String ext = format.equals("kt") ? ".kt" : ".java";
                File target = new File(current_path, name + ext);
                if (target.exists()) {
                    SketchwareUtil.toastError("File already exists");
                    return;
                }

                String content;
                if (format.equals("kt")) {
                    content = isActivity
                            ? SrcMainJava.kotlinActivityTemplate(packageName, name)
                            : SrcMainJava.kotlinClassTemplate(packageName, name);
                } else {
                    content = isActivity
                            ? SrcMainJava.javaActivityTemplate(packageName, name)
                            : SrcMainJava.javaClassTemplate(packageName, name);
                }

                if (showSrcMain) {
                    SrcMainJava.ensureProjectInjectJavaDir(sc_id);
                }
                if (!writeTextFile(target, content)) {
                    SketchwareUtil.toastError("Failed to create file");
                    return;
                }

                boolean addedToManifest = false;
                if (isActivity && !packageName.isEmpty()) {
                    String fullName = packageName + "." + name;
                    if (!frc.getServiceManifestList().contains(fullName)
                            && !frc.getJavaManifestList().contains(fullName)) {
                        frc.getJavaManifestList().add(fullName);
                        saveManifestLists();
                        addedToManifest = true;
                    }
                }

                refresh();
                if (addedToManifest) {
                    SketchwareUtil.toast("File created and added to AndroidManifest");
                } else if (isActivity && packageName.isEmpty()) {
                    SketchwareUtil.toast("File created. Move it into a package before adding it to AndroidManifest");
                } else {
                    SketchwareUtil.toast("File was created successfully");
                }
                dialog.dismiss();
            });
        });

        dialog.show();
    }

    // ─────────────────────────── Import ───────────────────────────

    private void showImportDialog() {
        if (isYadevFolderOnly()) {
            SketchwareUtil.toastError(
                    "Create a folder first. Files can only be created inside a folder.");
            return;
        }

        FilePickerOptions options = new FilePickerOptions();
        options.setMultipleSelection(true);
        options.setExtensions(new String[]{"java", "kt"});
        options.setTitle("Select Java/Kotlin file(s)");

        FilePickerCallback callback = new FilePickerCallback() {
            @Override
            public void onFilesSelected(@NotNull List<? extends File> files) {
                final String targetDir = current_path;
                final String targetPackage = getCurrentPkgName();
                final boolean targetSrcMain = showSrcMain;

                if (!isValidPackage(targetPackage)) {
                    SketchwareUtil.toastError("Invalid package folder");
                    return;
                }
                if (targetSrcMain) {
                    SrcMainJava.ensureProjectInjectJavaDir(sc_id);
                }

                ExecutorService executor = Executors.newSingleThreadExecutor();
                executor.execute(() -> {
                    int[] counts = new int[3];
                    try {
                        for (File file : files) {
                            try {
                                String fileName = file.getName();
                                if (!isSourceFileName(fileName)
                                        || !isValidName(stripExtension(fileName))) {
                                    counts[2]++;
                                    continue;
                                }

                                File target = new File(targetDir, fileName);
                                if (target.exists()) {
                                    counts[1]++;
                                    continue;
                                }

                                String content = FileUtil.readFile(file.getAbsolutePath());
                                if (content == null) {
                                    counts[2]++;
                                    continue;
                                }
                                if (content.startsWith("\uFEFF")) {
                                    content = content.substring(1);
                                }

                                boolean isJava = fileName.toLowerCase(Locale.ROOT)
                                        .endsWith(".java");
                                content = updatePackageDeclaration(
                                        content, targetPackage, isJava);

                                if (writeTextFile(target, content)) {
                                    counts[0]++;
                                } else {
                                    counts[2]++;
                                }
                            } catch (Exception e) {
                                counts[2]++;
                            }
                        }
                    } finally {
                        executor.shutdown();
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            refresh();
                            String message = "Imported " + counts[0] + " file(s)";
                            if (counts[1] > 0) message += ", skipped " + counts[1];
                            if (counts[2] > 0) message += ", failed " + counts[2];
                            if (counts[2] > 0) {
                                SketchwareUtil.toastError(message);
                            } else {
                                SketchwareUtil.toast(message);
                            }
                        });
                    }
                });
            }
        };

        new FilePickerDialogFragment(options, callback)
                .show(getSupportFragmentManager(), "filePicker");
    }

    // ─────────────────────────── Rename ───────────────────────────

    private void showRenameDialog(String itemPath) {
        File itemFile = new File(itemPath);
        String oldName = itemFile.getName();
        boolean isFolder = itemFile.isDirectory();
        String oldFull = isFolder ? null : getFullNameForFile(itemFile);

        DialogInputLayoutBinding dialogBinding =
                DialogInputLayoutBinding.inflate(getLayoutInflater());
        var inputText = dialogBinding.inputText;
        var renameOccurrencesCheckBox = dialogBinding.renameOccurrencesCheckBox;

        var dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Rename " + oldName)
                .setView(dialogBinding.getRoot())
                .setNegativeButton("Cancel", (d, i) -> d.dismiss())
                .setPositiveButton("Rename", null)
                .create();

        inputText.setText(oldName);
        if (!isFolder && isSourceFileName(oldName)) {
            renameOccurrencesCheckBox.setVisibility(View.VISIBLE);
            renameOccurrencesCheckBox.setText(
                    "Rename occurrences of \"" + stripExtension(oldName) + "\" in file");
        } else {
            renameOccurrencesCheckBox.setVisibility(View.GONE);
        }

        dialog.setOnShowListener(dialogInterface -> {
            Button positiveButton = ((androidx.appcompat.app.AlertDialog) dialogInterface)
                    .getButton(DialogInterface.BUTTON_POSITIVE);

            positiveButton.setOnClickListener(view -> {
                String input = Helper.getText(inputText);
                if (input == null) input = "";
                input = input.trim();

                if (input.isEmpty() || input.contains("/") || input.contains("\\")) {
                    SketchwareUtil.toastError("Invalid name");
                    return;
                }

                if (isFolder) {
                    if (!isValidName(input)) {
                        SketchwareUtil.toastError("Invalid folder name");
                        return;
                    }

                    File target = new File(current_path, input);
                    if (target.getAbsolutePath().equals(itemFile.getAbsolutePath())) {
                        dialog.dismiss();
                        return;
                    }
                    if (target.exists()) {
                        SketchwareUtil.toastError("Folder already exists");
                        return;
                    }

                    ArrayList<File> sourceFiles = new ArrayList<>();
                    collectSourceFiles(itemFile, sourceFiles);
                    ArrayList<String> oldFullNames = new ArrayList<>();
                    for (File sourceFile : sourceFiles) {
                        oldFullNames.add(getFullNameForFile(sourceFile));
                    }
                    String oldFolderPath = normalizePath(itemFile.getAbsolutePath());

                    if (!itemFile.renameTo(target)) {
                        SketchwareUtil.toastError("Failed to rename folder");
                        return;
                    }

                    boolean manifestChanged = false;
                    for (int i = 0; i < sourceFiles.size(); i++) {
                        File oldFile = sourceFiles.get(i);
                        String suffix = normalizePath(oldFile.getAbsolutePath())
                                .substring(oldFolderPath.length());
                        File newFile = new File(
                                normalizePath(target.getAbsolutePath()) + suffix);
                        String expectedPackage = expectedPackageForFile(newFile);

                        if (isValidPackage(expectedPackage)) {
                            String content = FileUtil.readFile(newFile.getAbsolutePath());
                            if (content != null) {
                                boolean isJava = newFile.getName()
                                        .toLowerCase(Locale.ROOT).endsWith(".java");
                                String updated = updatePackageDeclaration(
                                        content, expectedPackage, isJava);
                                if (!updated.equals(content)) {
                                    FileUtil.writeFile(newFile.getAbsolutePath(), updated);
                                }
                            }

                            String baseName = stripExtension(newFile.getName());
                            String newFull = expectedPackage.isEmpty()
                                    ? baseName
                                    : expectedPackage + "." + baseName;
                            if (updateManifestName(oldFullNames.get(i), newFull)) {
                                manifestChanged = true;
                            }
                        }
                    }
                    if (manifestChanged) saveManifestLists();

                    refresh();
                    SketchwareUtil.toast("Renamed successfully");
                    dialog.dismiss();
                    return;
                }

                boolean isSource = isSourceFileName(oldName);
                String oldExt = getExtension(oldName);
                String baseInput = input;

                if (isSource) {
                    if (input.toLowerCase(Locale.ROOT)
                            .endsWith(oldExt.toLowerCase(Locale.ROOT))) {
                        baseInput = input.substring(0, input.length() - oldExt.length());
                    } else if (input.contains(".")) {
                        SketchwareUtil.toastError("File extension must stay " + oldExt);
                        return;
                    }
                    if (!isValidName(baseInput)) {
                        SketchwareUtil.toastError("Invalid class name");
                        return;
                    }
                }

                String targetName = isSource ? baseInput + oldExt : input;
                File target = new File(current_path, targetName);
                if (target.getAbsolutePath().equals(itemFile.getAbsolutePath())) {
                    dialog.dismiss();
                    return;
                }
                if (target.exists()) {
                    SketchwareUtil.toastError("File already exists");
                    return;
                }

                String updatedContent = null;
                if (isSource && renameOccurrencesCheckBox.isChecked()) {
                    String content = FileUtil.readFile(itemFile.getAbsolutePath());
                    if (content != null) {
                        String oldBaseName = stripExtension(oldName);
                        updatedContent = Pattern.compile(
                                        "\\b" + Pattern.quote(oldBaseName) + "\\b")
                                .matcher(content)
                                .replaceAll(Matcher.quoteReplacement(baseInput));
                    }
                }

                if (!itemFile.renameTo(target)) {
                    SketchwareUtil.toastError("Failed to rename file");
                    return;
                }

                if (updatedContent != null) {
                    FileUtil.writeFile(target.getAbsolutePath(), updatedContent);
                }
                if (isSource && oldFull != null) {
                    String newFull = composeFullName(oldFull, baseInput);
                    if (updateManifestName(oldFull, newFull)) {
                        saveManifestLists();
                    }
                }

                refresh();
                SketchwareUtil.toast("Renamed successfully");
                dialog.dismiss();
            });
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        inputText.requestFocus();
    }

    private String composeFullName(String oldFullName, String newName) {
        int lastDot = oldFullName.lastIndexOf('.');
        return lastDot > 0
                ? oldFullName.substring(0, lastDot) + "." + newName
                : newName;
    }

    // ─────────────────────────── Delete ───────────────────────────

    private void showDeleteDialog(String itemPath) {
        File itemFile = new File(itemPath);
        boolean isFolder = itemFile.isDirectory();

        ArrayList<File> sourceFiles = new ArrayList<>();
        collectSourceFiles(itemFile, sourceFiles);
        ArrayList<String> fullNames = new ArrayList<>();
        boolean inActivity = false;
        boolean inService = false;

        for (File sourceFile : sourceFiles) {
            String fullName = getFullNameForFile(sourceFile);
            fullNames.add(fullName);
            if (frc.getJavaManifestList().contains(fullName)) inActivity = true;
            if (frc.getServiceManifestList().contains(fullName)) inService = true;
        }

        String message = "Are you sure you want to delete this "
                + (isFolder ? "folder" : "file") + "? "
                + ((inActivity || inService)
                ? "This will also remove it from AndroidManifest. "
                : "")
                + "This action cannot be undone.";

        new MaterialAlertDialogBuilder(this)
                .setTitle("Delete " + itemFile.getName() + "?")
                .setMessage(message)
                .setPositiveButton(R.string.common_word_delete, (dialog, which) -> {
                    boolean deleted = deleteRecursiveFile(itemFile);

                    boolean manifestChanged = false;
                    for (int i = 0; i < sourceFiles.size(); i++) {
                        if (!sourceFiles.get(i).exists()
                                && removeManifestName(fullNames.get(i))) {
                            manifestChanged = true;
                        }
                    }
                    if (manifestChanged) saveManifestLists();

                    refresh();
                    if (deleted && !itemFile.exists()) {
                        SketchwareUtil.toast("Deleted successfully");
                    } else {
                        SketchwareUtil.toastError("Failed to delete");
                    }
                })
                .setNegativeButton(R.string.common_word_cancel, null)
                .create()
                .show();
    }

    private boolean deleteRecursiveFile(File file) {
        if (Files.isSymbolicLink(file.toPath())) {
            return file.delete();
        }
        if (file.isDirectory()) {
            boolean success = true;
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!deleteRecursiveFile(child)) success = false;
                }
            }
            return success && file.delete();
        }
        return file.delete();
    }

    // ─────────────────────────── Refresh ───────────────────────────

    private void refresh() {
        if (showSrcMain) {
            SrcMainJava.ensureProjectInjectJavaDir(sc_id);
        } else {
            if (!FileUtil.isExistFile(fpu.getPathJava(sc_id))) {
                FileUtil.makeDir(fpu.getPathJava(sc_id));
            }
            if (!FileUtil.isExistFile(fpu.getManifestJava(sc_id))) {
                FileUtil.writeFile(fpu.getManifestJava(sc_id), "");
            }
        }

        String root = getJavaRoot();
        if (current_path == null
                || !new File(current_path).isDirectory()
                || !(current_path.equals(root) || current_path.startsWith(root + "/"))) {
            current_path = root;
        }

        currentTree.clear();
        FileUtil.listDir(current_path, currentTree);
        for (int i = 0; i < currentTree.size(); i++) {
            currentTree.set(i, normalizePath(currentTree.get(i)));
        }
        Helper.sortPaths(currentTree);

        if (filesAdapter == null) {
            filesAdapter = new FilesAdapter(currentTree);
            binding.filesListRecyclerView.setAdapter(filesAdapter);
        } else {
            filesAdapter.notifyDataSetChanged();
        }

        binding.noContentLayout.setVisibility(
                currentTree.isEmpty() ? View.VISIBLE : View.GONE);

        boolean folderOnly = isYadevFolderOnly();
        binding.importNewButton.setEnabled(!folderOnly);
        binding.importNewButton.setAlpha(folderOnly ? 0.4f : 1f);

        updateSubtitle();
    }

    // ─────────────────────────── Adapter ───────────────────────────

    public class FilesAdapter extends RecyclerView.Adapter<FilesAdapter.ViewHolder> {
        private final List<String> currentTree;

        public FilesAdapter(List<String> currentTree) {
            this.currentTree = currentTree;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ManageJavaItemHsBinding binding = ManageJavaItemHsBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
            return new ViewHolder(binding);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            var binding = holder.binding;
            String fileName = getFileName(position);
            binding.title.setText(fileName);

            binding.getRoot().setOnClickListener(view -> {
                int adapterPosition = holder.getBindingAdapterPosition();
                if (adapterPosition == RecyclerView.NO_POSITION) return;
                String itemPath = getItem(adapterPosition);
                if (FileUtil.isDirectory(itemPath)) {
                    current_path = normalizePath(itemPath);
                    refresh();
                } else {
                    goEditFile(itemPath);
                }
            });

            binding.getRoot().setOnLongClickListener(view -> {
                int adapterPosition = holder.getBindingAdapterPosition();
                if (adapterPosition == RecyclerView.NO_POSITION) return true;
                itemContextMenu(view, getItem(adapterPosition), Gravity.CENTER);
                return true;
            });

            if (isFolder(position)) {
                binding.icon.setImageResource(R.drawable.ic_mtrl_folder);
            } else if (fileName.endsWith(".java")) {
                binding.icon.setImageResource(R.drawable.ic_mtrl_java);
            } else if (fileName.endsWith(".kt")) {
                binding.icon.setImageResource(R.drawable.ic_mtrl_kotlin);
            } else {
                binding.icon.setImageDrawable(null);
            }

            Helper.applyRipple(ManageJavaActivity.this, binding.more);
            binding.more.setOnClickListener(v -> {
                int adapterPosition = holder.getBindingAdapterPosition();
                if (adapterPosition == RecyclerView.NO_POSITION) return;
                itemContextMenu(v, getItem(adapterPosition), Gravity.RIGHT);
            });
        }

        @Override
        public int getItemCount() {
            return currentTree.size();
        }

        public String getItem(int position) {
            return currentTree.get(position);
        }

        public String getFileName(int position) {
            String item = normalizePath(getItem(position));
            return item.substring(item.lastIndexOf("/") + 1);
        }

        public boolean isFolder(int position) {
            return FileUtil.isDirectory(getItem(position));
        }

        public void goEditFile(String itemPath) {
            Intent intent = new Intent();
            intent.setClass(getApplicationContext(), SrcCodeEditor.class);
            intent.putExtra("java", "");
            intent.putExtra("title", new File(itemPath).getName());
            intent.putExtra("content", itemPath);
            startActivity(intent);
        }

        private void itemContextMenu(View v, String itemPath, int gravity) {
            File itemFile = new File(itemPath);
            boolean isFolder = itemFile.isDirectory();
            String fileName = itemFile.getName();
            boolean isSource = !isFolder && isSourceFileName(fileName);
            String fullName = isSource ? getFullNameForFile(itemFile) : null;
            boolean inActivity = isSource
                    && frc.getJavaManifestList().contains(fullName);
            boolean inService = isSource
                    && frc.getServiceManifestList().contains(fullName);

            PopupMenu popupMenu = new PopupMenu(ManageJavaActivity.this, v, gravity);
            popupMenu.inflate(R.menu.popup_menu_double);
            Menu menu = popupMenu.getMenu();
            menu.clear();

            if (isSource) {
                if (inActivity) {
                    menu.add("Remove Activity from manifest");
                } else if (!inService) {
                    menu.add("Add as Activity to manifest");
                }
                if (inService) {
                    menu.add("Remove Service from manifest");
                } else if (!inActivity) {
                    menu.add("Add as Service to manifest");
                }
            }
            if (!isFolder) {
                menu.add("Edit");
                menu.add("Edit with...");
            }
            menu.add("Rename");
            menu.add("Delete");

            popupMenu.setOnMenuItemClickListener(item -> {
                String title = item.getTitle().toString();
                switch (title) {
                    case "Add as Activity to manifest" -> {
                        if (fullName == null || !fullName.contains(".")) {
                            SketchwareUtil.toastError(
                                    "Move this file into a package first");
                        } else if (!frc.getJavaManifestList().contains(fullName)) {
                            frc.getJavaManifestList().add(fullName);
                            saveManifestLists();
                            SketchwareUtil.toast("Successfully added "
                                    + stripExtension(fileName)
                                    + " as Activity to AndroidManifest");
                        }
                    }
                    case "Remove Activity from manifest" -> {
                        if (frc.getJavaManifestList().remove(fullName)) {
                            saveManifestLists();
                            SketchwareUtil.toast("Successfully removed Activity "
                                    + stripExtension(fileName)
                                    + " from AndroidManifest");
                        } else {
                            SketchwareUtil.toast(
                                    "Activity was not defined in AndroidManifest.");
                        }
                    }
                    case "Add as Service to manifest" -> {
                        if (fullName == null || !fullName.contains(".")) {
                            SketchwareUtil.toastError(
                                    "Move this file into a package first");
                        } else if (!frc.getServiceManifestList().contains(fullName)) {
                            frc.getServiceManifestList().add(fullName);
                            saveManifestLists();
                            SketchwareUtil.toast("Successfully added "
                                    + stripExtension(fileName)
                                    + " as Service to AndroidManifest");
                        }
                    }
                    case "Remove Service from manifest" -> {
                        if (frc.getServiceManifestList().remove(fullName)) {
                            saveManifestLists();
                            SketchwareUtil.toast("Successfully removed Service "
                                    + stripExtension(fileName)
                                    + " from AndroidManifest");
                        } else {
                            SketchwareUtil.toast(
                                    "Service was not defined in AndroidManifest.");
                        }
                    }
                    case "Edit" -> goEditFile(itemPath);
                    case "Edit with..." -> {
                        try {
                            Intent launchIntent = new Intent(Intent.ACTION_VIEW);
                            launchIntent.setDataAndType(
                                    Uri.fromFile(itemFile), "text/plain");
                            launchIntent.addFlags(
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(launchIntent);
                        } catch (ActivityNotFoundException e) {
                            SketchwareUtil.toastError("No editor app found");
                        }
                    }
                    case "Rename" -> showRenameDialog(itemPath);
                    case "Delete" -> showDeleteDialog(itemPath);
                    default -> {
                        return false;
                    }
                }
                return true;
            });
            popupMenu.show();
        }

        public class ViewHolder extends RecyclerView.ViewHolder {
            ManageJavaItemHsBinding binding;

            public ViewHolder(ManageJavaItemHsBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}