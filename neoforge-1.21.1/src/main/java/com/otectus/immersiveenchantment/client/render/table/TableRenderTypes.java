package com.otectus.immersiveenchantment.client.render.table;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import javax.annotation.Nullable;
import java.io.IOException;
import java.lang.reflect.Method;

/**
 * Depth-tested render types and optional CoreShader registration for the Living Grimoire world scene and item
 * reaction glow. Degrades cleanly to vanilla emissive shaders if a shader pack is active or the custom shader fails.
 */
public final class TableRenderTypes extends RenderStateShard {
    public static final ResourceLocation TABLE_OVERLAY_TEX = ImmersiveEnchantment.id("textures/table/table_overlay.png");
    public static final ResourceLocation GRIMOIRE_PAGES_TEX = ImmersiveEnchantment.id("textures/table/grimoire_pages.png");
    public static final ResourceLocation RUNE_ATLAS_TEX = ImmersiveEnchantment.id("textures/table/rune_atlas.png");

    @Nullable private static ShaderInstance itemReactionShader;
    private static boolean irisChecked;
    @Nullable private static Method irisActiveMethod;
    @Nullable private static Object irisInstance;

    private static final ShaderStateShard BASE_POS_TEX_COLOR_SHADER =
            new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);

    private static final ShaderStateShard ITEM_REACTION_SHADER = new ShaderStateShard(() ->
            itemReactionShader != null && !isShaderPackInUse()
                    ? itemReactionShader
                    : net.minecraft.client.renderer.GameRenderer.getPositionTexColorShader());

    /** Translucent depth-tested untextured world glow (tracks, extruded runes, contacts, hold ribbons, chord links). */
    public static final RenderType WORLD_GLOW = RenderType.create(
            "ie_table_glow",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            2048,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLayeringState(POLYGON_OFFSET_LAYERING)
                    .createCompositeState(false));

    /** Solid depth-writing untextured geometry for crisp rune sidewalls and dark under-edges. */
    public static final RenderType WORLD_SOLID_COLOR = RenderType.create(
            "ie_table_solid_color",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            1024,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false));

    /** Depth-tested silhouette-matched item tint pass (uses CoreShader when available, falls back cleanly). */
    public static RenderType itemReaction(ResourceLocation texture) {
        return RenderType.create(
                "ie_item_reaction_" + texture.getPath(),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                1024,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(ITEM_REACTION_SHADER)
                        .setTextureState(new TextureStateShard(texture, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(POLYGON_OFFSET_LAYERING)
                        .createCompositeState(false));
    }

    /** Base un-tinted offscreen texture blit for single-draw custom item renderers. */
    public static RenderType offscreenBase(int glTextureId) {
        return RenderType.create(
                "ie_custom_item_base",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(BASE_POS_TEX_COLOR_SHADER)
                        .setTextureState(new EmptyTextureStateShard(
                                () -> com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, glTextureId),
                                () -> {}))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(false));
    }

    /** Custom-renderer offscreen texture blit pass with alpha cutout and reaction tint. */
    public static RenderType offscreenComposite(int glTextureId) {
        return RenderType.create(
                "ie_custom_item_composite",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(ITEM_REACTION_SHADER)
                        .setTextureState(new EmptyTextureStateShard(
                                () -> com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, glTextureId),
                                () -> {}))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(POLYGON_OFFSET_LAYERING)
                        .createCompositeState(false));
    }

    public static void registerShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(), ImmersiveEnchantment.id("item_reaction"), DefaultVertexFormat.POSITION_TEX_COLOR),
                    shader -> itemReactionShader = shader);
        } catch (IOException e) {
            ImmersiveEnchantment.LOGGER.warn("Could not load item_reaction core shader; falling back to vanilla shader: {}", e.getMessage());
            itemReactionShader = null;
        }
    }

    public static boolean hasCustomShader() {
        return itemReactionShader != null && !isShaderPackInUse();
    }

    public static boolean isShaderPackInUse() {
        if (!irisChecked) {
            irisChecked = true;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisInstance = api.getMethod("getInstance").invoke(null);
                irisActiveMethod = api.getMethod("isShaderPackInUse");
            } catch (Throwable ignored) {
                irisInstance = null;
                irisActiveMethod = null;
            }
        }
        if (irisInstance == null || irisActiveMethod == null) return false;
        try {
            return Boolean.TRUE.equals(irisActiveMethod.invoke(irisInstance));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private TableRenderTypes(String name, Runnable setup, Runnable clear) {
        super(name, setup, clear);
    }
}
