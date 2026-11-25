package tech.pain.client.hud;

import net.minecraft.client.util.math.MatrixStack;
import tech.pain.Pain;
import tech.pain.base.theme.Theme;
import tech.pain.client.modules.impl.render.Interface;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.Gradient;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Единая точка стиля HUD. Classic — старый вид 1:1 (серый блюр), Modern — новый дизайн:
 * тёмные панели с мягкой тенью и градиентной акцент-полосой цвета темы.
 */
public final class HudStyle {
   private HudStyle() {
   }

   public static boolean isModern() {
      return Interface.INSTANCE != null && Interface.INSTANCE.style.is("Modern");
   }

   /** Раскладка «Cool» — общая для стилей Cool и Liquid Glass, отличается только материал панелей. */
   public static boolean isRock() {
      return Interface.INSTANCE != null && (Interface.INSTANCE.style.is("Cool") || Interface.INSTANCE.style.is("Liquid Glass") || isGlance() || isAurora() || isDarkAlpha() || isMaximized() || isTest() || isTestX());
   }

   /** Glance Glass: раскладка Liquid Glass, но материал всегда глянцевый и в цветах Liquid Tabs. */
   public static boolean isGlance() {
      return Interface.INSTANCE != null && Interface.INSTANCE.style.is("Glance Glass");
   }

    /** Aurora: холодное индиго-стекло с мягким верхним сиянием и цветным кантом. */
    public static boolean isAurora() {
      return Interface.INSTANCE != null && Interface.INSTANCE.style.is("Aurora");
    }

    /** Dark Alpha: плоский тёмный HUD в том же ключе, что и ClickGUI Dark Alpha. */
    public static boolean isDarkAlpha() {
      return Interface.INSTANCE != null && Interface.INSTANCE.style.is("Dark Alpha");
    }


   /** Цвета Aurora едины для HUD, логотипа и Aurora Tabs. */
   public static ColorRGBA aurora1(float alpha) {
      float time = (float)(System.currentTimeMillis() % 600000L) / 1000.0F;
      return ColorRGBA.fromHSB(time * 0.035F % 1.0F, 0.62F, 1.0F).withAlpha(255.0F * alpha);
   }

   public static ColorRGBA aurora2(float alpha) {
      float time = (float)(System.currentTimeMillis() % 600000L) / 1000.0F;
      return ColorRGBA.fromHSB((time * 0.035F + 0.3F) % 1.0F, 0.62F, 1.0F).withAlpha(255.0F * alpha);
   }

   /** Акцентный цвет иконок HUD: в Aurora переливается, в остальных стилях — цвет темы. */
   public static ColorRGBA accent() {
      return isAurora() ? aurora1(1.0F) : Pain.getInstance().getThemeManager().getCurrentTheme().getColor();
   }

   public static ColorRGBA accent2() {
      return isAurora() ? aurora2(1.0F) : Pain.getInstance().getThemeManager().getCurrentTheme().getSecondColor();
   }

   /** Стиль «Test»: чёрная жидкая панель — скругление как у Cool, но край и блик перетекают волнами. */
   public static boolean isTest() {
      return Interface.INSTANCE != null && Interface.INSTANCE.style.is("Test");
   }

   /** TestX: sci-fi панель — индиго-градиент, техно-сетка и бегущий сканер (как ClickGUI TestX). */
   public static boolean isTestX() {
      return Interface.INSTANCE != null && Interface.INSTANCE.style.is("TestX");
   }

   /**
    * TestX-материал: матовый индиго-градиент, тонкая сетка, подсвеченная верхняя кромка,
    * пробегающий сканирующий луч и угловые маркеры на крупных панелях.
    */
   public static void testXPanel(MatrixStack matrices, float x, float y, float width, float height, float alpha) {
      if (alpha <= 0.01F || width <= 0.0F || height <= 0.0F) {
         return;
      }

      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
      BorderRadius radius = BorderRadius.all(Math.min(1.0F, height / 2.0F));
      float inset = Math.min(2.0F, Math.min(width, height) * 0.15F);
      ColorRGBA clear = new ColorRGBA(255, 255, 255, 0);

      DrawUtil.drawShadow(matrices, x, y, width, height, 9.0F, radius, new ColorRGBA(0, 0, 0, 110.0F * alpha));
      ColorRGBA top = new ColorRGBA(25, 20, 45, 246.0F * alpha);
      ColorRGBA bottom = new ColorRGBA(9, 13, 24, 246.0F * alpha);
      ColorRGBA right = new ColorRGBA(12, 25, 40, 246.0F * alpha);
      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, Gradient.of(top, bottom, right, bottom));

      // техно-сетка внутри панели
      if (height >= 9.0F) {
         ColorRGBA grid = new ColorRGBA(190, 210, 255, 18.0F * alpha);
         for (float gy = y + 5.5F; gy < y + height - 1.5F; gy += 6.0F) {
            DrawUtil.drawRect(matrices, x + inset, gy, width - inset * 2.0F, 0.5F, grid);
         }
         if (width >= 24.0F) {
            for (float gx = x + inset + 12.0F; gx < x + width - inset - 1.0F; gx += 16.0F) {
               DrawUtil.drawRect(matrices, gx, y + 2.0F, 0.5F, height - 4.0F, grid);
            }
         }
      }

      // пробегающий вертикальный сканер
      float bandW = Math.max(6.0F, Math.min(16.0F, width * 0.3F));
      float travel = Math.max(1.0F, width - inset * 2.0F + bandW);
      float phase = (float)(System.currentTimeMillis() % 2400L) / 2400.0F;
      float bandX = x + inset - bandW + travel * phase;
      float left = Math.max(x + inset, bandX);
      float rightEdge = Math.min(x + width - inset, bandX + bandW);
      if (rightEdge > left) {
         ColorRGBA beam = theme.getColor().withAlpha(60.0F * alpha);
         DrawUtil.drawRoundedRect(matrices, left, y + 1.0F, rightEdge - left, height - 2.0F,
               BorderRadius.ZERO, Gradient.of(clear, clear, beam, beam));
      }

      // подсвеченная верхняя кромка цветом темы
      ColorRGBA c1 = theme.getColor().withAlpha(235.0F * alpha);
      ColorRGBA c2 = theme.getSecondColor().withAlpha(190.0F * alpha);
      DrawUtil.drawRoundedRect(matrices, x + inset, y + 0.6F, width - inset * 2.0F, 1.4F,
            BorderRadius.top(radius.topLeftRadius(), radius.topRightRadius()), Gradient.of(c1, c2, c1, c2));

      if (height >= 18.0F) {
         // угловые маркеры на крупных панелях
         ColorRGBA frame = theme.getColor().withAlpha(255.0F * alpha);
         float corner = Math.min(8.0F, Math.min(width, height) * 0.10F);
         DrawUtil.drawRect(matrices, x + 1.5F, y + 1.5F, corner, 1.2F, frame);
         DrawUtil.drawRect(matrices, x + 1.5F, y + 1.5F, 1.2F, corner, frame);
         DrawUtil.drawRect(matrices, x + width - corner - 1.5F, y + 1.5F, corner, 1.2F, frame);
         DrawUtil.drawRect(matrices, x + width - 2.7F, y + 1.5F, 1.2F, corner, frame);
         DrawUtil.drawRect(matrices, x + 1.5F, y + height - 2.7F, corner, 1.2F, frame);
         DrawUtil.drawRect(matrices, x + 1.5F, y + height - corner - 1.5F, 1.2F, corner, frame);
         DrawUtil.drawRect(matrices, x + width - corner - 1.5F, y + height - 2.7F, corner, 1.2F, frame);
         DrawUtil.drawRect(matrices, x + width - 2.7F, y + height - corner - 1.5F, 1.2F, corner, frame);
      } else {
         DrawUtil.drawRoundedBorder(matrices, x, y, width, height, 0.5F, radius, theme.getColor().withAlpha(95.0F * alpha));
      }
   }

   public static boolean isMaximized() {
      return Interface.INSTANCE != null && Interface.INSTANCE.style.is("Maximized");
   }

   /**
    * Maximized: непрозрачная чёрная панель. Глубокий вертикальный градиент, светящаяся полоса темы
    * слева, мягкое цветное свечение вокруг, которое медленно дышит, и один плавный блик раз в несколько секунд.
    */
   public static void maximizedPanel(MatrixStack matrices, float x, float y, float width, float height, float alpha) {
      float t = (float)(System.currentTimeMillis() % 100000L) / 1000.0F;
      float r = Math.min(6.0F, height / 2.0F);
      BorderRadius radius = BorderRadius.all(r);
      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
      ColorRGBA c1 = theme.getColor();
      ColorRGBA c2 = theme.getSecondColor();
      ColorRGBA clear = new ColorRGBA(255, 255, 255, 0);
      float breath = 0.5F + 0.5F * (float)Math.sin((double)t * 1.6D);

      // тень под панелью и мягкое свечение темы вокруг
      DrawUtil.drawShadow(matrices, x, y + 2.0F, width, height, 18.0F, radius, new ColorRGBA(0, 0, 0, 200.0F * alpha));
      DrawUtil.drawShadow(matrices, x, y, width, height, 20.0F, radius, c1.withAlpha((14.0F + 12.0F * breath) * alpha));

      // глубокий чёрный: сверху чуть светлее, книзу в ноль
      ColorRGBA top = new ColorRGBA(16, 16, 20, 255.0F * alpha);
      ColorRGBA bottom = new ColorRGBA(3, 3, 5, 255.0F * alpha);
      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, Gradient.of(top, bottom, top, bottom));

      // тонкий светлый кант сверху внутри
      DrawUtil.drawRect(matrices, x + r, y + 0.6F, width - 2.0F * r, 0.6F, new ColorRGBA(255, 255, 255, 18.0F * alpha));

      // полоса темы слева со свечением
      if (height > 6.0F) {
         float bx = x + 1.6F;
         float by = y + Math.max(3.0F, r * 0.6F);
         float bh = height - 2.0F * (by - y);
         DrawUtil.drawShadow(matrices, bx, by, 2.0F, bh, 6.0F, BorderRadius.all(1.0F), c1.withAlpha((90.0F + 60.0F * breath) * alpha));
         DrawUtil.drawRoundedRect(matrices, bx, by, 2.0F, bh, BorderRadius.all(1.0F), Gradient.of(c1.withAlpha(255.0F * alpha), c2.withAlpha(255.0F * alpha), c1.withAlpha(255.0F * alpha), c2.withAlpha(255.0F * alpha)));
      }

      // один мягкий блик проходит раз в 5 секунд, остальное время панель спокойна
      float cycle = (t % 5.0F) / 1.6F;
      if (cycle < 1.0F) {
         float bandW = Math.max(14.0F, width * 0.35F);
         float bandC = x - bandW + cycle * (width + 2.0F * bandW);
         drawBand(matrices, x, y, width, height, bandC, bandW, clear, new ColorRGBA(255, 255, 255, 9.0F * alpha));
      }

      DrawUtil.drawRoundedBorder(matrices, x, y, width, height, -0.5F, radius, new ColorRGBA(255, 255, 255, 16.0F * alpha));
   }

   /** Полоса блика внутри прямоугольника: плавно разгорается и гаснет, не выходя за края. */
   private static void drawBand(MatrixStack matrices, float x, float y, float width, float height, float center, float bandW, ColorRGBA clear, ColorRGBA peak) {
      float left = Math.max(x, center - bandW / 2.0F);
      float right = Math.min(x + width, center + bandW / 2.0F);
      if (right <= left) {
         return;
      }

      float mid = Math.max(left, Math.min(right, center));
      if (mid > left) {
         DrawUtil.drawRoundedRect(matrices, left, y, mid - left, height, BorderRadius.ZERO, Gradient.of(clear, clear, peak, peak));
      }

      if (right > mid) {
         DrawUtil.drawRoundedRect(matrices, mid, y, right - mid, height, BorderRadius.ZERO, Gradient.of(peak, peak, clear, clear));
      }
   }

   public static boolean isGlass() {
      return Interface.INSTANCE != null && Interface.INSTANCE.style.is("Liquid Glass");
   }

    /** Dark Alpha: та же плоская заливка, что и у ClickGUI — без блюра, теней и свечения. */
    public static void darkAlphaPanel(MatrixStack matrices, float x, float y, float width, float height, BorderRadius radius, float alpha) {
      if (alpha <= 0.01F || width <= 0.0F || height <= 0.0F) {
         return;
      }

      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(14, 15, 18, 214.0F * alpha));
      DrawUtil.drawRoundedBorder(matrices, x, y, width, height, -0.5F, radius, new ColorRGBA(96, 100, 110, 95.0F * alpha));
    }

    /** Aurora: материал HUD в той же холодной индиго-палитре, что и Aurora Tabs. */
   public static void auroraPanel(MatrixStack matrices, float x, float y, float width, float height, BorderRadius radius, float alpha, boolean blur) {
      if (alpha <= 0.01F || width <= 0.0F || height <= 0.0F) {
         return;
      }

      float time = (float)(System.currentTimeMillis() % 600000L) / 1000.0F;
      float hue = time * 0.035F % 1.0F;
      float sweep = 0.5F + 0.5F * (float)Math.sin(time * 0.9F + x * 0.01F);
      float breathe = 0.5F + 0.5F * (float)Math.sin(time * 1.35F + y * 0.02F);
      ColorRGBA aurora1 = ColorRGBA.fromHSB(hue, 0.62F, 1.0F).withAlpha(255.0F * alpha);
      ColorRGBA aurora2 = ColorRGBA.fromHSB((hue + 0.3F) % 1.0F, 0.62F, 1.0F).withAlpha(255.0F * alpha);
      ColorRGBA clear = new ColorRGBA(255, 255, 255, 0);
      float inset = Math.min(2.0F, Math.min(width, height) * 0.12F);

      DrawUtil.drawShadow(matrices, x, y + 1.5F, width, height, 12.0F + 5.0F * breathe, radius, new ColorRGBA(0, 0, 0, 125.0F * alpha));
      DrawUtil.drawShadow(matrices, x, y, width, height, 9.0F + 6.0F * breathe, radius, aurora1.withAlpha(24.0F * alpha * (0.4F + 0.6F * breathe)));
      if (blur) {
         DrawUtil.drawBlur(matrices, x, y, width, height, 5.0F, radius, new ColorRGBA(255, 255, 255, 255.0F * alpha));
      }

      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(16, 15, 34, 226.0F * alpha));
      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, Gradient.of(new ColorRGBA(28, 28, 52, 54.0F * alpha), new ColorRGBA(7, 7, 16, 26.0F * alpha), new ColorRGBA(20, 22, 46, 45.0F * alpha), new ColorRGBA(7, 7, 16, 26.0F * alpha)));

      float bandH = Math.min(height * 0.45F, 11.0F);
      DrawUtil.drawRoundedRect(matrices, x + inset, y + 0.7F, width - inset * 2.0F, bandH, BorderRadius.top(radius.topLeftRadius(), radius.topRightRadius()), Gradient.of(aurora1.withAlpha(38.0F * alpha), clear, aurora2.withAlpha(30.0F * alpha), clear));
      // вторая волна сияния чуть ниже — «переливается» независимо от первой
      float wave = (float)Math.sin(time * 1.6F + x * 0.04F) * 1.4F;
      DrawUtil.drawRoundedRect(matrices, x + inset, y + 2.4F + wave, width - inset * 2.0F, 1.1F, BorderRadius.all(0.55F), Gradient.of(clear, aurora2.withAlpha(26.0F * alpha), aurora1.withAlpha(34.0F * alpha), clear));
      float wave2 = (float)Math.cos(time * 1.15F + width * 0.03F) * 1.2F;
      DrawUtil.drawRoundedRect(matrices, x + inset, y + 5.2F + wave2, width - inset * 2.0F, 0.7F, BorderRadius.all(0.35F), Gradient.of(aurora1.withAlpha(20.0F * alpha), clear, aurora2.withAlpha(24.0F * alpha), clear));

      // цветное свечение в нижних углах, медленно дышит
      DrawUtil.drawShadow(matrices, x + inset, y + height - bandH * 0.6F, width * 0.45F, bandH * 0.6F, 8.0F, BorderRadius.all(2.0F), aurora1.withAlpha(18.0F * alpha * breathe));
      DrawUtil.drawShadow(matrices, x + width * 0.55F - inset, y + height - bandH * 0.6F, width * 0.45F, bandH * 0.6F, 8.0F, BorderRadius.all(2.0F), aurora2.withAlpha(16.0F * alpha * (1.0F - breathe)));

      // бегущая искра по верхней кромке
      float sparkW = Math.max(10.0F, width * 0.28F);
      float sparkX = x + inset + (width - inset * 2.0F - sparkW) * sweep;
      DrawUtil.drawShadow(matrices, sparkX, y - 0.5F, sparkW, 2.0F, 6.0F, BorderRadius.all(1.0F), aurora1.withAlpha(80.0F * alpha));
      DrawUtil.drawRoundedRect(matrices, sparkX, y + 0.4F, sparkW, 0.8F, BorderRadius.all(0.4F), Gradient.of(clear, clear, aurora1.withAlpha(210.0F * alpha), aurora2.withAlpha(130.0F * alpha)));

      // мелкие мерцающие точки-звёзды внутри панели
      if (width > 26.0F && height > 10.0F) {
         for (int i = 0; i < 3; i++) {
            float tw = 0.5F + 0.5F * (float)Math.sin(time * (1.1F + i * 0.37F) + i * 2.1F);
            float sx = x + inset + (width - inset * 2.0F) * (0.5F + 0.5F * (float)Math.sin(time * (0.33F + i * 0.11F) + i * 1.9F));
            float sy = y + 3.0F + (height - 6.0F) * (0.5F + 0.5F * (float)Math.cos(time * (0.41F + i * 0.13F) + i * 1.3F));
            ColorRGBA dot = (i % 2 == 0 ? aurora1 : aurora2).withAlpha((46.0F + 54.0F * tw) * alpha);
            DrawUtil.drawRoundedRect(matrices, sx, sy, 1.2F, 1.2F, BorderRadius.all(0.6F), dot);
         }
      }

      if (height > 8.0F) {
         float lowH = Math.min(height * 0.25F, 4.0F);
         DrawUtil.drawRoundedRect(matrices, x + inset, y + height - lowH - 0.6F, width - inset * 2.0F, lowH, BorderRadius.bottom(radius.bottomLeftRadius(), radius.bottomRightRadius()), Gradient.of(clear, new ColorRGBA(255, 255, 255, 22.0F * alpha), clear, new ColorRGBA(255, 255, 255, 8.0F * alpha)));
         // блик снизу переливается в такт сиянию
         float lowSparkW = Math.max(8.0F, width * 0.22F);
         float lowSparkX = x + inset + (width - inset * 2.0F - lowSparkW) * (1.0F - sweep);
         DrawUtil.drawRoundedRect(matrices, lowSparkX, y + height - 1.2F, lowSparkW, 0.6F, BorderRadius.all(0.3F), Gradient.of(clear, aurora2.withAlpha(120.0F * alpha), aurora1.withAlpha(90.0F * alpha), clear));
      }

      DrawUtil.drawRoundedBorder(matrices, x, y, width, height, 0.5F, radius, new ColorRGBA(255, 255, 255, 78.0F * alpha));
      DrawUtil.drawRoundedBorder(matrices, x, y, width, height, -0.4F, radius, aurora2.withAlpha((34.0F + 18.0F * breathe) * alpha));
   }

   /**
    * Glance Glass: глянцевое стекло в цветах окон Liquid Tabs — холодная тёмная заливка,
    * яркий блик у верхней кромки, отсвет снизу и белый кант.
    */
   public static void glancePanel(MatrixStack matrices, float x, float y, float width, float height, BorderRadius radius, float alpha, boolean blur) {
      if (alpha <= 0.01F || width <= 0.0F || height <= 0.0F) {
         return;
      }

      DrawUtil.drawShadow(matrices, x, y, width, height, 10.0F, radius, new ColorRGBA(0, 0, 0, 70.0F * alpha));
      if (blur) {
         DrawUtil.drawBlur(matrices, x, y, width, height, 6.0F, radius, new ColorRGBA(255, 255, 255, 255.0F * alpha));
      }

      ColorRGBA clear = new ColorRGBA(255, 255, 255, 0);
      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(16, 20, 30, 130.0F * alpha));
      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(210, 225, 255, 10.0F * alpha));
      float inset = Math.min(2.0F, Math.min(width, height) * 0.15F);
      ColorRGBA edge = new ColorRGBA(255, 255, 255, 130.0F * alpha);
      DrawUtil.drawRoundedRect(matrices, x + inset, y + 0.75F, width - inset * 2.0F, Math.min(height * 0.18F, 2.5F), BorderRadius.top(radius.topLeftRadius(), radius.topRightRadius()), Gradient.of(edge, clear, edge, clear));
      ColorRGBA sheen = new ColorRGBA(255, 255, 255, 40.0F * alpha);
      DrawUtil.drawRoundedRect(matrices, x + inset, y + 0.75F, width - inset * 2.0F, Math.min(height * 0.55F, 12.0F), BorderRadius.top(radius.topLeftRadius(), radius.topRightRadius()), Gradient.of(sheen, clear, sheen, clear));
      ColorRGBA low = new ColorRGBA(255, 255, 255, 30.0F * alpha);
      float lowH = Math.min(height * 0.3F, 5.0F);
      DrawUtil.drawRoundedRect(matrices, x + inset, y + height - lowH - 0.75F, width - inset * 2.0F, lowH, BorderRadius.bottom(radius.bottomLeftRadius(), radius.bottomRightRadius()), Gradient.of(clear, low, clear, low));
      DrawUtil.drawRoundedBorder(matrices, x, y, width, height, 0.5F, radius, new ColorRGBA(255, 255, 255, 85.0F * alpha));
   }

   /**
    * Стиль «Test»: чёрная панель с крупным скруглением (как у Cool), но материал «жидкий»:
    * край ползёт волной, по поверхности скользит блик, кант светится цветом темы.
    */
   public static void testPanel(MatrixStack matrices, float x, float y, float width, float height, float alpha) {
      if (alpha <= 0.01F || width <= 0.0F || height <= 0.0F) {
         return;
      }

      BorderRadius radius = BorderRadius.all(Math.min(11.0F, height / 2.0F));
      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
      // время зациклено на час: волны в шейдере бесшовно продолжаются
      float t = (float)(System.currentTimeMillis() % 3600000L) / 1000.0F;
      DrawUtil.drawShadow(matrices, x, y, width, height, 14.0F, radius, new ColorRGBA(0, 0, 0, 130.0F * alpha));
      DrawUtil.drawLiquidPanel(matrices, x, y, width, height, radius, t,
            new ColorRGBA(0, 0, 0, 235.0F * alpha),
            theme.getColor().withAlpha((int)(170.0F * alpha)),
            new ColorRGBA(255, 255, 255, (int)(70.0F * alpha)));
   }

   /** Liquid Glass для панелей HUD. */
   public static void glassPanel(MatrixStack matrices, float x, float y, float width, float height, float alpha) {
      glass(matrices, x, y, width, height, BorderRadius.all(Math.min(8.0F, height / 2.0F)), alpha, true);
   }

   /**
    * Стекло двух видов (модуль CoolInterface):
    * матовое — фон сильно размыт, плотная молочная заливка, мягкий блик;
    * глянцевое — почти прозрачное, фон едва размыт, резкий блик сверху, яркий обод и отсвет снизу.
    * @param blur размывать ли фон (для мелких кнопок меню игры выключено — иначе дорого)
    */
   public static void glass(MatrixStack matrices, float x, float y, float width, float height, BorderRadius radius, float alpha, boolean blur) {
      if (alpha <= 0.01F || width <= 0.0F || height <= 0.0F) {
         return;
      }

      tech.pain.client.modules.impl.render.CoolInterface cool = tech.pain.client.modules.impl.render.CoolInterface.INSTANCE;
      boolean glossy = cool.glossy();
      float d = cool.density();
      DrawUtil.drawShadow(matrices, x, y, width, height, glossy ? 10.0F : 14.0F, radius, new ColorRGBA(0, 0, 0, (glossy ? 45.0F : 70.0F) * alpha));
      if (blur) {
         DrawUtil.drawBlur(matrices, x, y, width, height, glossy ? 3.0F : 20.0F, radius, new ColorRGBA(255, 255, 255, 255.0F * alpha));
      }

      ColorRGBA clear = new ColorRGBA(255, 255, 255, 0);
      if (glossy) {
         // прозрачное стекло: лёгкая тень для читаемости текста и едва заметный холодный тон
         DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(16, 20, 30, (18.0F + 90.0F * d) * alpha));
         DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(210, 225, 255, 9.0F * alpha));
         // резкий блик: яркая полоса у верхней кромки и широкий мягкий отсвет под ней
         ColorRGBA edge = new ColorRGBA(255, 255, 255, 120.0F * alpha);
         DrawUtil.drawRoundedRect(matrices, x + 1.0F, y + 0.5F, width - 2.0F, Math.min(height * 0.18F, 2.5F), BorderRadius.top(radius.topLeftRadius(), radius.topRightRadius()), Gradient.of(edge, clear, edge, clear));
         ColorRGBA sheen = new ColorRGBA(255, 255, 255, 30.0F * alpha);
         DrawUtil.drawRoundedRect(matrices, x + 0.75F, y + 0.5F, width - 1.5F, Math.min(height * 0.55F, 14.0F), BorderRadius.top(radius.topLeftRadius(), radius.topRightRadius()), Gradient.of(sheen, clear, sheen, clear));
         ColorRGBA low = new ColorRGBA(255, 255, 255, 34.0F * alpha);
         float lowH = Math.min(height * 0.3F, 6.0F);
         DrawUtil.drawRoundedRect(matrices, x + 0.75F, y + height - lowH - 0.5F, width - 1.5F, lowH, BorderRadius.bottom(radius.bottomLeftRadius(), radius.bottomRightRadius()), Gradient.of(clear, low, clear, low));
         DrawUtil.drawRoundedBorder(matrices, x, y, width, height, -0.5F, radius, new ColorRGBA(255, 255, 255, 150.0F * alpha));
      } else {
         // матовое стекло: плотнее и «молочнее», блик мягкий
         DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(24, 28, 38, (35.0F + 110.0F * d) * alpha));
         DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(255, 255, 255, (16.0F + 16.0F * d) * alpha));
         ColorRGBA hi = new ColorRGBA(255, 255, 255, 42.0F * alpha);
         DrawUtil.drawRoundedRect(matrices, x + 0.75F, y + 0.5F, width - 1.5F, Math.min(height * 0.5F, 9.0F), BorderRadius.top(radius.topLeftRadius(), radius.topRightRadius()), Gradient.of(hi, clear, hi, clear));
         ColorRGBA low = new ColorRGBA(255, 255, 255, 14.0F * alpha);
         float lowH = Math.min(height * 0.3F, 5.0F);
         DrawUtil.drawRoundedRect(matrices, x + 0.75F, y + height - lowH - 0.5F, width - 1.5F, lowH, BorderRadius.bottom(radius.bottomLeftRadius(), radius.bottomRightRadius()), Gradient.of(clear, low, clear, low));
         DrawUtil.drawRoundedBorder(matrices, x, y, width, height, -0.5F, radius, new ColorRGBA(255, 255, 255, 90.0F * alpha));
      }
   }

   /** Панель Cool: блюр + тёмная заливка, крупное скругление, тонкий светлый обод. */
    public static void rockPanel(MatrixStack matrices, float x, float y, float width, float height, float alpha) {
      if (alpha <= 0.01F || width <= 0.0F || height <= 0.0F) {
         return;
      }

      if (isDarkAlpha()) {
         darkAlphaPanel(matrices, x, y, width, height, BorderRadius.all(Math.min(6.0F, height / 2.0F)), alpha);
         return;
      }

      if (isTestX()) {
         testXPanel(matrices, x, y, width, height, alpha);
         return;
      }

       if (isGlance()) {
          glancePanel(matrices, x, y, width, height, BorderRadius.all(Math.min(8.0F, height / 2.0F)), alpha, true);
          return;
       }

       if (isAurora()) {
          auroraPanel(matrices, x, y, width, height, BorderRadius.all(Math.min(6.0F, height / 2.0F)), alpha, true);
          return;
       }

       if (isGlass()) {
         glassPanel(matrices, x, y, width, height, alpha);
         return;
      }

      if (isMaximized()) {
         maximizedPanel(matrices, x, y, width, height, alpha);
         return;
      }

      if (isTest()) {
         testPanel(matrices, x, y, width, height, alpha);
         return;
      }

      BorderRadius radius = BorderRadius.all(Math.min(6.0F, height / 2.0F));
      DrawUtil.drawShadow(matrices, x, y, width, height, 10.0F, radius, new ColorRGBA(0, 0, 0, 110.0F * alpha));
      DrawUtil.drawBlur(matrices, x, y, width, height, 12.0F, radius, new ColorRGBA(255, 255, 255, 255.0F * alpha));
      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(12, 12, 16, 200.0F * alpha));
      DrawUtil.drawRoundedRect(matrices, x + 1.0F, y + 0.5F, width - 2.0F, Math.min(height / 2.0F, 7.0F), BorderRadius.top(radius.topLeftRadius(), radius.topRightRadius()), Gradient.of(new ColorRGBA(255, 255, 255, 9.0F * alpha), new ColorRGBA(255, 255, 255, 0), new ColorRGBA(255, 255, 255, 9.0F * alpha), new ColorRGBA(255, 255, 255, 0)));
      DrawUtil.drawRoundedBorder(matrices, x, y, width, height, -0.5F, radius, new ColorRGBA(255, 255, 255, 24.0F * alpha));
   }

   public static void panel(MatrixStack matrices, float x, float y, float width, float height, float blurRadius, BorderRadius radius, ColorRGBA color) {
      if (isRock()) {
         rockPanel(matrices, x, y, width, height, color.getAlpha() / 255.0F);
         return;
      }

      if (!isModern()) {
         DrawUtil.drawBlur(matrices, x, y, width, height, blurRadius, radius, color);
         return;
      }

      float a = color.getAlpha() / 255.0F;
      if (a <= 0.01F || width <= 0.0F || height <= 0.0F) {
         return;
      }

      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
      DrawUtil.drawShadow(matrices, x, y, width, height, 8.0F, radius, new ColorRGBA(0, 0, 0, 95.0F * a));
      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(15, 15, 19, 222.0F * a));
      if (height >= 6.0F && width >= 12.0F) {
         ColorRGBA top = theme.getColor().withAlpha(255.0F * a);
         ColorRGBA bottom = theme.getSecondColor().withAlpha(255.0F * a);
         DrawUtil.drawRoundedRect(matrices, x + 1.0F, y + 2.5F, 1.5F, height - 5.0F, BorderRadius.all(0.75F), Gradient.of(top, bottom, top, bottom));
      }
   }

   public static void separator(MatrixStack matrices, float x, float y, float width, float height, BorderRadius radius, ColorRGBA color) {
      if (isRock()) {
         DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, new ColorRGBA(255, 255, 255, 20.0F * (color.getAlpha() / 255.0F)));
         return;
      }

      if (!isModern()) {
         DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, color);
         return;
      }

      float a = color.getAlpha() / 255.0F;
      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
      DrawUtil.drawRoundedRect(matrices, x, y, width, height, radius, theme.getColor().withAlpha(150.0F * a));
   }

   public static ColorRGBA title(ColorRGBA classic) {
      return isModern() || isRock() ? Pain.getInstance().getThemeManager().getCurrentTheme().getColor().withAlpha((float)classic.getAlpha()) : classic;
   }
}
