package io.github.elebras1.gdxskinweaver.texture;

import org.lwjgl.PointerBuffer;
import org.lwjgl.Version;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.ktx.KTX;
import org.lwjgl.util.ktx.ktxBasisParams;
import org.lwjgl.util.ktx.ktxTexture;
import org.lwjgl.util.ktx.ktxTexture2;
import org.lwjgl.util.ktx.ktxTextureCreateInfo;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;

public class Ktx2Encoder {

    private static final int VK_FORMAT_R8G8B8A8_SRGB = 43;
    private static final int UASTC_FLAGS = KTX.KTX_PACK_UASTC_LEVEL_DEFAULT | KTX.KTX_PACK_UASTC_FAVOR_BC7_ERROR;
    private static final int ZLIB_LEVEL = 9;

    public String id() {
        return "bc7-srgb-uastc" + UASTC_FLAGS + "-zlib" + ZLIB_LEVEL + "-lwjgl" + Version.getVersion();
    }

    public void encode(Path png, Path ktx2) throws IOException {
        BufferedImage image = ImageIO.read(png.toFile());
        ByteBuffer pixels = MemoryUtil.memAlloc(image.getWidth() * image.getHeight() * 4);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            readPixels(image, pixels);

            ktxTextureCreateInfo createInfo = ktxTextureCreateInfo.calloc(stack)
                    .vkFormat(VK_FORMAT_R8G8B8A8_SRGB)
                    .baseWidth(image.getWidth())
                    .baseHeight(image.getHeight())
                    .baseDepth(1)
                    .numDimensions(2)
                    .numLevels(1)
                    .numLayers(1)
                    .numFaces(1);
            PointerBuffer pointer = stack.mallocPointer(1);
            check(KTX.ktxTexture2_Create(createInfo, KTX.KTX_TEXTURE_CREATE_ALLOC_STORAGE, pointer), png);
            ktxTexture2 texture = ktxTexture2.create(pointer.get(0));
            try {
                check(KTX.ktxTexture_SetImageFromMemory(ktxTexture.create(pointer.get(0)), 0, 0, 0, pixels), png);
                ktxBasisParams params = ktxBasisParams.calloc(stack)
                        .structSize(ktxBasisParams.SIZEOF)
                        .codec(KTX.KTX_BASIS_CODEC_UASTC_LDR_4x4)
                        .threadCount(Runtime.getRuntime().availableProcessors())
                        .uastcFlags(UASTC_FLAGS);
                check(KTX.ktxTexture2_CompressBasisEx(texture, params), png);
                check(KTX.ktxTexture2_TranscodeBasis(texture, KTX.KTX_TTF_BC7_RGBA, 0), png);
                check(KTX.ktxTexture2_DeflateZLIB(texture, ZLIB_LEVEL), png);
                check(KTX.ktxTexture2_WriteToNamedFile(texture, ktx2.toString()), png);
            } finally {
                KTX.ktxTexture2_Destroy(texture);
            }
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    private void readPixels(BufferedImage image, ByteBuffer pixels) {
        int width = image.getWidth();
        int[] row = new int[width];
        for (int y = 0; y < image.getHeight(); y++) {
            image.getRGB(0, y, width, 1, row, 0, width);
            for (int argb : row) {
                pixels.putInt(Integer.reverseBytes(argb << 8 | argb >>> 24));
            }
        }
        pixels.flip();
    }

    private void check(int result, Path png) throws IOException {
        if (result != KTX.KTX_SUCCESS) {
            throw new IOException("Cannot encode " + png + " to KTX2: " + KTX.ktxErrorString(result));
        }
    }
}
