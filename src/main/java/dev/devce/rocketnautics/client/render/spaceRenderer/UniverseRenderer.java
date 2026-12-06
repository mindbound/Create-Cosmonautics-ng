package dev.devce.rocketnautics.client.render.spaceRenderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.devce.rocketnautics.RocketNautics;
import dev.devce.rocketnautics.client.ClientUniverse;
import dev.devce.rocketnautics.content.orbit.universe.CubePlanet;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.shader.program.ShaderProgram;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.orekit.frames.Frame;
import org.orekit.time.AbsoluteDate;

import java.util.Comparator;
import java.util.List;

import static dev.devce.rocketnautics.client.render.spaceRenderer.UniverseRenderData.FULLSCREEN_VAO;

public class UniverseRenderer {

    /** Extra room around the view cone, for view bobbing and rounding. */
    private static final double CULL_MARGIN = Math.toRadians(2);

    /** Deep space: the universe's axes are the world's, and the star field turns with the (fixed) time of day. */
    public static void render(@Nullable CubePlanet exclude,
                              PoseStack ps,
                              float dTick, float pTick,
                              @Nullable Vector3D pos, @Nullable Frame frame,
                              AbsoluteDate date,
                              Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float angle = mc.level.getTimeOfDay(dTick);
        render(exclude, ps, pTick, pos, frame, date, camera, new Quaternionf(), Axis.XP.rotationDegrees(angle * 360.0f));
    }

    /**
     * Draws the star field and every body of the universe, as seen from {@code pos} in {@code frame}.
     *
     * @param exclude        a body not to draw (the planet we stand on)
     * @param skyRotation    turns the universe's axes into world axes (identity in deep space)
     * @param skyboxRotation how the star field is turned
     */
    public static void render(@Nullable CubePlanet exclude,
                              PoseStack ps,
                              float pTick,
                              @Nullable Vector3D pos, @Nullable Frame frame,
                              AbsoluteDate date,
                              Camera camera,
                              Quaternionf skyRotation, Quaternionf skyboxRotation) {
        assert ClientUniverse.getUniverse() != null;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        RenderTarget main = mc.getMainRenderTarget();
        SkyTarget hdr = SkyTarget.hdrBuffer();
        SkyTarget sky = hdr != null ? hdr : SkyTarget.main();
        if (sky.hdr()) {
            // Start from what is already on screen (the vanilla sky, or anything drawn before us), with empty depth.
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sky.fbo());
            GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, sky.width(), sky.height(),
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            sky.bindWrite();
            RenderSystem.depthMask(true);
            RenderSystem.clearDepth(1.0);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        }

        ps.pushPose();

        SkyboxRenderer.render(ps, camera, 1.0f, skyboxRotation);

        UniverseRenderData.buildVBOs();
        UniverseRenderData.buildVAOs();

        class Planet {
            CubePlanet planet;
            Vector3D pos;
            double distSq;

            Planet(CubePlanet planet, Vector3D pos, double distSq) {
                this.planet = planet;
                this.pos = pos;
                this.distSq = distSq;
            }

            public double getDistSq() { return distSq; }
        }

        List<Planet> planets = ClientUniverse.getUniverse().getPlanets().stream()
                .map(p -> {
                    Vector3D pPos = frame == null ? new Vector3D(0, 0, 0) : p.posInMyFrame(date, pos, frame);
                   return new Planet(p, pPos, pPos.getNormSq());
                })
                .sorted(Comparator.comparing(Planet::getDistSq))
                .toList()
                .reversed();

        boolean isSphere = dev.devce.rocketnautics.RocketConfig.SERVER.planetShape.get() == dev.devce.rocketnautics.RocketConfig.PlanetShape.SPHERE;

        // The cone around the view direction that holds the whole screen, from the projection actually in use (so FOV
        // effects, zoom and the window's shape count): half-angle atan(sqrt(tan²(fovX/2) + tan²(fovY/2))).
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        double tanX = 1.0 / Math.max(1e-6, Math.abs(projection.m00()));
        double tanY = 1.0 / Math.max(1e-6, Math.abs(projection.m11()));
        double viewCone = Math.atan(Math.sqrt(tanX * tanX + tanY * tanY)) + CULL_MARGIN;
        Vector3f forward = new Vector3f(camera.getLookVector());

        for (Planet pl : planets) {
            if (exclude != null && pl.planet.id() == exclude.id()) continue;

            // Skip a body only when all of it (atmosphere, clouds, a star's plasma; a cube's corners) lies outside the
            // view cone. Before 379 this compared the centre's direction with the FOV setting alone and spared bodies
            // nearer than about 22,000 km, so a large body farther than that vanished while its limb was still on
            // screen.
            double dist = Math.sqrt(pl.distSq);
            double reach = reach(pl.planet, isSphere);
            if (dist > reach) {
                Vector3f dir = skyRotation.transform(new Vector3f((float) -pl.pos.getX(), (float) -pl.pos.getY(), (float) -pl.pos.getZ()));
                if (dir.lengthSquared() > 0) {
                    dir.normalize();
                    double offAxis = Math.acos(Mth.clamp(forward.dot(dir), -1.0f, 1.0f));
                    double angularRadius = Math.asin(reach / dist);
                    if (offAxis - angularRadius > viewCone) continue;
                }
            }

            ps.pushPose();
            PlanetRenderer.render(pl.planet, ps, camera, pl.pos, date, frame, pTick, sky, skyRotation);
            ps.popPose();
        }

        LensFlareRenderer.renderQueue(camera, sky);

        if (sky.hdr()) {
            tonemapToMain(sky, main);
        } else {
            // Drawing straight into the main target, the planets wrote its depth at sky distances (20 to 100 blocks)
            // and would hide terrain, ships and entities behind them: only the sky is drawn so far, so clear it.
            main.bindWrite(true);
            RenderSystem.depthMask(true);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        }
        main.bindWrite(true);

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();

        ps.popPose();
    }

    /** How far from its centre a body can draw anything, in the universe's units. */
    static double reach(CubePlanet planet, boolean isSphere) {
        double shell = 1.016; // clouds at 1.015 R, the night-side shell at 1.016 R
        if (planet.extras().star() && planet.starProperties() != null) shell = Math.max(shell, planet.starProperties().radius());
        if (planet.atmosphere() != null) shell = Math.max(shell, planet.atmosphere().radius());
        return planet.radius() * shell * (isSphere ? 1.0 : Math.sqrt(3.0));
    }

    /** Writes the HDR sky to the main target through {@code sky_tonemap}, replacing what was there (it was copied in). */
    private static void tonemapToMain(SkyTarget sky, RenderTarget main) {
        main.bindWrite(true);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);

        ResourceLocation tonemapId = ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "sky_tonemap");
        ShaderProgram tonemap = VeilRenderSystem.setShader(tonemapId);
        if (tonemap != null && tonemap.isValid()) {
            tonemap.bind();
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            // Through GlStateManager, so its record of the bound texture stays true for vanilla's next draw.
            GlStateManager._bindTexture(sky.colorTexture());
            tonemap.getUniformSafe("sSky").setInt(0);

            GL30.glBindVertexArray(FULLSCREEN_VAO);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            GL30.glBindVertexArray(0);

            ShaderProgram.unbind();
        } else {
            // No tonemap program: copy as is, clipped like the 8-bit target always did.
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, sky.fbo());
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, sky.width(), sky.height(), 0, 0, main.width, main.height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        }
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
    }
}
