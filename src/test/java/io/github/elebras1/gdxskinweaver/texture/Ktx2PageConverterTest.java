package io.github.elebras1.gdxskinweaver.texture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class Ktx2PageConverterTest {

    private static final int VK_FORMAT_BC7_SRGB_BLOCK = 146;
    private static final int ZLIB_SUPERCOMPRESSION = 3;

    @TempDir
    Path tempDir;
    private Path skins;
    private Path pages;
    private Path cache;
    private CountingEncoder encoder;

    @BeforeEach
    void setUp() throws IOException {
        skins = Files.createDirectories(tempDir.resolve("skins"));
        pages = tempDir.resolve("pages");
        cache = tempDir.resolve("cache");
        encoder = new CountingEncoder();
    }

    @Test
    void replacesAtlasPagesWithBc7Files() throws IOException {
        writeAtlas("ui", 0xFF336699);

        convert();

        assertEquals(Set.of("ui.atlas", "ui.ktx2"), fileNames(skins.resolve("ui")));
        assertEquals(Set.of("ui.png"), fileNames(pages.resolve("ui")));
        assertEquals("ui.ktx2\nsize:64,32\nrepeat:none\nok_btn\nbounds:0,0,10,10\n",
                Files.readString(skins.resolve("ui/ui.atlas")));

        ByteBuffer header = ByteBuffer.wrap(Files.readAllBytes(skins.resolve("ui/ui.ktx2"))).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(VK_FORMAT_BC7_SRGB_BLOCK, header.getInt(12));
        assertEquals(64, header.getInt(20));
        assertEquals(32, header.getInt(24));
        assertEquals(1, header.getInt(40));
        assertEquals(ZLIB_SUPERCOMPRESSION, header.getInt(44));
    }

    @Test
    void encodesOnlyChangedPages() throws IOException {
        writeAtlas("ui", 0xFF336699);
        writeAtlas("flags", 0xFF993366);
        convert();
        byte[] encodedPage = Files.readAllBytes(skins.resolve("ui/ui.ktx2"));

        writeAtlas("ui", 0xFF336699);
        writeAtlas("flags", 0xFF000000);
        convert();

        assertEquals(3, encoder.encodedPages);
        assertArrayEquals(encodedPage, Files.readAllBytes(skins.resolve("ui/ui.ktx2")));
        assertEquals(2, fileNames(cache).size());
    }

    private void convert() throws IOException {
        new Ktx2PageConverter(encoder).convert(skins, ".atlas", pages, cache);
    }

    private void writeAtlas(String name, int color) throws IOException {
        Path dir = Files.createDirectories(skins.resolve(name));
        BufferedImage image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 64; x++) {
            image.setRGB(x, x % 32, color);
        }
        ImageIO.write(image, "png", dir.resolve(name + ".png").toFile());
        Files.writeString(dir.resolve(name + ".atlas"),
                name + ".png\nsize:64,32\nrepeat:none\nok_btn\nbounds:0,0,10,10\n");
    }

    private static Set<String> fileNames(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(path -> path.getFileName().toString()).collect(Collectors.toSet());
        }
    }

    private static class CountingEncoder extends Ktx2Encoder {
        private int encodedPages;

        @Override
        public void encode(Path png, Path ktx2) throws IOException {
            encodedPages++;
            super.encode(png, ktx2);
        }
    }
}
