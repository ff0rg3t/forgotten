package tech.pain.client.modules.impl.render;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat.DrawMode;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.TriState;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import tech.pain.Pain;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.ModeSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.render.display.base.color.ColorRGBA;

/**
 * BurnChams: предмет в руке горит. Поверх модели второй раз рисуется пламя: текстура с
 * многооктавным шумом, вытянутым вверх, по палитре от тёмного края через цвет огня к белому ядру.
 * Пламя мерцает и поднимается. Режим «Грани» рисует только кайму по краям предмета.
 */
@ModuleAnnotation(
   name = "BurnChams",
   category = Category.RENDER,
   description = "Предмет в руке горит: реалистичное пламя по всему предмету или только по краям"
)
public final class BurnChams extends Module {
   public static final BurnChams INSTANCE = new BurnChams();
   private static final Identifier TEXTURE = Identifier.of("pain", "burn_chams");
   private static final int SIZE = 64;
   /** Предмет, который сейчас рисуется в руке от первого лица; null — рисуется что-то другое. */
   private static ItemStack current;
   private static boolean drawing;
   private static boolean mirrored;
   private static RenderLayer wholeLayer;
   private static RenderLayer edgeLayer;
   private static int textureColor = Integer.MIN_VALUE;
   private final ModeSetting area = new ModeSetting("Горит", "Весь предмет", "Грани", "Всё вместе");
   private final ModeSetting items = new ModeSetting("Предметы", "Любые", "Только оружие и инструменты");
   private final ModeSetting flame = new ModeSetting("Пламя", "Огонь", "Синее", "Тема", "Свой цвет");
   private final ColorSetting custom = new ColorSetting("Цвет пламени", new ColorRGBA(160, 60, 255), () -> this.flame.is("Свой цвет"));
   private final NumberSetting speed = new NumberSetting("Скорость", 1.0F, 0.2F, 4.0F, 0.1F);
   private final NumberSetting scale = new NumberSetting("Размер языков", 1.0F, 0.3F, 3.0F, 0.1F);
   private final NumberSetting flicker = new NumberSetting("Мерцание", 0.6F, 0.0F, 1.0F, 0.05F);
   private final NumberSetting edge = new NumberSetting("Толщина граней", 1.0F, 0.4F, 3.0F, 0.1F, (java.util.function.Supplier<Boolean>)() -> !this.area.is("Весь предмет"));
   private final BooleanSetting offHand = new BooleanSetting("И во второй руке", true);

   private BurnChams() {
   }

   /** Вызывается перед отрисовкой предмета в руке от первого лица и после неё (stack = null). */
   public static void setCurrent(ItemStack stack, boolean mainHand) {
      BurnChams module = INSTANCE;
      if (stack == null || stack.isEmpty() || !module.isEnabled() || !mainHand && !module.offHand.isEnabled()) {
         current = null;
         return;
      }

      if (module.items.is("Только оружие и инструменты") && !(stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES) || stack.isIn(ItemTags.PICKAXES)
         || stack.isIn(ItemTags.SHOVELS) || stack.isIn(ItemTags.HOES))) {
         current = null;
         return;
      }

      current = stack;
   }

   private int flameColor() {
      if (this.flame.is("Синее")) {
         return 0x2A7BFF;
      }

      if (this.flame.is("Тема")) {
         return Pain.getInstance().getThemeManager().getCurrentTheme().getColor().getRGB() & 0xFFFFFF;
      }

      if (this.flame.is("Свой цвет")) {
         return this.custom.getColor().getRGB() & 0xFFFFFF;
      }

      return 0xFF6A12;
   }

   /** Значение шума в узле решётки: детерминированный хэш, чтобы текстура была одной и той же при каждой генерации. */
   private static double lattice(int x, int y, int seed) {
      long h = x * 374761393L + y * 668265263L + seed * 982451653L;
      h = (h ^ h >>> 13) * 1274126177L;
      h ^= h >>> 16;
      return (double)(h & 0xFFFFL) / 65535.0D;
   }

   /** Интерполируемый шум на торе: cellsX × cellsY ячеек на всю текстуру, поэтому стыки совпадают. */
   private static double tileNoise(double u, double v, int cellsX, int cellsY, int seed) {
      double x = u * cellsX;
      double y = v * cellsY;
      int xi = (int)Math.floor(x);
      int yi = (int)Math.floor(y);
      double fx = x - xi;
      double fy = y - yi;
      fx = fx * fx * (3.0D - 2.0D * fx);
      fy = fy * fy * (3.0D - 2.0D * fy);
      int x0 = Math.floorMod(xi, cellsX);
      int x1 = Math.floorMod(xi + 1, cellsX);
      int y0 = Math.floorMod(yi, cellsY);
      int y1 = Math.floorMod(yi + 1, cellsY);
      double a = lattice(x0, y0, seed);
      double b = lattice(x1, y0, seed);
      double c = lattice(x0, y1, seed);
      double d = lattice(x1, y1, seed);
      return (a + (b - a) * fx) * (1.0D - fy) + (c + (d - c) * fx) * fy;
   }

   /** Пламя: три октавы, каждая вытянута вверх (ячеек по x вдвое больше, чем по y) — языки получаются тонкими и высокими. */
   private static float flameDensity(double u, double v) {
      double n = 0.50D * tileNoise(u, v, 8, 4, 1)
         + 0.30D * tileNoise(u, v, 16, 8, 2)
         + 0.20D * tileNoise(u, v, 32, 16, 3);
      return (float)n;
   }

   /** Текстура пламени: тёмный край → цвет огня → белое ядро; аддитивное смешивание, поэтому чёрное не видно. */
   private void ensureTexture() {
      int rgb = this.flameColor();
      if (rgb == textureColor) {
         return;
      }

      textureColor = rgb;
      float cr = (float)(rgb >> 16 & 255) / 255.0F;
      float cg = (float)(rgb >> 8 & 255) / 255.0F;
      float cb = (float)(rgb & 255) / 255.0F;
      NativeImage image = new NativeImage(SIZE, SIZE, false);

      for (int y = 0; y < SIZE; ++y) {
         for (int x = 0; x < SIZE; ++x) {
            float n = flameDensity((double)x / (double)SIZE, (double)y / (double)SIZE);
            // контраст: тонкие языки, а не сплошной туман
            float heat = MathHelper.clamp((n - 0.36F) / 0.42F, 0.0F, 1.0F);
            heat = heat * heat * (3.0F - 2.0F * heat);
            float r;
            float g;
            float b;
            if (heat < 0.55F) {
               // край языка: затемнённый цвет огня, плавно к нему
               float t = heat / 0.55F;
               r = cr * (0.25F + 0.75F * t) * t;
               g = cg * (0.25F + 0.75F * t) * t;
               b = cb * (0.25F + 0.75F * t) * t;
            } else {
               // ядро: от цвета огня к белому
               float t = (heat - 0.55F) / 0.45F;
               r = MathHelper.clamp(cr + (1.0F - cr) * t * 0.85F, 0.0F, 1.0F) * heat;
               g = MathHelper.clamp(cg + (1.0F - cg) * t * 0.85F, 0.0F, 1.0F) * heat;
               b = MathHelper.clamp(cb + (1.0F - cb) * t * 0.85F, 0.0F, 1.0F) * heat;
            }

            image.setColorArgb(x, y, 0xFF000000 | (int)(MathHelper.clamp(r, 0.0F, 1.0F) * 255.0F) << 16 | (int)(MathHelper.clamp(g, 0.0F, 1.0F) * 255.0F) << 8 | (int)(MathHelper.clamp(b, 0.0F, 1.0F) * 255.0F));
         }
      }

      mc.getTextureManager().registerTexture(TEXTURE, new NativeImageBackedTexture(image));
   }

   private static RenderLayer layer(boolean edges) {
      RenderPhase.Texturing texturing = new RenderPhase.Texturing(edges ? "pain_burn_edges_texturing" : "pain_burn_texturing", () -> {
         BurnChams m = INSTANCE;
         float t = (float)(System.currentTimeMillis() % 100000L) / 1000.0F;
         float s = 70.0F / m.scale.getCurrent();
         // мерцание: размер дрожит на двух частотах, амплитуда — от настройки
         float flick = 1.0F + m.flicker.getCurrent() * (0.05F * (float)Math.sin((double)t * 17.0D) + 0.03F * (float)Math.sin((double)t * 31.0D + 1.3D));
         // язык поднимается и слегка гуляет в стороны
         com.mojang.blaze3d.systems.RenderSystem.setTextureMatrix(new Matrix4f()
            .translation((float)Math.sin((double)t * 1.3D) * 0.08F, t * 0.9F * m.speed.getCurrent(), 0.0F)
            .scale(s * flick, s * flick, 1.0F));
         if (edges) {
            // у увеличенной копии оставляем только дальние от камеры стенки — их видно лишь за краем предмета
            GL11.glCullFace(mirrored ? GL11.GL_BACK : GL11.GL_FRONT);
         }
      }, () -> {
         com.mojang.blaze3d.systems.RenderSystem.resetTextureMatrix();
         if (edges) {
            GL11.glCullFace(GL11.GL_BACK);
         }
      });
      return RenderLayer.of(edges ? "pain_burn_edges" : "pain_burn", VertexFormats.POSITION_TEXTURE, DrawMode.QUADS, 1536,
         RenderLayer.MultiPhaseParameters.builder()
            .program(RenderPhase.GLINT_PROGRAM)
            .texture(new RenderPhase.Texture(TEXTURE, TriState.TRUE, false))
            .writeMaskState(RenderPhase.COLOR_MASK)
            .cull(edges ? RenderPhase.ENABLE_CULLING : RenderPhase.DISABLE_CULLING)
            .depthTest(edges ? RenderPhase.LEQUAL_DEPTH_TEST : RenderPhase.EQUAL_DEPTH_TEST)
            .transparency(RenderPhase.GLINT_TRANSPARENCY)
            .texturing(texturing)
            .build(false));
   }

   /** Второй проход по модели предмета — пламя. Вызывается сразу после обычной отрисовки модели. */
   public static void afterItemModel(MatrixStack matrices, VertexConsumerProvider consumers, int[] tints, BakedModel model) {
      if (current == null || drawing || !(consumers instanceof VertexConsumerProvider.Immediate immediate)) {
         return;
      }

      BurnChams module = INSTANCE;
      drawing = true;

      try {
         module.ensureTexture();
         if (wholeLayer == null) {
            wholeLayer = layer(false);
            edgeLayer = layer(true);
         }

         // сам предмет должен уже лежать в кадре, иначе пламени не к чему «прилипнуть»
         immediate.draw();
         if (!module.area.is("Грани")) {
            VertexConsumer consumer = immediate.getBuffer(wholeLayer);
            ItemRenderer.renderBakedItemModel(model, tints, 15728880, OverlayTexture.DEFAULT_UV, matrices, consumer);
            immediate.draw(wholeLayer);
         }

         if (!module.area.is("Весь предмет")) {
            float grow = 1.0F + 0.06F * module.edge.getCurrent();
            matrices.push();
            matrices.translate(0.5F, 0.5F, 0.5F);
            matrices.scale(grow, grow, 1.0F + 0.25F * module.edge.getCurrent());
            matrices.translate(-0.5F, -0.5F, -0.5F);
            // в левой руке модель зеркальная, «лицо» и «изнанка» меняются местами
            mirrored = matrices.peek().getPositionMatrix().determinant() < 0.0F;
            VertexConsumer consumer = immediate.getBuffer(edgeLayer);
            ItemRenderer.renderBakedItemModel(model, tints, 15728880, OverlayTexture.DEFAULT_UV, matrices, consumer);
            immediate.draw(edgeLayer);
            matrices.pop();
         }
      } finally {
         drawing = false;
      }
   }
}
