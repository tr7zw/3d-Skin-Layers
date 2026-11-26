package dev.tr7zw.skinlayers;

import com.google.common.cache.*;
import com.mojang.authlib.*;
import com.mojang.blaze3d.platform.*;
import dev.tr7zw.skinlayers.accessor.*;
import dev.tr7zw.skinlayers.api.*;
import dev.tr7zw.transition.mc.*;
import net.minecraft.client.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.*;
import net.minecraft.resources.*;
import net.minecraft.server.packs.resources.*;

import java.util.*;
import java.util.concurrent.*;

public class SkinUtil {

    private static final Cache<Identifier, Boolean> SKIN_CHECK_CACHE = CacheBuilder.newBuilder()
            .expireAfterAccess(60L, TimeUnit.SECONDS).build();
    private static final Cache<Identifier, NativeImage> CACHE = CacheBuilder.newBuilder()
            .expireAfterAccess(60L, TimeUnit.SECONDS).removalListener(new RemovalListener<Identifier, NativeImage>() {

                @Override
                public void onRemoval(RemovalNotification<Identifier, NativeImage> notification) {
                    try {
                        notification.getValue().close();
                    } catch (Exception ex) {
                        SkinLayersModBase.LOGGER.error("Error while closing a texture.", ex);
                    }
                }
            }).build();

    public static TextureRepsonse getTexture(Identifier resourceLocation, GameProfile profile, SkullSettings settings) {
        if (resourceLocation == null) {
            return null;
        }
        try {

            NativeImage cachedImage = CACHE.getIfPresent(resourceLocation);
            if (cachedImage != null && (Object) cachedImage instanceof NativeImageAccessor ac
                    && ac.skinlayers$isAllocated()) {
                return new TextureRepsonse(cachedImage, false);
            } else if (SKIN_CHECK_CACHE.getIfPresent(resourceLocation) != null) {
                return new TextureRepsonse(null, true); // currently processing, don't start another one
            } else {
                // got invalidated, remove from cache
                CACHE.invalidate(resourceLocation);
            }
            //? if >=1.19.0 {

            Optional<Resource> optionalRes = Minecraft.getInstance().getResourceManager().getResource(resourceLocation);
            if (optionalRes.isPresent()) {
                Resource resource = optionalRes.get();
                NativeImage skin = NativeImage.read(resource.open());
                //?} else {

                /*if(Minecraft.getInstance().getResourceManager().hasResource(resourceLocation)) {
                    Resource resource = Minecraft.getInstance().getResourceManager().getResource(resourceLocation);
                    NativeImage skin = NativeImage.read(resource.getInputStream());
                *///?}
                CACHE.put(resourceLocation, skin);
                return new TextureRepsonse(skin, false);
            }
            var texture = Minecraft.getInstance().getTextureManager().getTexture(resourceLocation);
            if (texture == null) {
                return null;
            }

            //? if >=26.4 {

            if (profile != null && texture instanceof TextureResources textureResources) {
                int mipLevel = texture.textureView().baseMipLevel();
                if (texture.textureView().getHeight(mipLevel) == 64 && texture.textureView().getWidth(mipLevel) == 64) {
                    SKIN_CHECK_CACHE.put(resourceLocation, true);
                    SkinTextureLoader.loadSkin(profile).thenAccept(skin -> {
                        CACHE.put(resourceLocation, skin);
                    });
                    return new TextureRepsonse(null, true);
                }
            }
            //?} else {
            /*
            if (texture instanceof HttpTextureAccessor) {
                HttpTextureAccessor httpTexture = (HttpTextureAccessor) texture;
                try {
                    NativeImage img = httpTexture.getImage();
                    if (img != null && (Object) img instanceof NativeImageAccessor ac && ac.skinlayers$isAllocated()) {
                        CACHE.put(resourceLocation, img);
                        return new TextureRepsonse(img, false);
                    }
                } catch (Exception ex) {
                    // not there
                }
                return new TextureRepsonse(null, true); // not yet initialized, but also not ready
            }
            if (texture instanceof DynamicTexture) {
                try {
                    NativeImage img = ((DynamicTexture) texture).getPixels();
                    if (img != null && (Object) img instanceof NativeImageAccessor ac && ac.skinlayers$isAllocated()) {
                        return new TextureRepsonse(img, false);
                    }
                } catch (Exception ex) {
                    // not backed by an image
                }
                return new TextureRepsonse(null, true); // not yet initialized, but also not ready
            }
             */
            //?}
            // This would work, but hd skins will crash the JVM. Only
            /*
             * try { NativeImage img = new NativeImage(Format.RGBA, 64, 64, true);
             * GlStateManager._bindTexture(texture.getId()); img.downloadTexture(0, false);
             * cache.put(texture, img); return img; }catch(Exception ex) {
             * SkinLayersModBase.LOGGER.
             * error("Error while trying to grab a texture from the GPU.", ex); }
             */
            if (settings != null) {
                settings.setInitialized(false); // initialize as invalid
            }
            SkinLayersModBase.LOGGER.warn("Unable to handle skin " + resourceLocation
                    + ". Potentially a conflict with another mod. (" + texture.getClass().getName() + ")");
            return new TextureRepsonse(null, false);
        } catch (Exception ex) {
            SkinLayersModBase.LOGGER.error("Error while resolving a skin texture.", ex);
            return new TextureRepsonse(null, false);
        }
    }

    private record TextureRepsonse(NativeImage skin, boolean loading) {

    }

    public static boolean setup3dLayers(
            //? if >=1.21.9 {

            net.minecraft.world.entity.Avatar abstractClientPlayerEntity,
            //?} else {

            /*net.minecraft.client.player.AbstractClientPlayer abstractClientPlayerEntity,
             *///?}
            PlayerSettings settings, boolean thinArms) {
        var skinLocation = PlayerUtil.getPlayerSkin(abstractClientPlayerEntity);
        if (skinLocation == null) {
            return false;// this *should* never happen, but just to be sure
        }
        if (skinLocation.equals(settings.getCurrentSkin()) && thinArms == settings.hasThinArms()) { // if they are
            // equal, the skin
            // is processed and
            // either failed or
            // is ready
            return settings.getHeadMesh() != null;
        }
        // Starting here should only run in case the skin has changed by getting
        // loaded/another mod changed the skin
        //? if >= 26.4 {
        var profile = PlayerUtil.getProfile(abstractClientPlayerEntity.getProfile());
        //? } else {
        /*
        GameProfile profile = null;
        */
        //? }
        TextureRepsonse response = getTexture(skinLocation, profile, null);
        if (response == null || response.loading) {
            // Skin is still loading, don't do anything yet
            return false;
        }
        if (response.skin == null || response.skin.getWidth() != 64 || response.skin.getHeight() != 64) { // Skin is null or not a 64x64 skin, hd
            // skins won't work
            settings.setCurrentSkin(skinLocation);
            settings.setThinArms(thinArms);
            settings.clearMeshes();
            return false;
        }
        settings.setLeftLegMesh(SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 4, 12, 4, 0, 48, true, 0f));
        settings.setRightLegMesh(SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 4, 12, 4, 0, 32, true, 0f));
        if (thinArms) {
            settings.setLeftArmMesh(
                    SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 3, 12, 4, 48, 48, true, -2f));
            settings.setRightArmMesh(
                    SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 3, 12, 4, 40, 32, true, -2f));
        } else {
            settings.setLeftArmMesh(
                    SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 4, 12, 4, 48, 48, true, -2));
            settings.setRightArmMesh(
                    SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 4, 12, 4, 40, 32, true, -2));
        }
        settings.setTorsoMesh(SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 8, 12, 4, 16, 32, true, 0));
        settings.setHeadMesh(SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 8, 8, 8, 32, 0, false, 0.6f));
        settings.setCurrentSkin(skinLocation);
        settings.setThinArms(thinArms);
        return true;
    }

    public static boolean setup3dLayers(GameProfile gameprofile, SkullSettings settings) {
        if (gameprofile == null) {
            return false; // no gameprofile
        }
        var playerSkin = PlayerUtil.getPlayerSkin(gameprofile);
        if (playerSkin == null) {
            return false; // no skin
        }
        TextureRepsonse response = SkinUtil.getTexture(playerSkin, gameprofile, settings);
        if (response == null || response.loading) {
            // Skin is still loading, don't do anything yet
            settings.setInitialized(false);
            return false;
        }
        if (response.skin == null || response.skin.getWidth() != 64 || response.skin.getHeight() != 64) {
            return false;
        }
        settings.setupHeadLayers(
                SkinLayersAPI.getMeshHelper().create3DMesh(response.skin, 8, 8, 8, 32, 0, false, 0.6f));
        settings.setInitialized(true);
        return true;
    }

}
