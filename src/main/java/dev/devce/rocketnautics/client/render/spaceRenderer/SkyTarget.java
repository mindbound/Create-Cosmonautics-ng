package dev.devce.rocketnautics.client.render.spaceRenderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.devce.rocketnautics.RocketNautics;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.framebuffer.AdvancedFbo;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL30;

/**
 * Where the Modern sky is drawn this frame. Normally the RGBA16F {@code sky_hdr} buffer (with its own depth), so the
 * passes can add up past 1 and {@code sky_tonemap} rolls the result off once into the main target. If that buffer is
 * missing, the main target itself, as before 379.
 */
public record SkyTarget(int fbo, int colorTexture, int depthTexture, int width, int height, boolean hdr) {

    private static final ResourceLocation SKY_HDR = ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "sky_hdr");

    public static SkyTarget main() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        return new SkyTarget(main.frameBufferId, main.getColorTextureId(), main.getDepthTextureId(), main.width, main.height, false);
    }

    /** The HDR sky buffer, or null when Veil has no such framebuffer (or it lacks a depth texture). */
    public static @Nullable SkyTarget hdrBuffer() {
        AdvancedFbo fbo = VeilRenderSystem.renderer().getFramebufferManager().getFramebuffer(SKY_HDR);
        if (fbo == null || !fbo.hasColorAttachment(0) || !fbo.isColorTextureAttachment(0) || !fbo.isDepthTextureAttachment()) return null;
        return new SkyTarget(fbo.getId(), fbo.getColorTextureAttachment(0).getId(), fbo.getDepthTextureAttachment().getId(),
                fbo.getWidth(), fbo.getHeight(), true);
    }

    /** Binds it for drawing, with a viewport covering it. */
    public void bindWrite() {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        RenderSystem.viewport(0, 0, width, height);
    }
}
