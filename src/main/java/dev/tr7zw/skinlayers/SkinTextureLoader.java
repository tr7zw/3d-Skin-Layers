//? if >= 26.4 {
package dev.tr7zw.skinlayers;

import com.google.common.hash.*;
import com.mojang.authlib.*;
import com.mojang.authlib.minecraft.*;
import com.mojang.blaze3d.platform.*;
import lombok.extern.java.*;
import lombok.extern.log4j.*;
import net.minecraft.client.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.*;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.minecraft.util.*;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.*;

// Evil hacky workaround to 26.4 not keeping any sane references to the actual skin texture around, and loading the texture from the gpu also doesn't seem to work.
public class SkinTextureLoader {

    private static final Path root = Minecraft.getInstance().gameDirectory.toPath().resolve("assets/skins");

    public static CompletableFuture<NativeImage> loadSkin(GameProfile profile) {
        var packedTextures = Minecraft.getInstance().services().sessionService().getPackedTextures(profile);
        var unpacked = Minecraft.getInstance().services().sessionService().unpackTextures(packedTextures);
        return loadTexture(unpacked.skin());
    }

    private static CompletableFuture<NativeImage> loadTexture(final MinecraftProfileTexture textureInfo) {
        String hash = Hashing.sha1().hashUnencodedChars(textureInfo.getHash()).toString();
        //Identifier textureId = getTextureLocation(hash);
        Path file = root.resolve(hash.length() > 2 ? hash.substring(0, 2) : "xx").resolve(hash);
        return CompletableFuture.supplyAsync(() -> {
            try {
                return processLegacySkin(downloadSkin(file, textureInfo.getUrl()), textureInfo.getUrl());
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        });
    }

    private static Identifier getTextureLocation(final String textureHash) {
        return Identifier.withDefaultNamespace("skins" + "/" + textureHash);
    }

    private static NativeImage downloadSkin(final Path localCopy, final String url) throws IOException {
        if (Files.isRegularFile(localCopy, new LinkOption[0])) {

            try (InputStream inputStream = Files.newInputStream(localCopy)) {
                return NativeImage.read(inputStream);
            }
        } else {
            HttpURLConnection connection = null;
            URI uri = URI.create(url);

            NativeImage e;
            try {
                connection = (HttpURLConnection) uri.toURL().openConnection(Minecraft.getInstance().getProxy());
                connection.setDoInput(true);
                connection.setDoOutput(false);
                connection.connect();
                int responseCode = connection.getResponseCode();
                if (responseCode / 100 != 2) {
                    String var10002 = String.valueOf(uri);
                    throw new IOException("Failed to open " + var10002 + ", HTTP error code: " + responseCode);
                }

                byte[] imageContents = connection.getInputStream().readAllBytes();

                try {
                    FileUtil.createDirectoriesSafe(localCopy.getParent());
                    Files.write(localCopy, imageContents, new OpenOption[0]);
                } catch (IOException var14) {
                    //LOGGER.warn("Failed to cache texture {} in {}", url, localCopy);
                }

                e = NativeImage.read(imageContents);
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }

            }

            return e;
        }
    }

    private static NativeImage processLegacySkin(NativeImage image, final String url) {
        int height = image.getHeight();
        int width = image.getWidth();
        if (width == 64 && (height == 32 || height == 64)) {
            boolean isLegacy = height == 32;
            if (isLegacy) {
                NativeImage newImage = new NativeImage(64, 64, true);
                newImage.copyFrom(image);
                image.close();
                image = newImage;
                newImage.fillRect(0, 32, 64, 32, 0);
                newImage.copyRect(4, 16, 16, 32, 4, 4, true, false);
                newImage.copyRect(8, 16, 16, 32, 4, 4, true, false);
                newImage.copyRect(0, 20, 24, 32, 4, 12, true, false);
                newImage.copyRect(4, 20, 16, 32, 4, 12, true, false);
                newImage.copyRect(8, 20, 8, 32, 4, 12, true, false);
                newImage.copyRect(12, 20, 16, 32, 4, 12, true, false);
                newImage.copyRect(44, 16, -8, 32, 4, 4, true, false);
                newImage.copyRect(48, 16, -8, 32, 4, 4, true, false);
                newImage.copyRect(40, 20, 0, 32, 4, 12, true, false);
                newImage.copyRect(44, 20, -8, 32, 4, 12, true, false);
                newImage.copyRect(48, 20, -16, 32, 4, 12, true, false);
                newImage.copyRect(52, 20, -8, 32, 4, 12, true, false);
            }

            setNoAlpha(image, 0, 0, 32, 16);
            if (isLegacy) {
                doNotchTransparencyHack(image, 32, 0, 64, 32);
            }

            setNoAlpha(image, 0, 16, 64, 32);
            setNoAlpha(image, 16, 48, 48, 64);
            return image;
        } else {
            image.close();
            throw new IllegalStateException(
                    "Discarding incorrectly sized (" + width + "x" + height + ") skin texture from " + url);
        }
    }

    private static void doNotchTransparencyHack(final NativeImage image, final int x0, final int y0, final int x1,
            final int y1) {
        for (int x = x0; x < x1; ++x) {
            for (int y = y0; y < y1; ++y) {
                int pix = image.getPixel(x, y);
                if (ARGB.alpha(pix) < 128) {
                    return;
                }
            }
        }

        for (int x = x0; x < x1; ++x) {
            for (int y = y0; y < y1; ++y) {
                image.setPixel(x, y, image.getPixel(x, y) & 16777215);
            }
        }

    }

    private static void setNoAlpha(final NativeImage image, final int x0, final int y0, final int x1, final int y1) {
        for (int x = x0; x < x1; ++x) {
            for (int y = y0; y < y1; ++y) {
                image.setPixel(x, y, ARGB.opaque(image.getPixel(x, y)));
            }
        }

    }

}
//? }