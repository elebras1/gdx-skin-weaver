package io.github.elebras1.gdxskinweaver.task;

import io.github.elebras1.gdxskinweaver.assets.DirectoryScanner;
import io.github.elebras1.gdxskinweaver.assets.FontPageCopier;
import io.github.elebras1.gdxskinweaver.core.WeaveContext;
import io.github.elebras1.gdxskinweaver.core.WeaveProcessor;
import io.github.elebras1.gdxskinweaver.names.SkinNamesGenerator;
import io.github.elebras1.gdxskinweaver.service.SkinJsonService;
import io.github.elebras1.gdxskinweaver.service.TexturePackerService;
import io.github.elebras1.gdxskinweaver.skin.SkinFileHandler;
import io.github.elebras1.gdxskinweaver.skin.SkinGenerationConfig;
import io.github.elebras1.gdxskinweaver.skin.SkinValidator;
import io.github.elebras1.gdxskinweaver.staging.StagingPreparer;
import io.github.elebras1.gdxskinweaver.texture.Ktx2Encoder;
import io.github.elebras1.gdxskinweaver.texture.Ktx2PageConverter;
import io.github.elebras1.gdxskinweaver.util.SkinWeaverPaths;
import org.gradle.api.DefaultTask;
import org.gradle.api.InvalidUserDataException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileTree;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@CacheableTask
public abstract class GdxSkinWeaverTask extends DefaultTask {

    @Internal
    public abstract DirectoryProperty getAssetsDir();

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public FileTree getAssetFiles() {
        File assetsDir = getAssetsDir().get().getAsFile();
        File outputDir = getOutputDir().get().getAsFile();
        Path assetsPath = assetsDir.toPath().toAbsolutePath().normalize();
        Path outputPath = outputDir.toPath().toAbsolutePath().normalize();
        Set<String> excludedDirs = SkinWeaverPaths.normalizeExcludedDirs(getExcludedDirs().get());

        return getProject().fileTree(assetsDir).matching(pattern -> {
            if (outputPath.startsWith(assetsPath)) {
                String relativeOutput = assetsPath.relativize(outputPath).toString().replace('\\', '/');
                if (!relativeOutput.isEmpty()) {
                    pattern.exclude(relativeOutput + "/**");
                }
            }
            for (String excludedDir : excludedDirs) {
                if (excludedDir.isEmpty()) {
                    // The assets root is excluded: ignore its own files but keep its subdirectories.
                    pattern.exclude(element -> !element.isDirectory() && element.getRelativePath().getSegments().length == 1);
                } else {
                    pattern.exclude(excludedDir + "/**");
                }
            }
        });
    }

    @OutputDirectory
    public abstract DirectoryProperty getOutputDir();

    @Input
    public abstract SetProperty<String> getExcludedDirs();

    @Input
    public abstract MapProperty<String, String> getPackerOptions();

    @Input
    public abstract Property<Boolean> getGenerateLabelStyles();

    @Input
    public abstract ListProperty<String> getLabelStyleColors();

    @Input
    public abstract Property<String> getDefaultLabelColor();

    @Input
    public abstract Property<Boolean> getValidateSkins();

    @Input
    public abstract Property<Boolean> getPackFontPages();

    @Input
    public abstract Property<Boolean> getCopyPackedFontPages();

    @Input
    public abstract Property<Boolean> getGenerateNames();

    @Input
    public abstract Property<String> getNamesPackage();

    @Input
    public abstract Property<String> getNamesClassName();

    @Input
    public abstract Property<Boolean> getSkinCatalog();

    @Input
    @Optional
    public abstract Property<String> getSkinCatalogPrefix();

    @OutputDirectory
    public abstract DirectoryProperty getNamesOutputDir();

    @OutputDirectory
    public abstract DirectoryProperty getPagesDir();

    @Internal
    public abstract DirectoryProperty getKtx2CacheDir();

    private final WeaveProcessor weaveProcessor;
    private final SkinNamesGenerator skinNamesGenerator;
    private final Ktx2PageConverter ktx2PageConverter;

    public GdxSkinWeaverTask() {
        SkinJsonService skinService = new SkinJsonService();
        this.weaveProcessor = new WeaveProcessor(new DirectoryScanner(), new StagingPreparer(), new FontPageCopier(),
                new TexturePackerService(), new SkinFileHandler(skinService), new SkinValidator());
        this.skinNamesGenerator = new SkinNamesGenerator();
        this.ktx2PageConverter = new Ktx2PageConverter(new Ktx2Encoder());

        getPackerOptions().convention(Collections.emptyMap());
        getGenerateLabelStyles().convention(true);
        getLabelStyleColors().convention(Collections.emptyList());
        getDefaultLabelColor().convention("");
        getValidateSkins().convention(true);
        getPackFontPages().convention(true);
        getCopyPackedFontPages().convention(true);
        getGenerateNames().convention(true);
        getNamesPackage().convention("io.github.elebras1.gdxskinweaver.generated");
        getNamesClassName().convention("SkinNames");
        getSkinCatalog().convention(false);
        getNamesOutputDir().convention(getProject().getLayout().getBuildDirectory().dir("generated/sources/skinWeaver/java"));
        getPagesDir().convention(getProject().getLayout().getBuildDirectory().dir("skin-weaver/pages"));
        getKtx2CacheDir().convention(getProject().getLayout().getBuildDirectory().dir("skin-weaver/ktx2-cache"));
    }

    @TaskAction
    public void weave() throws IOException {
        File assetsDir = this.getAssetsDir().get().getAsFile();
        File outputDir = this.getOutputDir().get().getAsFile();
        SkinWeaverPaths.requireSafeOutputDir(assetsDir, outputDir);
        Map<String, String> packerOptions = this.getPackerOptions().get();
        boolean ktx2 = TexturePackerService.isKtx2(packerOptions);
        if (ktx2) {
            requireNoMipmaps(packerOptions.getOrDefault("filterMin", ""));
        }

        Path assetsRoot = assetsDir.toPath();
        String relativeOutput = assetsRoot.relativize(outputDir.toPath()).toString().replace('\\', '/');

        Set<String> excludedDirsWithOutput = new HashSet<>(SkinWeaverPaths.normalizeExcludedDirs(this.getExcludedDirs().get()));
        excludedDirsWithOutput.add(relativeOutput);

        SkinGenerationConfig skinGenerationConfig = new SkinGenerationConfig(
                this.getGenerateLabelStyles().get(),
                this.getLabelStyleColors().get(),
                this.getDefaultLabelColor().getOrNull(),
                this.getValidateSkins().get(),
                Boolean.parseBoolean(packerOptions.getOrDefault("flattenPaths", "true"))
        );

        WeaveContext context = new WeaveContext(assetsRoot, outputDir, excludedDirsWithOutput, getTemporaryDir(),
                packerOptions, this.getPackFontPages().get(), this.getCopyPackedFontPages().get(),
                skinGenerationConfig);
        weaveProcessor.process(assetsDir, context);
        if (ktx2) {
            this.ktx2PageConverter.convert(outputDir.toPath(),
                    TexturePackerService.atlasExtension(packerOptions.get("atlasExtension")),
                    this.getPagesDir().get().getAsFile().toPath(), this.getKtx2CacheDir().get().getAsFile().toPath());
        }

        if (this.getGenerateNames().get()) {
            this.skinNamesGenerator.generate(outputDir, this.getNamesOutputDir().get().getAsFile(),
                    this.getNamesPackage().get(), this.getNamesClassName().get(),
                    packerOptions.getOrDefault("atlasExtension", ".atlas"),
                    this.getSkinCatalog().get(), this.getSkinCatalogPrefix().isPresent()
                            ? this.getSkinCatalogPrefix().get()
                            : skinCatalogPrefix(assetsDir, outputDir));
        } else {
            this.skinNamesGenerator.clean(this.getNamesOutputDir().get().getAsFile(),
                    this.getNamesPackage().get(), this.getNamesClassName().get());
        }
    }

    private void requireNoMipmaps(String filterMin) {
        if (filterMin.trim().toLowerCase(Locale.ROOT).startsWith("mipmap")) {
            throw new InvalidUserDataException("skinWeaver.packer.filterMin (" + filterMin
                    + ") needs mipmaps, which the ktx2 output format does not generate.");
        }
    }

    /**
     * Catalog paths are relative to the assets directory when the skins output directory is inside it, so they
     * can be passed directly to {@code Gdx.files.internal}. Otherwise they stay relative to the output directory,
     * unless {@code names.skinCatalogPrefix} is set.
     */
    private String skinCatalogPrefix(File assetsDir, File outputDir) {
        Path assets = assetsDir.toPath().toAbsolutePath().normalize();
        Path output = outputDir.toPath().toAbsolutePath().normalize();
        if (output.equals(assets) || !output.startsWith(assets)) {
            return "";
        }
        return assets.relativize(output).toString().replace('\\', '/') + "/";
    }
}
