package dev.devce.rocketnautics.client.render.spaceRenderer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.content.orbit.universe.CubePlanet;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.framebuffer.AdvancedFbo;
import foundry.veil.api.client.render.shader.program.ShaderProgram;
import net.minecraft.client.Camera;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import static dev.devce.rocketnautics.client.render.spaceRenderer.UniverseRenderData.FULLSCREEN_VAO;

public class StarRenderer {
    /**
     * @param toBody      direction and distance to the star in world axes, in the universe's units (metres)
     * @param orientation the star's rotation in world axes
     */
    public static void render(CubePlanet planet, boolean isSphere, float sz, float parallaxFactor, Camera camera,
                              Vector3f toBody, Quaternionf orientation, SkyTarget sky) {

        ResourceLocation shaderId = ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "star");
        ResourceLocation fboId = ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "star_fbo");

        RenderSystem.disableCull();
        RenderSystem.disableBlend();

        // Where the star is drawn, in world coordinates: 100 times the planet mesh's parallax position, which keeps the
        // direction and the apparent size. The lens flare is aimed at the same point.
        Vector3f centre = new Vector3f(toBody).mul(parallaxFactor * 100).add(camera.getPosition().toVector3f());

        ShaderProgram shader = VeilRenderSystem.setShader(shaderId);
        if (shader != null && shader.isValid()) {
            AdvancedFbo starFBO = VeilRenderSystem.renderer().getFramebufferManager().getFramebuffer(fboId);

            if (starFBO != null) {
                starFBO.bind(true);
                shader.bind();

                shader.getUniformSafe("shape").setInt(isSphere ? 0 : 1);

                shader.getUniformSafe("rCore").setFloat(100);
                shader.getUniformSafe("rPlasma").setFloat(100*planet.starProperties().radius());

                shader.getUniformSafe("intensity").setFloat(planet.starProperties().intensity());

                shader.getUniformSafe("densityFalloff").setFloat(planet.starProperties().densityFalloff());

                shader.getUniformSafe("color").setVector(planet.starProperties().color());

                Matrix4f transform = new Matrix4f()
                        .translate(centre)
                        .rotate(orientation)
                        .scale(sz);
                Matrix4f invTransform = new Matrix4f(transform).invert();
                shader.getUniformSafe("transform").setMatrix(transform);
                shader.getUniformSafe("invTransform").setMatrix(invTransform);

                shader.getUniformSafe("voxelSz").setFloat(isSphere ? 0 : 16.0f);

                shader.getUniformSafe("numInScatteringPoints").setInt(2);

                GL30.glBindVertexArray(FULLSCREEN_VAO);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                GL30.glBindVertexArray(0);

                ShaderProgram.unbind();

                sky.bindWrite();

                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);

                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);

                ResourceLocation compositeId = ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "composite");
                ShaderProgram composite = VeilRenderSystem.setShader(compositeId);
                if (composite != null && composite.isValid()) {
                    composite.bind();

                    RenderSystem.activeTexture(GL13.GL_TEXTURE0);
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, starFBO.getColorTextureAttachment(0).getId());
                    composite.getUniformSafe("sComposite").setInt(0);

                    composite.getUniformSafe("uResolution").setVector(new Vector2f(sky.width(), sky.height()));

                    GL30.glBindVertexArray(FULLSCREEN_VAO);
                    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
                    GL30.glBindVertexArray(0);

                    ShaderProgram.unbind();
                }

                RenderSystem.disableBlend();
                RenderSystem.depthMask(true);
            }
        }

        // Not planet.getPosition(date, frame): that is the star's position in our orbit's frame, taken as a world
        // position, so the flare sat in the wrong place whenever that frame's origin wasn't near us (in an orbit around
        // the star itself it pointed at the world origin, about 56 degrees off in the client smoke test).
        LensFlareRenderer.enqueue(centre);
    }
}
