package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat.DrawMode;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import tech.pain.base.events.impl.render.EventFog;
import tech.pain.base.events.impl.render.EventRender3D;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.render.display.base.color.ColorRGBA;

import java.util.Random;
import java.util.function.Supplier;

/**
 * Dreamcore: пастельная дымка в мире и парящие в воздухе глаза с облаками.
 * Всё рисуется в 3D — объекты висят в мире, их перекрывают блоки, и они тускнеют вдали.
 */
@ModuleAnnotation(
   name = "Dreamcore",
   category = Category.RENDER,
   description = "Сонная атмосфера: пастельная дымка, парящие в мире глаза и облака"
)
public final class Dreamcore extends Module {
   public static final Dreamcore INSTANCE = new Dreamcore();
   private final NumberSetting intensity = new NumberSetting("Интенсивность", 0.6F, 0.0F, 1.0F, 0.05F);
   private final ColorSetting warm = new ColorSetting("Тёплый акцент", new ColorRGBA(255, 186, 210));
   private final ColorSetting cold = new ColorSetting("Холодный акцент", new ColorRGBA(168, 208, 255));
   private final BooleanSetting haze = new BooleanSetting("Дымка в мире", true);
   private final NumberSetting fogDistance = new NumberSetting("Дальность тумана", 55.0F, 10.0F, 160.0F, 5.0F, (Supplier<Boolean>) () -> this.haze.isEnabled());
   private final BooleanSetting eyes = new BooleanSetting("Парящие глаза", true);
   private final NumberSetting eyeCount = new NumberSetting("Количество глаз", 10.0F, 0.0F, 40.0F, 1.0F, (Supplier<Boolean>) () -> this.eyes.isEnabled());
   private final NumberSetting eyeSize = new NumberSetting("Размер глаз", 1.0F, 0.2F, 3.0F, 0.1F, (Supplier<Boolean>) () -> this.eyes.isEnabled());
   private final BooleanSetting clouds = new BooleanSetting("Парящие облака", true);
   private final NumberSetting cloudCount = new NumberSetting("Количество облаков", 5.0F, 0.0F, 20.0F, 1.0F, (Supplier<Boolean>) () -> this.clouds.isEnabled());
   private final NumberSetting cloudSize = new NumberSetting("Размер облаков", 12.0F, 4.0F, 40.0F, 1.0F, (Supplier<Boolean>) () -> this.clouds.isEnabled());
   private final Random rnd = new Random(20240713L);

   private Dreamcore() {
   }

   /** Мягкая пастельная дымка: туман съедает дальний план, как в выцветшем сне. */
   @EventTarget
   public void onFog(EventFog event) {
      if (!this.haze.isEnabled()) {
         return;
      }
      float t = System.currentTimeMillis() / 1000.0F;
      float breath = 0.5F + 0.5F * (float) Math.sin(t * 0.5F);
      ColorRGBA fog = this.warm.getColor(1.0F).mix(this.cold.getColor(1.0F), breath);
      int alpha = (int) (this.intensity.getCurrent() * 110.0F);
      fog = new ColorRGBA(fog.getRed(), fog.getGreen(), fog.getBlue(), alpha);
      event.setColor(fog.getRGB());
      event.setDistance(this.fogDistance.getCurrent() * (0.85F + 0.15F * breath));
      event.setCancelled(true);
   }

   /** Глаза и облака висят в мире: их перекрывают блоки, они тускнеют вдали и слегка покачиваются. */
   @EventTarget
   public void onRender3D(EventRender3D event) {
      if (mc.player == null || mc.world == null) {
         return;
      }
      MatrixStack matrices = event.getMatrix();
      Matrix4f matrix = matrices.peek().getPositionMatrix();
      float time = System.currentTimeMillis() / 1000.0F;
      Vec3d cam = mc.gameRenderer.getCamera().getPos();
      float yaw = mc.gameRenderer.getCamera().getYaw();
      float pitch = mc.gameRenderer.getCamera().getPitch();
      Vec3d forward = Vec3d.fromPolar(pitch, yaw);
      Vec3d right = new Vec3d(0.0, 1.0, 0.0).crossProduct(forward).normalize();
      Vec3d up = forward.crossProduct(right).normalize();
      double px = mc.player.getX();
      double py = mc.player.getY();
      double pz = mc.player.getZ();

      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.enableDepthTest();
      RenderSystem.depthMask(false);
      RenderSystem.disableCull();
      RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
      // вся геометрия кадра в одном буфере: один draw call вместо десятков
      BufferBuilder builder = Tessellator.getInstance().begin(DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

      int eyeTotal = (int) this.eyeCount.getCurrent();
      for (int i = 0; i < eyeTotal; i++) {
         double angle = i * 2.399963 + this.rnd.nextDouble() * 0.4;
         double dist = 8.0 + this.rnd.nextDouble() * 24.0;
         double x = px + Math.cos(angle) * dist;
         double z = pz + Math.sin(angle) * dist;
         double y = py + 5.0 + this.rnd.nextDouble() * 12.0 + Math.sin(time * 0.6 + i) * 0.5;
         double size = (0.6 + this.rnd.nextDouble() * 0.8) * this.eyeSize.getCurrent();
         float fade = this.fadeAt(dist);
         if (fade <= 0.02F) {
            continue;
         }
         this.drawEye(builder, matrix, cam, right, up, x, y, z, size, fade);
      }

      int cloudTotal = (int) this.cloudCount.getCurrent();
      for (int i = 0; i < cloudTotal; i++) {
         double angle = i * 2.399963 + this.rnd.nextDouble() * 0.6;
         double dist = 24.0 + this.rnd.nextDouble() * 36.0;
         double x = px + Math.cos(angle) * dist;
         double z = pz + Math.sin(angle) * dist;
         double y = py + 24.0 + this.rnd.nextDouble() * 20.0 + Math.sin(time * 0.25 + i) * 0.4;
         double size = this.cloudSize.getCurrent() * (0.7 + this.rnd.nextDouble() * 0.6);
         float fade = this.fadeAt(dist) * 0.5F;
         if (fade <= 0.02F) {
            continue;
         }
         this.drawCloud(builder, matrix, cam, right, up, x, y, z, size, fade);
      }

      BufferRenderer.drawWithGlobalProgram(builder.end());
      RenderSystem.depthMask(true);
      RenderSystem.enableCull();
      RenderSystem.disableBlend();
   }

   /** Чем дальше объект, тем бледнее он: как в выцветшей фотографии. */
   private float fadeAt(double dist) {
      double d = Math.max(0.0, dist - 6.0);
      return (float) Math.max(0.0, 1.0 - d / 70.0);
   }

   private void drawEye(BufferBuilder builder, Matrix4f matrix, Vec3d cam, Vec3d right, Vec3d up, double x, double y, double z, double size, float fade) {
      double rx = size * 1.7;
      double ry = size * 1.05;
      // белок
      this.circle(builder, matrix, cam, right, up, x, y, z, rx, ry, 28, new ColorRGBA(246, 244, 255, (int) (205.0F * fade)));
      // зрачок
      double pupil = size * 0.45;
      this.circle(builder, matrix, cam, right, up, x, y, z, pupil, pupil, 18, new ColorRGBA(70, 95, 140, (int) (215.0F * fade)));
      // блик
      this.circle(builder, matrix, cam, right, up, x - right.x * pupil * 0.35 - up.x * pupil * 0.35,
            y - right.y * pupil * 0.35 - up.y * pupil * 0.35,
            z - right.z * pupil * 0.35 - up.z * pupil * 0.35,
            pupil * 0.35, pupil * 0.35, 10, new ColorRGBA(255, 255, 255, (int) (230.0F * fade)));
   }

   private void drawCloud(BufferBuilder builder, Matrix4f matrix, Vec3d cam, Vec3d right, Vec3d up, double x, double y, double z, double size, float fade) {
      ColorRGBA tint = new ColorRGBA(255, 250, 252, (int) (36.0F * fade));
      // три наложенных эллипса дают облако
      this.circle(builder, matrix, cam, right, up, x - size * 0.28, y, z, size * 0.42, size * 0.30, 20, tint);
      this.circle(builder, matrix, cam, right, up, x + size * 0.05, y + size * 0.05, z, size * 0.52, size * 0.38, 20, tint);
      this.circle(builder, matrix, cam, right, up, x + size * 0.38, y, z, size * 0.34, size * 0.24, 20, tint);
   }

   /** Круглая заливка треугольным веером, плоскость всегда смотрит на камеру. */
   private void circle(BufferBuilder builder, Matrix4f matrix, Vec3d cam, Vec3d right, Vec3d up, double x, double y, double z,
                      double rx, double ry, int segments, ColorRGBA color) {
      int argb = color.getRGB();
      for (int i = 0; i < segments; i++) {
         double a0 = Math.PI * 2.0 * i / segments;
         double a1 = Math.PI * 2.0 * (i + 1) / segments;
         double ox0 = Math.cos(a0) * rx;
         double oy0 = Math.sin(a0) * ry;
         double ox1 = Math.cos(a1) * rx;
         double oy1 = Math.sin(a1) * ry;
         builder.vertex(matrix, (float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z)).color(argb);
         builder.vertex(matrix, (float) (x - cam.x + right.x * ox0 + up.x * oy0), (float) (y - cam.y + right.y * ox0 + up.y * oy0), (float) (z - cam.z + right.z * ox0 + up.z * oy0)).color(argb);
         builder.vertex(matrix, (float) (x - cam.x + right.x * ox1 + up.x * oy1), (float) (y - cam.y + right.y * ox1 + up.y * oy1), (float) (z - cam.z + right.z * ox1 + up.z * oy1)).color(argb);
      }
   }
}
