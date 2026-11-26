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
                return downloadSkin(file, textureInfo.getUrl());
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

}
//? }