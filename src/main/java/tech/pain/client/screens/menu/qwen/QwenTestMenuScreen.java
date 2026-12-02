package tech.pain.client.screens.menu.qwen;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import tech.pain.Pain;
import tech.pain.base.font.Font;
import tech.pain.base.font.Fonts;
import tech.pain.base.theme.Theme;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.setting.Setting;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.ButtonSetting;
import tech.pain.client.modules.api.setting.impl.ColorSetting;
import tech.pain.client.modules.api.setting.impl.KeySetting;
import tech.pain.client.modules.api.setting.impl.ModeSetting;
import tech.pain.client.modules.api.setting.impl.MultiBooleanSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.client.modules.api.setting.impl.StringSetting;
import tech.pain.client.modules.impl.render.Menu;
import tech.pain.client.screens.menu.MenuScreen;
import tech.pain.utility.game.player.PlayerInventoryComponent;
import tech.pain.utility.render.display.Keyboard;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.CustomDrawContext;
import tech.pain.utility.render.display.base.Gradient;
import tech.pain.utility.render.display.base.GuiUtil;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;

/**
 * «Qwen Test» — полностью отдельный ClickGUI, без общей раскладки Tabs/Rock:
 * одно окно-«пульт» с вертикальным рельсом категорий, списком модулей и инспектором настроек.
 * Слева — категории, в центре — модули, справа — настройки выбранного модуля.
 */
public class QwenTestMenuScreen extends MenuScreen {
   private static final float SCALE = 2.0F;

   private final List<Hit> hits = new ArrayList<>();
   private final Map<String, Float> anim = new HashMap<>();
   private final Map<Category, Float> listScroll = new HashMap<>();

   private float mouseX;
   private float mouseY;
   private long openedAt = System.currentTimeMillis();

   private Category category = Category.COMBAT;
   private Module selected;
   private float settingsScroll;

   private float winX = Float.NaN;
   private float winY = Float.NaN;
   private boolean dragging;
   private float dragDX;
   private float dragDY;

   private Module bindingModule;
   private KeySetting bindingKey;
   private StringSetting editingString;
   private NumberSetting editingNumber;
   private String numberBuffer = "";
   private boolean searchFocus;
   private String query = "";

   private NumberSetting slider;
   private float sliderX;
   private float sliderW;
   private ColorSetting hueDrag;
   private float hueX;
   private float hueW;
   private ColorSetting openColor;

   private float[] listRect = new float[]{0.0F, 0.0F, 0.0F, 0.0F};
   private float[] inspRect = new float[]{0.0F, 0.0F, 0.0F, 0.0F};
   private float[] searchRect = new float[]{0.0F, 0.0F, 0.0F, 0.0F};

   public QwenTestMenuScreen() {
   }

   public void reopen() {
      this.openedAt = System.currentTimeMillis();
      this.needToClose = false;
   }

   @Override
   protected void init() {
      this.openedAt = System.currentTimeMillis();
   }

   @Override
   public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
   }

   @Override
   public void render(DrawContext context, int mouseX, int mouseY, float delta) {
      double saved = mc.getWindow().getScaleFactor();
      setScale(SCALE);
      Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
      RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, (float)mc.getWindow().getScaledWidth(),
            (float)mc.getWindow().getScaledHeight(), 0.0F, 1000.0F, 21000.0F), ProjectionType.ORTHOGRAPHIC);

      try {
         this.draw(context instanceof CustomDrawContext c ? c : CustomDrawContext.of(context));
      } catch (Exception e) {
         e.printStackTrace();
      } finally {
         context.draw();
         setScale(saved);
         RenderSystem.setProjectionMatrix(savedProjection, ProjectionType.ORTHOGRAPHIC);
      }
   }

   private static void setScale(double scale) {
      net.minecraft.client.util.Window w = mc.getWindow();
      w.scaleFactor = scale;
      int i = (int)((double)w.framebufferWidth / scale);
      w.scaledWidth = (double)w.framebufferWidth / scale > (double)i ? i + 1 : i;
      int j = (int)((double)w.framebufferHeight / scale);
      w.scaledHeight = (double)w.framebufferHeight / scale > (double)j ? j + 1 : j;
   }

   /** Keep callbacks in the same coordinate space as the custom renderer. */
   private void updateMouse() {
      Vector2f mouse = GuiUtil.getMouse(SCALE);
      this.mouseX = mouse.getX();
      this.mouseY = mouse.getY();
   }

   @Override
   public boolean shouldPause() {
      return false;
   }

   private void draw(CustomDrawContext ctx) {
      MatrixStack m = ctx.getMatrices();
      Vector2f mouse = GuiUtil.getMouse(SCALE);
      this.mouseX = mouse.getX();
      this.mouseY = mouse.getY();
      this.hits.clear();
      if (!this.searchFocus && this.editingString == null && this.editingNumber == null) {
         PlayerInventoryComponent.updateMoveKeys();
      }

      float sw = (float)mc.getWindow().getScaledWidth();
      float sh = (float)mc.getWindow().getScaledHeight();
      float open = MathHelper.clamp((float)(System.currentTimeMillis() - this.openedAt) / 240.0F, 0.0F, 1.0F);
      float a = 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
      ColorRGBA accent = theme.getColor();
      ColorRGBA accent2 = theme.getSecondColor().mix(new ColorRGBA(70, 220, 255), 0.55F);
      ColorRGBA white = new ColorRGBA(240, 243, 250);

      // фон: притемнение + едва заметная техносетка, без fullscreen-blur (он ломается под Iris)
      DrawUtil.drawRect(m, 0.0F, 0.0F, sw, sh, new ColorRGBA(2, 3, 6, 96.0F * a));
      float grid = 44.0F;
      for (float gx = (sw % grid) / 2.0F; gx < sw; gx += grid) {
         DrawUtil.drawRect(m, gx, 0.0F, 0.5F, sh, new ColorRGBA(255, 255, 255, 4.0F * a));
      }
      for (float gy = (sh % grid) / 2.0F; gy < sh; gy += grid) {
         DrawUtil.drawRect(m, 0.0F, gy, sw, 0.5F, new ColorRGBA(255, 255, 255, 4.0F * a));
      }

      float winW = Math.min(620.0F, Math.max(360.0F, sw - 20.0F));
      float winH = Math.min(404.0F, Math.max(220.0F, sh - 20.0F));
      if (Float.isNaN(this.winX) || Float.isNaN(this.winY)) {
         this.winX = (sw - winW) / 2.0F;
         this.winY = (sh - winH) / 2.0F;
      }

      if (this.dragging) {
         this.winX = this.mouseX - this.dragDX;
         this.winY = this.mouseY - this.dragDY;
      }

      this.winX = MathHelper.clamp(this.winX, 2.0F, Math.max(2.0F, sw - winW - 2.0F));
      this.winY = MathHelper.clamp(this.winY, 2.0F, Math.max(2.0F, sh - winH - 2.0F));
      float wx = this.winX;
      float wy = this.winY + (1.0F - a) * 10.0F;
      float header = 38.0F;
      float footer = 18.0F;
      float pad = 8.0F;
      float railW = Math.min(126.0F, Math.max(96.0F, winW * 0.21F));
      float inspW = Math.min(210.0F, Math.max(160.0F, winW * 0.35F));
      float railX = wx + pad;
      float contentY = wy + header + 2.0F;
      float contentH = winH - header - footer - 4.0F;
      float listX = railX + railW + 8.0F;
      float inspX = wx + winW - pad - inspW;
      float listW = inspX - 8.0F - listX;
      float listH = contentH;
      float inspH = contentH;

      // окно
      DrawUtil.drawShadow(m, wx, wy, winW, winH, 26.0F, BorderRadius.all(10.0F), new ColorRGBA(0, 0, 0, 150.0F * a));
      DrawUtil.drawRoundedRect(m, wx, wy, winW, winH, BorderRadius.all(10.0F),
            Gradient.of(new ColorRGBA(15, 16, 23, 247.0F * a), new ColorRGBA(8, 9, 14, 250.0F * a),
                  new ColorRGBA(6, 7, 11, 252.0F * a), new ColorRGBA(12, 13, 19, 248.0F * a)));
      DrawUtil.drawRoundedBorder(m, wx, wy, winW, winH, -0.6F, BorderRadius.all(10.0F), accent.withAlpha(48.0F * a));

      // верхняя кромка: градиент + бегущая искра
      DrawUtil.drawRoundedRect(m, wx + 9.0F, wy + 0.4F, winW - 18.0F, 1.4F, BorderRadius.all(0.7F),
            Gradient.of(accent.withAlpha(100.0F * a), accent2.withAlpha(70.0F * a), accent2.withAlpha(25.0F * a), accent.withAlpha(45.0F * a)));
      float sparkW = Math.min(70.0F, winW * 0.18F);
      float sparkX = wx + 9.0F + (winW - 18.0F - sparkW) * ((float)(System.currentTimeMillis() % 4200L) / 4200.0F);
      DrawUtil.drawShadow(m, sparkX, wy - 1.0F, sparkW, 2.5F, 8.0F, BorderRadius.all(1.2F), accent2.withAlpha(110.0F * a));
      DrawUtil.drawRoundedRect(m, sparkX, wy + 0.2F, sparkW, 1.6F, BorderRadius.all(0.8F),
            Gradient.of(accent2.withAlpha(0.0F), accent2.withAlpha(220.0F * a), accent2.withAlpha(0.0F), accent2.withAlpha(0.0F)));

      // перетаскивание окна за шапку (добавляется до кнопок, чтобы те были выше)
      this.hits.add(new Hit(wx, wy, winW, header, () -> {
         this.dragging = true;
         this.dragDX = this.mouseX - wx;
         this.dragDY = this.mouseY - wy;
      }, null, null));
      this.drawHeader(ctx, m, theme, accent, accent2, white, wx, wy, winW, header, a);
      this.drawRail(ctx, m, theme, accent, accent2, white, railX, contentY, railW, contentH, a);
      this.drawList(ctx, m, theme, accent, accent2, white, listX, contentY, listW, listH, a);
      this.drawInspector(ctx, m, theme, accent, accent2, white, inspX, contentY, inspW, inspH, a);
      this.drawFooter(ctx, m, accent, accent2, wx, wy + winH - footer, winW, footer, a);
   }

   private void drawHeader(CustomDrawContext ctx, MatrixStack m, Theme theme, ColorRGBA accent, ColorRGBA accent2,
                           ColorRGBA white, float wx, float wy, float winW, float header, float a) {
      float logo = 22.0F;
      float lx = wx + 12.0F;
      float ly = wy + (header - logo) / 2.0F;
      DrawUtil.drawShadow(m, lx, ly, logo, logo, 10.0F, BorderRadius.all(6.0F), accent.withAlpha(70.0F * a));
      DrawUtil.drawRoundedRect(m, lx, ly, logo, logo, BorderRadius.all(6.0F),
            Gradient.of(accent.withAlpha(235.0F * a), accent2.withAlpha(220.0F * a), accent2.withAlpha(150.0F * a), accent.withAlpha(210.0F * a)));
      ctx.drawText(Fonts.BOLD.getFont(11.0F), "Q", lx + 8.0F, ly + 6.0F, new ColorRGBA(255, 255, 255, 255.0F * a));

      ctx.drawText(Fonts.BOLD.getFont(10.0F), "QWEN TEST", wx + 42.0F, wy + 10.0F, new ColorRGBA(245, 246, 252, 255.0F * a));
      ctx.drawText(Fonts.REGULAR.getFont(5.4F), "control deck / from scratch", wx + 42.5F, wy + 22.0F,
            new ColorRGBA(150, 154, 170, 210.0F * a));

      float close = 16.0F;
      float cx = wx + winW - 12.0F - close;
      float cy = wy + (header - close) / 2.0F;
      boolean closeHover = GuiUtil.isHovered(cx, cy, close, close, this.mouseX, this.mouseY);
      DrawUtil.drawRoundedRect(m, cx, cy, close, close, BorderRadius.all(4.0F),
            new ColorRGBA(255, 90, 110, (closeHover ? 90.0F : 26.0F) * a));
      ctx.drawText(Fonts.MEDIUM.getFont(8.0F), "x", cx + 5.4F, cy + 4.0F,
            new ColorRGBA(255, 170, 180, 235.0F * a));
      this.hits.add(new Hit(cx, cy, close, close, this::close, null, null));

      float searchW = Math.min(186.0F, Math.max(96.0F, winW * 0.31F));
      float searchH = 16.0F;
      float sx = cx - 8.0F - searchW;
      float sy = wy + (header - searchH) / 2.0F;
      this.searchRect = new float[]{sx, sy, searchW, searchH};
      float focus = this.smooth("search", this.searchFocus ? 1.0F : 0.0F, 0.3F);
      DrawUtil.drawRoundedRect(m, sx, sy, searchW, searchH, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, (this.searchFocus ? 18.0F : 9.0F) * a));
      DrawUtil.drawRoundedBorder(m, sx, sy, searchW, searchH, -0.5F, BorderRadius.all(5.0F),
            accent.withAlpha((36.0F + 130.0F * focus) * a));
      ctx.drawText(Fonts.LUPA.getFont(5.6F), "\uf002", sx + 5.0F, sy + 4.4F, new ColorRGBA(170, 174, 190, 200.0F * a));
      String shown = this.query.isEmpty() && !this.searchFocus ? "Search modules..." : this.query
            + (this.searchFocus && System.currentTimeMillis() % 1000L < 520L ? "_" : "");
      ctx.drawText(Fonts.REGULAR.getFont(6.0F), fit(Fonts.REGULAR.getFont(6.0F), shown, searchW - 20.0F),
            sx + 14.0F, sy + 5.0F, this.query.isEmpty() && !this.searchFocus
                  ? new ColorRGBA(140, 144, 160, 190.0F * a) : new ColorRGBA(228, 231, 240, 245.0F * a));
      this.hits.add(new Hit(sx, sy, searchW, searchH, () -> {
         this.searchFocus = true;
         this.editingString = null;
         this.editingNumber = null;
      }, null, null));

      DrawUtil.drawRect(m, wx + pad(winW), wy + header - 0.5F, winW - pad(winW) * 2.0F, 0.5F,
            new ColorRGBA(255, 255, 255, 12.0F * a));
   }

   private static float pad(float winW) {
      return 10.0F;
   }

   private void drawRail(CustomDrawContext ctx, MatrixStack m, Theme theme, ColorRGBA accent, ColorRGBA accent2,
                         ColorRGBA white, float x, float y, float w, float h, float a) {
      float itemH = 27.0F;
      float gap = 3.0F;
      ctx.drawText(Fonts.REGULAR.getFont(5.4F), "CATEGORIES", x + 6.0F, y + 2.0F,
            new ColorRGBA(130, 134, 150, 190.0F * a));
      float iy = y + 13.0F;
      int index = 0;

      for (Category cat : Category.values()) {
         boolean active = cat == this.category;
         float on = this.smooth("cat_" + cat.name(), active ? 1.0F : 0.0F, 0.3F);
         boolean hover = GuiUtil.isHovered(x, iy, w, itemH, this.mouseX, this.mouseY);
         DrawUtil.drawRoundedRect(m, x, iy, w, itemH, BorderRadius.all(5.0F),
               new ColorRGBA(255, 255, 255, ((active ? 16.0F : hover ? 9.0F : 4.0F)) * a));
         if (on > 0.01F) {
            DrawUtil.drawRoundedRect(m, x, iy, w, itemH, BorderRadius.all(5.0F),
                  Gradient.of(accent.withAlpha(40.0F * on * a), accent2.withAlpha(18.0F * on * a),
                        accent2.withAlpha(10.0F * on * a), accent.withAlpha(30.0F * on * a)));
            DrawUtil.drawShadow(m, x + 0.5F, iy + 7.0F, 2.2F, itemH - 14.0F, 6.0F, BorderRadius.all(1.1F), accent.withAlpha(140.0F * on * a));
            DrawUtil.drawRoundedRect(m, x + 0.5F, iy + 7.0F, 2.0F, itemH - 14.0F, BorderRadius.all(1.0F), accent.withAlpha(240.0F * on * a));
         }

         ctx.drawText(Fonts.ICONS.getFont(6.6F), cat.getIcon(), x + 8.0F, iy + 9.0F,
               (active ? white : new ColorRGBA(150, 154, 170)).withAlpha((active ? 255.0F : 190.0F) * a));
         ctx.drawText(Fonts.MEDIUM.getFont(6.8F), cat.getName(), x + 20.0F, iy + 9.5F,
               (active ? white : new ColorRGBA(185, 188, 200)).withAlpha((active ? 255.0F : 205.0F) * a));
         int count = this.modules(cat).size();
         String cs = String.valueOf(count);
         ctx.drawText(Fonts.REGULAR.getFont(5.4F), cs, x + w - 6.0F - Fonts.REGULAR.getWidth(cs, 5.4F), iy + 10.0F,
               new ColorRGBA(150, 154, 170, 180.0F * a));
         final Category c = cat;
         this.hits.add(new Hit(x, iy, w, itemH, () -> {
            this.category = c;
            this.settingsScroll = 0.0F;
            this.query = "";
            this.searchFocus = false;
            List<Module> first = this.modules(c);
            this.selected = first.isEmpty() ? null : first.getFirst();
         }, null, null));
         iy += itemH + gap;
         ++index;
      }
   }

   private void drawList(CustomDrawContext ctx, MatrixStack m, Theme theme, ColorRGBA accent, ColorRGBA accent2,
                         ColorRGBA white, float x, float y, float w, float h, float a) {
      this.listRect = new float[]{x, y, w, h};
      DrawUtil.drawRoundedRect(m, x, y, w, h, BorderRadius.all(6.0F), new ColorRGBA(0, 0, 0, 62.0F * a));
      DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.4F, BorderRadius.all(6.0F), new ColorRGBA(255, 255, 255, 12.0F * a));

      List<Module> modules = this.query.isEmpty() ? this.modules(this.category) : this.searchModules(this.query);
      String title = this.query.isEmpty() ? this.category.getName() : "SEARCH";
      ctx.drawText(Fonts.MEDIUM.getFont(7.0F), title, x + 8.0F, y + 7.0F, new ColorRGBA(224, 227, 236, 245.0F * a));
      String count = modules.size() + (this.query.isEmpty() ? "" : " found");
      ctx.drawText(Fonts.REGULAR.getFont(5.6F), count, x + w - 8.0F - Fonts.REGULAR.getWidth(count, 5.6F), y + 7.5F,
            new ColorRGBA(150, 154, 170, 190.0F * a));
      DrawUtil.drawRect(m, x + 6.0F, y + 20.0F, w - 12.0F, 0.5F, new ColorRGBA(255, 255, 255, 14.0F * a));

      float viewY = y + 24.0F;
      float viewH = h - 28.0F;
      float rowH = 26.0F;
      float gap = 3.0F;
      float contentH = modules.size() * (rowH + gap);
      float scroll = this.smooth("list_" + this.category.name() + "_" + (this.query.isEmpty() ? "0" : "1"),
            this.listScroll.getOrDefault(this.category, 0.0F), 0.35F);
      float maxScroll = Math.max(0.0F, contentH - viewH);
      scroll = MathHelper.clamp(scroll, 0.0F, maxScroll);
      this.listScroll.put(this.category, scroll);

      ctx.enableScissor((int)Math.floor(x), (int)Math.floor(viewY), (int)Math.ceil(x + w), (int)Math.ceil(viewY + viewH));
      float ry = viewY + 3.0F - scroll;
      for (Module module : modules) {
         if (ry + rowH >= viewY && ry <= viewY + viewH) {
            boolean hover = GuiUtil.isHovered(x + 3.0F, ry, w - 6.0F, rowH, this.mouseX, this.mouseY);
            boolean sel = module == this.selected;
            float on = this.smooth("mod_" + System.identityHashCode(module), module.isEnabled() ? 1.0F : 0.0F, 0.3F);
            if (sel || hover) {
               DrawUtil.drawRoundedRect(m, x + 3.0F, ry, w - 6.0F, rowH, BorderRadius.all(4.0F),
                     new ColorRGBA(255, 255, 255, (sel ? 15.0F : 9.0F) * a));
            }
            if (sel) {
               DrawUtil.drawRoundedRect(m, x + 3.0F, ry, w - 6.0F, rowH, BorderRadius.all(4.0F),
                     Gradient.of(accent.withAlpha(26.0F * a), accent2.withAlpha(10.0F * a), accent2.withAlpha(8.0F * a), accent.withAlpha(18.0F * a)));
               DrawUtil.drawRoundedRect(m, x + 3.0F, ry + 6.0F, 1.6F, rowH - 12.0F, BorderRadius.all(0.8F), accent.withAlpha(220.0F * a));
            }

            float dotX = x + 12.0F;
            float dotY = ry + rowH / 2.0F - 2.5F;
            if (on > 0.02F) {
               DrawUtil.drawShadow(m, dotX - 1.0F, dotY - 1.0F, 7.0F, 7.0F, 6.0F, BorderRadius.all(3.5F), accent.withAlpha(120.0F * on * a));
            }
            DrawUtil.drawRoundedRect(m, dotX, dotY, 5.0F, 5.0F, BorderRadius.all(2.5F),
                  accent.mix(new ColorRGBA(255, 255, 255), 0.3F).withAlpha((40.0F + 215.0F * on) * a));

            Font nameFont = Fonts.MEDIUM.getFont(7.4F);
            ctx.drawText(nameFont, fit(nameFont, module.getName(), w - 74.0F), x + 21.0F, ry + 6.0F,
                  new ColorRGBA(232, 234, 242, 245.0F * a));

            String key = module.getKeyCode() <= 0 ? "" : safeKey(module.getKeyCode());
            if (!key.isEmpty()) {
               Font kf = Fonts.REGULAR.getFont(5.2F);
               float kw = kf.width(key) + 6.0F;
               DrawUtil.drawRoundedRect(m, x + w - 27.0F - kw, ry + 8.0F, kw, 9.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 10.0F * a));
               ctx.drawText(kf, key, x + w - 24.0F - kw, ry + 10.5F, new ColorRGBA(170, 174, 190, 210.0F * a));
            }

            float tx = x + w - 20.0F;
            float ty = ry + rowH / 2.0F - 4.0F;
            DrawUtil.drawRoundedRect(m, tx, ty, 12.0F, 8.0F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, 16.0F * a));
            if (on > 0.01F) {
               DrawUtil.drawRoundedRect(m, tx, ty, 12.0F, 8.0F, BorderRadius.all(4.0F),
                     Gradient.of(accent.withAlpha(230.0F * on * a), accent2.withAlpha(230.0F * on * a),
                           accent2.withAlpha(210.0F * on * a), accent.withAlpha(225.0F * on * a)));
            }
            DrawUtil.drawRoundedRect(m, tx + 1.5F + 4.0F * on, ty + 1.5F, 5.0F, 5.0F, BorderRadius.all(2.5F),
                  new ColorRGBA(245, 247, 252, 250.0F * a));

            this.hits.add(new Hit(x + 3.0F, ry, w - 6.0F, rowH, () -> {
               this.selected = module;
               this.settingsScroll = 0.0F;
               module.toggle();
            }, () -> {
               this.selected = module;
               this.settingsScroll = 0.0F;
               this.bindingModule = module;
               this.bindingKey = null;
               this.searchFocus = false;
               this.editingString = null;
               this.editingNumber = null;
            }, null).clip(viewY, viewY + viewH));
         }

         ry += rowH + gap;
      }
      ctx.disableScissor();

      if (modules.isEmpty()) {
         ctx.drawText(Fonts.REGULAR.getFont(6.0F), this.query.isEmpty() ? "No modules here" : "Nothing found",
               x + w / 2.0F - 24.0F, viewY + viewH / 2.0F, new ColorRGBA(150, 154, 170, 190.0F * a));
      }
   }

   private void drawInspector(CustomDrawContext ctx, MatrixStack m, Theme theme, ColorRGBA accent, ColorRGBA accent2,
                              ColorRGBA white, float x, float y, float w, float h, float a) {
      this.inspRect = new float[]{x, y, w, h};
      DrawUtil.drawRoundedRect(m, x, y, w, h, BorderRadius.all(6.0F), new ColorRGBA(255, 255, 255, 5.0F * a));
      DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.4F, BorderRadius.all(6.0F), new ColorRGBA(255, 255, 255, 13.0F * a));

      if (this.selected == null) {
         List<Module> first = this.modules(this.category);
         if (!first.isEmpty()) {
            this.selected = first.getFirst();
         }
      }

      if (this.selected == null) {
         ctx.drawText(Fonts.REGULAR.getFont(6.0F), "Select a module", x + 10.0F, y + 12.0F,
               new ColorRGBA(150, 154, 170, 200.0F * a));
         return;
      }

      Module module = this.selected;
      Font nameFont = Fonts.BOLD.getFont(8.6F);
      ctx.drawText(nameFont, fit(nameFont, module.getName(), w - 20.0F), x + 9.0F, y + 8.0F,
            new ColorRGBA(240, 242, 250, 250.0F * a));
      ctx.drawText(Fonts.REGULAR.getFont(5.4F), module.getCategory().getName().toUpperCase(Locale.ROOT), x + 9.0F, y + 19.0F,
            accent.mix(white, 0.15F).withAlpha(210.0F * a));

      float tx = x + 9.0F;
      float ty = y + 28.0F;
      Font descFont = Fonts.REGULAR.getFont(5.6F);
      for (String line : wrap(descFont, module.getInfo().description(), w - 18.0F, 2)) {
         ctx.drawText(descFont, line, tx, ty, new ColorRGBA(158, 162, 178, 205.0F * a));
         ty += 7.2F;
      }

      float dividerY = y + 47.0F;
      DrawUtil.drawRect(m, x + 8.0F, dividerY, w - 16.0F, 0.5F, new ColorRGBA(255, 255, 255, 14.0F * a));

      List<Setting> settings = new ArrayList<>();
      for (Setting s : module.getSettings()) {
         if (s.isVisible()) {
            settings.add(s);
         }
      }

      float viewY = dividerY + 6.0F;
      float viewH = y + h - viewY - 6.0F;
      if (viewH <= 8.0F) {
         return;
      }

      float total = 0.0F;
      for (Setting s : settings) {
         total += this.settingHeight(s);
      }

      float maxScroll = Math.max(0.0F, total - viewH);
      this.settingsScroll = MathHelper.clamp(this.settingsScroll, 0.0F, maxScroll);
      ctx.enableScissor((int)Math.floor(x), (int)Math.floor(viewY), (int)Math.ceil(x + w), (int)Math.ceil(viewY + viewH));
      float sy = viewY - this.settingsScroll;
      for (Setting s : settings) {
         float sh = this.settingHeight(s);
         if (sy + sh >= viewY && sy <= viewY + viewH) {
            this.drawSetting(ctx, m, theme, accent, accent2, s, x + 9.0F, sy, w - 18.0F, a, viewY, viewY + viewH);
         }

         sy += sh;
      }
      ctx.disableScissor();

      if (settings.isEmpty()) {
         ctx.drawText(Fonts.REGULAR.getFont(5.6F), "No settings", x + 9.0F, viewY + 2.0F,
               new ColorRGBA(145, 149, 165, 180.0F * a));
      }
   }

   private float settingHeight(Setting s) {
      if (s instanceof BooleanSetting) {
         return 23.0F;
      } else if (s instanceof NumberSetting) {
         return 30.0F;
      } else if (s instanceof ModeSetting) {
         return 23.0F;
      } else if (s instanceof MultiBooleanSetting multi) {
         return 19.0F + multi.getBooleanSettings().size() * 13.0F;
      } else if (s instanceof StringSetting) {
         return 33.0F;
      } else if (s instanceof KeySetting) {
         return 23.0F;
      } else if (s instanceof ColorSetting color) {
         // The hue strip is drawn below the swatch, so reserve only the actual
         // strip height instead of leaving a large invisible gap after it.
         return color == this.openColor ? 27.0F : 23.0F;
      } else if (s instanceof ButtonSetting) {
         return 24.0F;
      }

      return 20.0F;
   }

   private void drawSetting(CustomDrawContext ctx, MatrixStack m, Theme theme, ColorRGBA accent, ColorRGBA accent2,
                            Setting s, float x, float y, float w, float a, float top, float bottom) {
      Font font = Fonts.REGULAR.getFont(6.2F);
      ColorRGBA text = new ColorRGBA(208, 211, 222, 245.0F * a);
      ColorRGBA dim = new ColorRGBA(145, 149, 165, 200.0F * a);
      String name = fit(font, s.getName(), w - 50.0F);

      if (s instanceof BooleanSetting bool) {
         ctx.drawText(font, name, x, y + 4.5F, text);
         float on = this.smooth("bool_" + System.identityHashCode(bool), bool.isEnabled() ? 1.0F : 0.0F, 0.3F);
         float tx = x + w - 18.0F;
         float ty = y + 4.0F;
         DrawUtil.drawRoundedRect(m, tx, ty, 16.0F, 8.0F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, 18.0F * a));
         if (on > 0.01F) {
            DrawUtil.drawRoundedRect(m, tx, ty, 16.0F, 8.0F, BorderRadius.all(4.0F),
                  Gradient.of(accent.withAlpha(235.0F * on * a), accent2.withAlpha(235.0F * on * a),
                        accent2.withAlpha(210.0F * on * a), accent.withAlpha(225.0F * on * a)));
         }
         DrawUtil.drawRoundedRect(m, tx + 1.5F + 8.0F * on, ty + 1.5F, 5.0F, 5.0F, BorderRadius.all(2.5F),
               new ColorRGBA(245, 247, 252, 250.0F * a));
         this.hits.add(new Hit(x, y, w, 14.0F, bool::toggle, null, null).clip(top, bottom));
      } else if (s instanceof NumberSetting num) {
         float boxW = 44.0F;
         float bx = x + w - boxW;
         ctx.drawText(font, fit(font, s.getName(), w - boxW - 6.0F), x, y + 1.0F, text);
         boolean typing = this.editingNumber == num;
         String value = typing ? this.numberBuffer + (System.currentTimeMillis() % 1000L < 520L ? "_" : "") : format(num);
         DrawUtil.drawRoundedRect(m, bx, y, boxW, 12.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, (typing ? 24.0F : 10.0F) * a));
         DrawUtil.drawRoundedBorder(m, bx, y, boxW, 12.0F, -0.5F, BorderRadius.all(3.0F), accent.withAlpha((typing ? 150.0F : 38.0F) * a));
         String shown = fit(font, value, boxW - 6.0F);
         ctx.drawText(font, shown, bx + boxW - 3.0F - font.width(shown), y + 3.0F,
               typing ? text : accent.mix(new ColorRGBA(255, 255, 255), 0.4F).withAlpha(245.0F * a));

         float range = num.getMax() - num.getMin();
         if (this.slider == num) {
            this.sliderX = x;
            this.sliderW = w;
            this.applySlider();
         }

         float pct = range <= 0.0F ? 0.0F : (num.getCurrent() - num.getMin()) / range;
         float shownPct = this.smooth("num_" + System.identityHashCode(num), pct, 0.3F);
         float trackY = y + 19.0F;
         DrawUtil.drawRoundedRect(m, x, trackY, w, 2.5F, BorderRadius.all(1.2F), new ColorRGBA(255, 255, 255, 16.0F * a));
         float fill = Math.max(2.5F, w * shownPct);
         DrawUtil.drawRoundedRect(m, x, trackY, fill, 2.5F, BorderRadius.all(1.2F),
               Gradient.of(accent.withAlpha(220.0F * a), accent2.withAlpha(220.0F * a), accent2.withAlpha(180.0F * a), accent.withAlpha(200.0F * a)));
         float kx = x + w * shownPct;
         DrawUtil.drawShadow(m, kx - 3.0F, trackY - 2.0F, 7.0F, 6.5F, 6.0F, BorderRadius.all(3.2F), accent.withAlpha(90.0F * a));
         DrawUtil.drawRoundedRect(m, kx - 3.0F, trackY - 2.0F, 6.0F, 6.5F, BorderRadius.all(3.2F), new ColorRGBA(248, 249, 253, 250.0F * a));

         this.hits.add(new Hit(x, y + 13.0F, w, 11.0F, () -> {
            this.slider = num;
            this.sliderX = x;
            this.sliderW = w;
            this.applySlider();
         }, null, null).clip(top, bottom));
         this.hits.add(new Hit(bx, y, boxW, 12.0F, () -> {
            this.editingNumber = num;
            this.numberBuffer = format(num);
            this.searchFocus = false;
            this.editingString = null;
            this.slider = null;
         }, null, null).clip(top, bottom));
      } else if (s instanceof ModeSetting mode) {
         ctx.drawText(font, name, x, y + 4.5F, text);
         String val = mode.get();
         float chipW = Math.min(w * 0.55F, font.width(val) + 22.0F);
         float cx = x + w - chipW;
         DrawUtil.drawRoundedRect(m, cx, y + 1.5F, chipW, 10.0F, BorderRadius.all(3.0F), accent.withAlpha(22.0F * a));
         DrawUtil.drawRoundedBorder(m, cx, y + 1.5F, chipW, 10.0F, -0.5F, BorderRadius.all(3.0F), accent.withAlpha(60.0F * a));
         ctx.drawText(font, "<", cx + 3.0F, y + 4.0F, dim);
         ctx.drawText(font, ">", cx + chipW - 3.0F - font.width(">"), y + 4.0F, dim);
         ctx.drawText(font, fit(font, val, chipW - 14.0F), cx + 7.0F, y + 4.0F,
               accent.mix(new ColorRGBA(255, 255, 255), 0.45F).withAlpha(245.0F * a));
         this.hits.add(new Hit(cx, y, chipW, 13.0F, () -> cycle(mode, 1), () -> cycle(mode, -1), null).clip(top, bottom));
      } else if (s instanceof MultiBooleanSetting multi) {
         ctx.drawText(font, name, x, y + 2.0F, text);
         float ry = y + 14.0F;
         for (MultiBooleanSetting.Value v : multi.getBooleanSettings()) {
            float on = this.smooth("multi_" + System.identityHashCode(v), v.isEnabled() ? 1.0F : 0.0F, 0.3F);
            DrawUtil.drawRoundedRect(m, x + 1.0F, ry + 2.0F, 6.0F, 6.0F, BorderRadius.all(2.0F),
                  new ColorRGBA(255, 255, 255, 14.0F * a).mix(accent.withAlpha(225.0F * a), on));
            DrawUtil.drawRoundedBorder(m, x + 1.0F, ry + 2.0F, 6.0F, 6.0F, -0.5F, BorderRadius.all(2.0F),
                  new ColorRGBA(255, 255, 255, (38.0F - 20.0F * on) * a));
            if (on > 0.1F) {
               DrawUtil.drawRoundedRect(m, x + 3.0F, ry + 4.0F, 2.0F, 2.0F, BorderRadius.all(1.0F), new ColorRGBA(255, 255, 255, 245.0F * on * a));
            }
            ctx.drawText(font, fit(font, v.getName(), w - 14.0F), x + 10.0F, ry + 2.0F, dim.mix(text, on));
            this.hits.add(new Hit(x, ry, w, 11.0F, v::toggle, null, null).clip(top, bottom));
            ry += 13.0F;
         }
      } else if (s instanceof StringSetting str) {
         ctx.drawText(font, s.getName(), x, y + 2.0F, text);
         boolean active = this.editingString == str;
         String value = str.get() + (active && System.currentTimeMillis() % 1000L < 520L ? "_" : "");
         DrawUtil.drawRoundedRect(m, x, y + 11.0F, w, 13.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, (active ? 22.0F : 10.0F) * a));
         DrawUtil.drawRoundedBorder(m, x, y + 11.0F, w, 13.0F, -0.5F, BorderRadius.all(3.0F), accent.withAlpha((active ? 140.0F : 32.0F) * a));
         ctx.drawText(font, fit(font, value.isEmpty() ? "..." : value, w - 8.0F), x + 4.0F, y + 14.5F,
               value.isEmpty() ? dim : text);
         this.hits.add(new Hit(x, y + 11.0F, w, 13.0F, () -> {
            this.editingString = str;
            this.searchFocus = false;
            this.editingNumber = null;
         }, () -> str.set(""), null).clip(top, bottom));
      } else if (s instanceof KeySetting key) {
         ctx.drawText(font, s.getName(), x, y + 4.5F, text);
         String label = this.bindingKey == key ? "..." : key.getKeyCode() <= 0 ? "none" : safeKey(key.getKeyCode());
         float kw = font.width(label) + 10.0F;
         float kx = x + w - kw;
         DrawUtil.drawRoundedRect(m, kx, y + 1.5F, kw, 10.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 14.0F * a));
         DrawUtil.drawRoundedBorder(m, kx, y + 1.5F, kw, 10.0F, -0.5F, BorderRadius.all(3.0F), accent.withAlpha(40.0F * a));
         ctx.drawText(font, label, kx + 4.0F, y + 4.0F, text);
         this.hits.add(new Hit(x, y, w, 13.0F, () -> {
            this.bindingKey = key;
            this.bindingModule = null;
            this.searchFocus = false;
         }, () -> key.setKeyCode(-1), null).clip(top, bottom));
      } else if (s instanceof ColorSetting color) {
         ctx.drawText(font, s.getName(), x, y + 4.0F, text);
         float cw = 24.0F;
         float cx = x + w - cw;
         DrawUtil.drawRoundedRect(m, cx, y + 1.0F, cw, 10.0F, BorderRadius.all(3.0F), color.getColor().withAlpha(255.0F * a));
         DrawUtil.drawRoundedBorder(m, cx, y + 1.0F, cw, 10.0F, -0.5F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 60.0F * a));
         this.hits.add(new Hit(x, y, w, 13.0F, () -> {
            this.openColor = this.openColor == color ? null : color;
         }, () -> color.setColor(theme.getColor()), null).clip(top, bottom));
         if (this.openColor == color) {
            float hy = y + 16.0F;
            int steps = 12;
            for (int i = 0; i < steps; ++i) {
               ColorRGBA h0 = ColorRGBA.fromHSB((float)i / (float)steps, 0.85F, 1.0F).withAlpha(255.0F * a);
               ColorRGBA h1 = ColorRGBA.fromHSB((float)(i + 1) / (float)steps, 0.85F, 1.0F).withAlpha(255.0F * a);
               DrawUtil.drawRect(m, x + w * (float)i / (float)steps, hy, w / (float)steps + 0.3F, 5.0F, h0.mix(h1, 0.5F));
            }
            if (this.hueDrag == color) {
               this.hueX = x;
               this.hueW = w;
               this.applyHue();
            }
            float hue = color.getColor().getHue();
            DrawUtil.drawRoundedRect(m, x + w * hue - 1.0F, hy - 1.0F, 2.0F, 7.0F, BorderRadius.all(1.0F),
                  new ColorRGBA(255, 255, 255, 255.0F * a));
            this.hits.add(new Hit(x, hy - 2.0F, w, 9.0F, () -> {
               this.hueDrag = color;
               this.hueX = x;
               this.hueW = w;
               this.applyHue();
            }, null, null).clip(top, bottom));
         }
      } else if (s instanceof ButtonSetting button) {
         DrawUtil.drawRoundedRect(m, x, y + 1.0F, w, 14.0F, BorderRadius.all(3.0F), accent.withAlpha(42.0F * a));
         DrawUtil.drawRoundedBorder(m, x, y + 1.0F, w, 14.0F, -0.5F, BorderRadius.all(3.0F), accent.withAlpha(90.0F * a));
         ctx.drawText(font, fit(font, s.getName(), w - 8.0F), x + (w - font.width(fit(font, s.getName(), w - 8.0F))) / 2.0F,
               y + 5.0F, text);
         this.hits.add(new Hit(x, y, w, 16.0F, () -> {
            if (button.getRunnable() != null) {
               button.getRunnable().run();
            }
         }, null, null).clip(top, bottom));
      } else {
         ctx.drawText(font, name, x, y + 3.5F, dim);
      }
   }

   private void drawFooter(CustomDrawContext ctx, MatrixStack m, ColorRGBA accent, ColorRGBA accent2,
                           float x, float y, float w, float h, float a) {
      DrawUtil.drawRect(m, x + 10.0F, y, w - 20.0F, 0.5F, new ColorRGBA(255, 255, 255, 12.0F * a));
      String hint = "LMB toggle   RMB bind   WHEEL scroll   ESC close";
      ctx.drawText(Fonts.REGULAR.getFont(5.4F), hint, x + 12.0F, y + 6.0F, new ColorRGBA(135, 139, 155, 190.0F * a));
      String tag = "QWEN TEST";
      ctx.drawText(Fonts.MEDIUM.getFont(5.6F), tag, x + w - 12.0F - Fonts.MEDIUM.getWidth(tag, 5.6F), y + 6.0F,
            accent.mix(accent2, 0.5F).withAlpha(210.0F * a));
   }

   private List<Module> modules(Category cat) {
      List<Module> out = new ArrayList<>();
      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         if (module.getCategory() == cat) {
            out.add(module);
         }
      }

      return out;
   }

   private List<Module> searchModules(String query) {
      String q = query.toLowerCase(Locale.ROOT);
      List<Module> out = new ArrayList<>();
      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         if (module.getName().toLowerCase(Locale.ROOT).contains(q)
               || module.getCategory().getName().toLowerCase(Locale.ROOT).contains(q)) {
            out.add(module);
         }
      }

      return out;
   }

   private float smooth(String key, float target, float speed) {
      float v = this.anim.getOrDefault(key, target);
      v += (target - v) * speed;
      if (Math.abs(target - v) < 0.002F) {
         v = target;
      }

      this.anim.put(key, v);
      return v;
   }

   private void applySlider() {
      NumberSetting num = this.slider;
      if (num == null) {
         return;
      }

      float pct = MathHelper.clamp((this.mouseX - this.sliderX) / Math.max(1.0F, this.sliderW), 0.0F, 1.0F);
      float value = num.getMin() + (num.getMax() - num.getMin()) * pct;
      float inc = num.getIncrement();
      if (inc > 0.0F) {
         value = pct >= 1.0F ? num.getMax()
               : num.getMin() + (float)Math.round((value - num.getMin()) / inc) * inc;
      }

      num.setCurrent(MathHelper.clamp(value, num.getMin(), num.getMax()));
   }

   private void applyHue() {
      ColorSetting color = this.hueDrag;
      if (color == null) {
         return;
      }

      float hue = MathHelper.clamp((this.mouseX - this.hueX) / Math.max(1.0F, this.hueW), 0.0F, 0.999F);
      ColorRGBA old = color.getColor();
      color.setColor(ColorRGBA.fromHSB(hue, Math.max(0.35F, old.getSaturation()), Math.max(0.5F, old.getBrightness()))
            .withAlpha(old.getAlpha()));
   }

   private void commitNumber() {
      if (this.editingNumber == null) {
         return;
      }

      String raw = this.numberBuffer.trim().replace(',', '.');
      if (raw.isEmpty() || raw.equals("-") || raw.equals(".") || raw.equals("-.")) {
         return;
      }

      try {
         float v = Float.parseFloat(raw);
         this.editingNumber.setCurrent(MathHelper.clamp(v, this.editingNumber.getMin(), this.editingNumber.getMax()));
      } catch (NumberFormatException ignored) {
      }
   }

   private static void cycle(ModeSetting mode, int dir) {
      List<ModeSetting.Value> values = mode.getValues();
      int index = 0;
      for (int i = 0; i < values.size(); ++i) {
         if (values.get(i).getName().equals(mode.get())) {
            index = i;
         }
      }

      if (!values.isEmpty()) {
         mode.set(values.get(Math.floorMod(index + dir, values.size())).getName());
      }
   }

   private static String format(NumberSetting num) {
      return new BigDecimal(Float.toString(num.getCurrent())).stripTrailingZeros().toPlainString();
   }

   private static String safeKey(int code) {
      String name = Keyboard.getKeyName(code);
      return name == null ? "?" : name;
   }

   private static String fit(Font font, String text, float max) {
      if (font.width(text) <= max) {
         return text;
      }

      String t = text;
      while (t.length() > 1 && font.width(t + "...") > max) {
         t = t.substring(0, t.length() - 1);
      }

      return t + "...";
   }

   private static List<String> wrap(Font font, String text, float max, int maxLines) {
      List<String> lines = new ArrayList<>();
      if (text == null || text.isEmpty()) {
         return lines;
      }

      String[] words = text.split(" ");
      StringBuilder line = new StringBuilder();
      for (String word : words) {
         String test = line.length() == 0 ? word : line + " " + word;
         if (font.width(test) > max && line.length() > 0) {
            lines.add(line.toString());
            if (lines.size() >= maxLines - 1) {
               line = new StringBuilder();
               break;
            }
            line = new StringBuilder(word);
         } else {
            line = new StringBuilder(test);
         }
      }

      if (line.length() > 0 && lines.size() < maxLines) {
         lines.add(fit(font, line.toString(), max));
      }

      return lines;
   }

   @Override
   public void close() {
      this.searchFocus = false;
      this.editingString = null;
      this.editingNumber = null;
      this.bindingModule = null;
      this.bindingKey = null;
      this.slider = null;
      this.hueDrag = null;
      this.dragging = false;
      Menu.INSTANCE.setEnabled(false);
      mc.setScreen(null);
   }

   @Override
   public boolean mouseClicked(double mx, double my, int button) {
      this.updateMouse();
      if (this.bindingModule != null || this.bindingKey != null) {
         if (this.bindingModule != null) {
            if (button == 0 || button == 1) {
               this.bindingModule = null;
            } else {
               this.bindingModule.setKeyCode(button);
               this.bindingModule = null;
               return true;
            }
         }

         if (this.bindingKey != null) {
            if (button != 0) {
               this.bindingKey.setKeyCode(button);
               this.bindingKey = null;
               return true;
            }

            this.bindingKey = null;
         }

         return true;
      }

      if (this.editingNumber != null) {
         this.commitNumber();
         this.editingNumber = null;
      }

      if (this.editingString != null) {
         this.editingString = null;
      }

      this.searchFocus = false;

      for (int i = this.hits.size() - 1; i >= 0; --i) {
         Hit hit = this.hits.get(i);
         if (hit.contains(this.mouseX, this.mouseY)) {
            Runnable action = button == 0 ? hit.left : button == 1 ? hit.right : button == 2 ? hit.middle : null;
            if (action != null) {
               action.run();
               return true;
            }
         }
      }

      return true;
   }

   @Override
   public boolean mouseReleased(double mx, double my, int button) {
      this.updateMouse();
      this.applySlider();
      this.applyHue();
      this.slider = null;
      this.hueDrag = null;
      this.dragging = false;
      return true;
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
      this.updateMouse();
      if (inRect(this.inspRect, this.mouseX, this.mouseY)) {
         this.settingsScroll -= (float)vertical * 24.0F;
      } else if (inRect(this.listRect, this.mouseX, this.mouseY)) {
         this.listScroll.put(this.category, this.listScroll.getOrDefault(this.category, 0.0F) - (float)vertical * 24.0F);
      }

      return true;
   }

   @Override
   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (this.bindingModule != null || this.bindingKey != null) {
         int code = keyCode == GLFW.GLFW_KEY_ESCAPE ? this.currentBind()
               : keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE ? -1 : keyCode;
         if (this.bindingModule != null) {
            this.bindingModule.setKeyCode(code);
         } else {
            this.bindingKey.setKeyCode(code);
         }

         this.bindingModule = null;
         this.bindingKey = null;
         return true;
      }

      if (this.editingNumber != null) {
         if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && keyCode == GLFW.GLFW_KEY_A) {
            this.numberBuffer = "";
         } else if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.editingNumber = null;
         } else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            this.commitNumber();
            this.editingNumber = null;
         } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !this.numberBuffer.isEmpty()) {
            this.numberBuffer = this.numberBuffer.substring(0, this.numberBuffer.length() - 1);
         }

         return true;
      }

      if (this.editingString != null) {
         String value = this.editingString.get();
         if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && keyCode == GLFW.GLFW_KEY_A) {
            this.editingString.set("");
         } else if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            this.editingString = null;
         } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !value.isEmpty()) {
            this.editingString.set(value.substring(0, value.length() - 1));
         }

         return true;
      }

      if (this.searchFocus) {
         if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && keyCode == GLFW.GLFW_KEY_A) {
            this.query = "";
         } else if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
            this.searchFocus = false;
         } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !this.query.isEmpty()) {
            this.query = this.query.substring(0, this.query.length() - 1);
         }

         return true;
      }

      if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == Menu.INSTANCE.getKeyCode()
            && System.currentTimeMillis() - this.openedAt > 300L) {
         this.close();
         return true;
      }

      return false;
   }

   @Override
   public boolean charTyped(char chr, int modifiers) {
      if (chr < ' ' || chr == '§') {
         return true;
      }

      if (this.editingNumber != null) {
         if (Character.isDigit(chr) || chr == '.' || chr == ',' || chr == '-' && this.numberBuffer.isEmpty()) {
            this.numberBuffer = this.numberBuffer + chr;
         }

         return true;
      }

      if (this.editingString != null) {
         this.editingString.set(this.editingString.get() + chr);
         return true;
      }

      if (this.searchFocus) {
         this.query = this.query + chr;
         return true;
      }

      if (Character.isLetterOrDigit(chr) && this.bindingModule == null && this.bindingKey == null) {
         this.searchFocus = true;
         this.query = this.query + chr;
      }

      return true;
   }

   private int currentBind() {
      return this.bindingModule != null ? this.bindingModule.getKeyCode() : this.bindingKey.getKeyCode();
   }

   private static boolean inRect(float[] r, float x, float y) {
      return x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3];
   }

   private static final class Hit {
      final float x;
      final float y;
      final float w;
      final float h;
      final Runnable left;
      final Runnable right;
      final Runnable middle;
      float clipTop = -1.0E9F;
      float clipBottom = 1.0E9F;

      Hit(float x, float y, float w, float h, Runnable left, Runnable right, Runnable middle) {
         this.x = x;
         this.y = y;
         this.w = w;
         this.h = h;
         this.left = left;
         this.right = right;
         this.middle = middle;
      }

      Hit clip(float top, float bottom) {
         this.clipTop = top;
         this.clipBottom = bottom;
         return this;
      }

      boolean contains(float px, float py) {
         return px >= this.x && px <= this.x + this.w && py >= this.y && py <= this.y + this.h
               && py >= this.clipTop && py <= this.clipBottom;
      }
   }
}
