package io.github.elebras1.gdxskinweaver.texture;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class Ktx2PageConverter {

    private static final Pattern PAGE_HEADER = Pattern.compile("(?m)^(.+)\\.(png|ktx2)(?=\\R\\s*size:)");

    private final Ktx2Encoder encoder;

    public Ktx2PageConverter(Ktx2Encoder encoder) {
        this.encoder = encoder;
    }

    public void convert(Path skinsDir, String atlasExtension, Path pagesDir, Path cacheDir) throws IOException {
        Files.createDirectories(cacheDir);
        Set<Path> pages = new HashSet<>();
        Set<Path> cachedPages = new HashSet<>();

        for (Path atlas : listFiles(skinsDir, atlasExtension)) {
            Path pageDir = Files.createDirectories(pagesDir.resolve(skinsDir.relativize(atlas.getParent())));
            String content = Files.readString(atlas);
            Matcher header = PAGE_HEADER.matcher(content);
            while (header.find()) {
                Path page = pageDir.resolve(header.group(1) + ".png");
                pages.add(page);
                if (header.group(2).equals("png")) {
                    Path packedPage = atlas.resolveSibling(header.group(1) + ".png");
                    Path cachedPage = encodeOnce(packedPage, cacheDir);
                    cachedPages.add(cachedPage);
                    Files.copy(cachedPage, atlas.resolveSibling(header.group(1) + ".ktx2"), StandardCopyOption.REPLACE_EXISTING);
                    Files.move(packedPage, page, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            Files.writeString(atlas, header.replaceAll("$1.ktx2"));
        }

        deleteOthers(pagesDir, ".png", pages);
        deleteOthers(cacheDir, ".ktx2", cachedPages);
    }

    private Path encodeOnce(Path png, Path cacheDir) throws IOException {
        Path cachedPage = cacheDir.resolve(hash(png) + ".ktx2");
        if (!Files.exists(cachedPage)) {
            Path unfinishedPage = cacheDir.resolve("unfinished.tmp");
            encoder.encode(png, unfinishedPage);
            Files.move(unfinishedPage, cachedPage);
        }
        return cachedPage;
    }

    private String hash(Path png) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(encoder.id().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest(Files.readAllBytes(png)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void deleteOthers(Path dir, String extension, Set<Path> keptFiles) throws IOException {
        for (Path file : listFiles(dir, extension)) {
            if (!keptFiles.contains(file)) {
                Files.delete(file);
            }
        }
    }

    private List<Path> listFiles(Path dir, String extension) throws IOException {
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(file -> file.toString().endsWith(extension) && Files.isRegularFile(file)).sorted().toList();
        }
    }
}
