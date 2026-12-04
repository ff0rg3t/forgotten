package tech.pain.client.screens.title;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import tech.pain.Pain;
import tech.pain.base.theme.Theme;
import tech.pain.client.hud.HudStyle;
import tech.pain.client.modules.impl.render.CoolInterface;
import tech.pain.utility.interfaces.IMinecraft;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.Gradient;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * Общий вид ванильных экранов (настройки, одиночная и сетевая игра): те же обои, что в главном меню,
 * и стеклянные кнопки, слайдеры и списки вместо серых текстур.
 */
public final class MenuStyle implements IMinecraft {
   private static int failures;

   private MenuStyle() {
   }

   public static boolean enabled() {
      return failures < 5 && CoolInterface.INSTANCE.gameMenusEnabled();
   }

   /** Обои рисуем только вне мира: в игре за меню должен быть виден сам мир. */
   public static boolean wallpaperEnabled() {
      return enabled() && CoolInterface.INSTANCE.titleEnabled() && mc.world == null;
   }

   private static void fail(Throwable e) {
      // что-то пошло не так — после нескольких ошибок возвращаем ванильный вид
      if (++failures <= 5) {
         e.printStackTrace();
      }
   }

   public static boolean wallpaper(DrawContext context, int width, int height) {
      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         float mx = (float)(mc.mouse.getX() * (double)width / (double)Math.max(1, mc.getWindow().getWidth()));
         float my = (float)(mc.mouse.getY() * (double)height / (double)Math.max(1, mc.getWindow().getHeight()));
         PainTitleScreen.drawWallpaper(m, (float)width, (float)height, mx, my);
         DrawUtil.drawRoundedRect(m, 0.0F, 0.0F, (float)width, (float)height, BorderRadius.ZERO, new ColorRGBA(6, 7, 12, 150));
         return true;
      } catch (Throwable e) {
         fail(e);
         return false;
      }
   }

   private static boolean pain() {
      return CoolInterface.INSTANCE.forgottenLook();
   }

   private static final float R = 5.0F;

    /** Вид «Pain»: плотная тёмная плашка, тонкий обод; при наведении обод и полоска снизу цвета темы. */
    private static void painBox(MatrixStack m, float x, float y, float w, float h, boolean hovered, float a) {
       Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
       BorderRadius r = BorderRadius.all(Math.min(R, h / 2.0F));
       DrawUtil.drawRoundedRect(m, x, y, w, h, r,
             hovered ? new ColorRGBA(32, 37, 44, 238.0F * a) : new ColorRGBA(18, 21, 26, 232.0F * a));
       DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, r,
             hovered ? new ColorRGBA(150, 160, 176, 110.0F * a) : new ColorRGBA(112, 122, 138, 62.0F * a));
       if (hovered) {
          DrawUtil.drawRoundedRect(m, x + 2.0F, y + h - 1.5F, w - 4.0F, 1.0F,
                BorderRadius.all(0.5F), theme.getColor().withAlpha(190.0F * a));
       }
   }

   public static boolean button(DrawContext context, int x, int y, int w, int h, boolean hovered, boolean active, float alpha) {
      if (pain()) {
         try {
            context.draw();
            painBox(context.getMatrices(), (float)x, (float)y, (float)w, (float)h, hovered && active, alpha * (active ? 1.0F : 0.45F));
            return true;
         } catch (Throwable e) {
            fail(e);
            return false;
         }
      }

      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
         BorderRadius r = BorderRadius.all(Math.min(9.0F, (float)h / 2.0F));
         float a = alpha * (active ? 1.0F : 0.5F);
         HudStyle.glass(m, (float)x, (float)y, (float)w, (float)h, r, a, false);
         if (hovered && active) {
             ColorRGBA g1 = theme.getColor().withAlpha(82.0F * a);
             DrawUtil.drawRoundedRect(m, (float)x, (float)y, (float)w, (float)h, r, g1);
            DrawUtil.drawRoundedBorder(m, (float)x, (float)y, (float)w, (float)h, -0.5F, r, new ColorRGBA(255, 255, 255, 90.0F * a));
         }

         return true;
      } catch (Throwable e) {
         fail(e);
         return false;
      }
   }

   /** Слайдер: стеклянная дорожка, заполненная часть цветом темы. */
   public static boolean slider(DrawContext context, int x, int y, int w, int h, double value, boolean hovered, float alpha) {
      if (pain()) {
         try {
            context.draw();
            MatrixStack m = context.getMatrices();
            Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
            painBox(m, (float)x, (float)y, (float)w, (float)h, false, alpha);
            BorderRadius r = BorderRadius.all(Math.min(R, (float)h / 2.0F));
            float fill = Math.max(4.0F, (float)((double)w * Math.max(0.0, Math.min(1.0, value))));
             ColorRGBA g1 = theme.getColor().withAlpha((hovered ? 170.0F : 130.0F) * alpha);
             DrawUtil.drawRoundedRect(m, (float)x, (float)y, fill, (float)h, r, g1);
            DrawUtil.drawRoundedRect(m, (float)x + fill - 3.0F, (float)y + 2.0F, 2.0F, (float)h - 4.0F, BorderRadius.all(1.0F), new ColorRGBA(255, 255, 255, 240.0F * alpha));
            if (hovered) {
               DrawUtil.drawRoundedBorder(m, (float)x, (float)y, (float)w, (float)h, -0.5F, r, theme.getColor().withAlpha(150.0F * alpha));
            }

            return true;
         } catch (Throwable e) {
            fail(e);
            return false;
         }
      }

      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
         BorderRadius r = BorderRadius.all(Math.min(9.0F, (float)h / 2.0F));
         DrawUtil.drawRoundedRect(m, (float)x, (float)y, (float)w, (float)h, r, new ColorRGBA(20, 22, 32, 130.0F * alpha));
         DrawUtil.drawRoundedRect(m, (float)x, (float)y, (float)w, (float)h, r, new ColorRGBA(255, 255, 255, 14.0F * alpha));
         float fill = Math.max((float)h, (float)((double)w * Math.max(0.0, Math.min(1.0, value))));
          ColorRGBA g1 = theme.getColor().withAlpha((hovered ? 180.0F : 140.0F) * alpha);
          DrawUtil.drawRoundedRect(m, (float)x, (float)y, fill, (float)h, r, g1);
         DrawUtil.drawRoundedRect(m, (float)x + fill - 4.0F, (float)y + 2.0F, 2.5F, (float)h - 4.0F, BorderRadius.all(1.25F), new ColorRGBA(255, 255, 255, 230.0F * alpha));
         DrawUtil.drawRoundedBorder(m, (float)x, (float)y, (float)w, (float)h, -0.5F, r, new ColorRGBA(255, 255, 255, (hovered ? 140.0F : 70.0F) * alpha));
         return true;
      } catch (Throwable e) {
         fail(e);
         return false;
      }
   }

   /** Подложка списка (миры, серверы, настройки): тёмное стекло со скруглением. */
   public static boolean listPanel(DrawContext context, int x, int y, int w, int h) {
      if (pain()) {
         try {
            context.draw();
            MatrixStack m = context.getMatrices();
            BorderRadius r = BorderRadius.all(6.0F);
            DrawUtil.drawRoundedRect(m, (float)x + 6.0F, (float)y, (float)w - 12.0F, (float)h, r, new ColorRGBA(9, 9, 13, 175));
            DrawUtil.drawRoundedBorder(m, (float)x + 6.0F, (float)y, (float)w - 12.0F, (float)h, -0.5F, r, new ColorRGBA(255, 255, 255, 18));
            return true;
         } catch (Throwable e) {
            fail(e);
            return false;
         }
      }

      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         BorderRadius r = BorderRadius.all(10.0F);
         HudStyle.glass(m, (float)x + 6.0F, (float)y, (float)w - 12.0F, (float)h, r, 1.0F, mc.world != null);
         return true;
      } catch (Throwable e) {
         fail(e);
         return false;
      }
   }

   /** Панель ванильного контейнера (инвентарь, сундук): тот же вид, что у главного меню. */
   public static void screenPanel(DrawContext context, float x, float y, float w, float h) {
      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         BorderRadius r = BorderRadius.all(10.0F);
         if (pain()) {
             DrawUtil.drawRoundedRect(m, x, y, w, h, r, new ColorRGBA(15, 18, 22, 238));
            DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, r, new ColorRGBA(255, 255, 255, 26));
         } else {
            HudStyle.glass(m, x, y, w, h, r, 1.0F, true);
         }
      } catch (Throwable e) {
         fail(e);
      }
   }

   /** Ячейка слота: скруглённая тёмная выемка вместо квадрата из текстуры. */
   public static void slotCell(DrawContext context, float x, float y, float size) {
      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         BorderRadius r = BorderRadius.all(4.0F);
         DrawUtil.drawRoundedRect(m, x, y, size, size, r, new ColorRGBA(0, 0, 0, 70));
         DrawUtil.drawRoundedBorder(m, x, y, size, size, -0.5F, r, new ColorRGBA(255, 255, 255, 18));
      } catch (Throwable e) {
         fail(e);
      }
   }

   /** Поле ввода: тёмная плашка, в фокусе — обод цвета темы. */
   public static boolean textField(DrawContext context, int x, int y, int w, int h, boolean focused) {
      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
         BorderRadius r = BorderRadius.all(Math.min(R, (float)h / 2.0F));
         DrawUtil.drawRoundedRect(m, (float)x, (float)y, (float)w, (float)h, r, new ColorRGBA(7, 7, 10, 230));
         DrawUtil.drawRoundedBorder(m, (float)x, (float)y, (float)w, (float)h, -0.5F, r, focused ? theme.getColor().withAlpha(200.0F) : new ColorRGBA(255, 255, 255, 30));
         return true;
      } catch (Throwable e) {
         fail(e);
         return false;
      }
   }

   /** Галочка: квадрат со скруглением 3, отмеченная — заливка цвета темы и белая точка. */
   public static boolean checkbox(DrawContext context, int x, int y, int size, boolean checked, boolean hovered, float alpha) {
      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
         BorderRadius r = BorderRadius.all(R);
         float s = (float)size;
         if (checked) {
             ColorRGBA c1 = theme.getColor().withAlpha(230.0F * alpha);
             DrawUtil.drawRoundedRect(m, (float)x, (float)y, s, s, r, c1);
            DrawUtil.drawRoundedRect(m, (float)x + s * 0.32F, (float)y + s * 0.32F, s * 0.36F, s * 0.36F, BorderRadius.all(1.5F), new ColorRGBA(255, 255, 255, 245.0F * alpha));
         } else {
            DrawUtil.drawRoundedRect(m, (float)x, (float)y, s, s, r, new ColorRGBA(10, 10, 14, 220.0F * alpha));
         }

         DrawUtil.drawRoundedBorder(m, (float)x, (float)y, s, s, -0.5F, r, hovered ? theme.getColor().withAlpha(170.0F * alpha) : new ColorRGBA(255, 255, 255, 40.0F * alpha));
         return true;
      } catch (Throwable e) {
         fail(e);
         return false;
      }
   }

   /** Подсказка (тултип): тёмная плашка с обводом цвета темы. */
   public static boolean tooltip(DrawContext context, int x, int y, int w, int h) {
      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
         BorderRadius r = BorderRadius.all(R);
         float px = (float)x - 3.0F;
         float py = (float)y - 3.0F;
         float pw = (float)w + 6.0F;
         float ph = (float)h + 6.0F;
          DrawUtil.drawRoundedRect(m, px, py, pw, ph, r, new ColorRGBA(10, 10, 14, 240));
          DrawUtil.drawRoundedBorder(m, px, py, pw, ph, -0.5F, r, new ColorRGBA(112, 122, 138, 90));
         return true;
      } catch (Throwable e) {
         fail(e);
         return false;
      }
   }

   /** Затемнение за меню в игре: ровный тёмный градиент и лёгкий отсвет цвета темы снизу. */
   public static boolean inGameBackground(DrawContext context, int width, int height) {
      try {
         context.draw();
         MatrixStack m = context.getMatrices();
         Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
          DrawUtil.drawRect(m, 0.0F, 0.0F, (float)width, (float)height, new ColorRGBA(8, 9, 12, 182));
         return true;
      } catch (Throwable e) {
         fail(e);
         return false;
      }
   }

   public static boolean forgottenLook() {
      return enabled() && pain();
   }
}
