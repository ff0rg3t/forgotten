package tech.pain.client.screens.menu.tabs;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import tech.pain.Pain;
import tech.pain.base.font.Font;
import tech.pain.base.music.LyricsService;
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
 * Клик-гуи «Tabs» и «Liquid Tabs» в духе Meteor: каждая категория — отдельное окно, окна можно таскать
 * за заголовок и сворачивать правым кликом. Модуль: левый клик — вкл/выкл, правый — раскрыть настройки
 * прямо под ним, колесо — бинд. Сверху поиск по всем модулям, снизу подсказка с описанием.
 * Liquid Tabs — окна из жидкого стекла, Tabs — глубокий чёрный.
 */
public class TabsMenuScreen extends MenuScreen {
   protected static final float SCALE = 2.0F;
   protected static final float PANEL_W = 122.0F;
   protected static final float HEAD_H = 24.0F;
   protected static final float ROW_H = 16.0F;
   // окна запоминают своё место между открытиями меню
   protected static final Map<Category, float[]> POS = new HashMap<>();
   protected static final Set<Category> COLLAPSED = new HashSet<>();
   protected final Set<Module> expanded = new HashSet<>();
   protected final Map<Object, Float> anim = new HashMap<>();
   protected final Map<Object, Float> scroll = new HashMap<>();
   protected final List<Hit> hits = new ArrayList<>();
   protected float mouseX;
   protected float mouseY;
   protected long openedAt = System.currentTimeMillis();
    protected Category dragPanel;
    protected float dragDX;
    protected float dragDY;
    protected static final float[] MUSIC_POS = new float[]{0.0F, 0.0F, 0.0F};
    protected boolean dragMusic;
    protected float dragMusicDX;
    protected float dragMusicDY;
   protected NumberSetting slider;
   protected float sliderX;
   protected float sliderW;
   protected ColorSetting hueDrag;
   protected float hueX;
   protected float hueW;
   protected final Set<ColorSetting> openColors = new HashSet<>();
   protected Module bindingModule;
   protected KeySetting bindingKey;
   protected StringSetting editing;
   protected NumberSetting editingNumber;
   protected String numberBuffer = "";
   protected boolean searchFocus;
   protected String query = "";
   protected Module hovered;

   public TabsMenuScreen() {
   }

   protected boolean liquid() {
      return Menu.INSTANCE.style.is("Liquid Tabs");
   }

   /** Стиль «Test Tabs»: окна из чёрной жидкости — тот же материал, что и у HUD «Test». */
   protected boolean testTabs() {
      return Menu.INSTANCE.style.is("Test Tabs");
   }

    /** Dark Alpha: та же компоновка Tabs, но плоские панели — без свечения и теней. */
    protected boolean darkAlpha() {
       return Menu.INSTANCE.style.is("Dark Alpha");
    }


   /** Стиль «Aurora Tabs»: та же сетка окон, но из глубокого индиго-стекла с живым северным сиянием. */
   protected boolean aurora() {
      return Menu.INSTANCE.style.is("Aurora Tabs");
   }

    /** Стиль «Maximized»: фиолетовая бездна с хроматическим кантом, сеткой, глитчами и частицами. */
    protected boolean maximized() {
       return Menu.INSTANCE.style.is("Maximized");
    }

    protected ColorRGBA max1(float a) {
       return ColorRGBA.fromHSB(this.seconds() * 0.055F % 1.0F, 0.82F, 1.0F).withAlpha(255.0F * a);
    }

    protected ColorRGBA max2(float a) {
       return ColorRGBA.fromHSB((this.seconds() * 0.055F + 0.33F) % 1.0F, 0.82F, 1.0F).withAlpha(255.0F * a);
    }

    protected ColorRGBA max3(float a) {
       return ColorRGBA.fromHSB((this.seconds() * 0.055F + 0.66F) % 1.0F, 0.82F, 1.0F).withAlpha(255.0F * a);
    }

   protected float seconds() {
      return (float)(System.currentTimeMillis() % 600000L) / 1000.0F;
   }

   protected ColorRGBA aurora1(float a) {
      return ColorRGBA.fromHSB(this.seconds() * 0.035F % 1.0F, 0.62F, 1.0F).withAlpha(255.0F * a);
   }

   protected ColorRGBA aurora2(float a) {
      return ColorRGBA.fromHSB((this.seconds() * 0.035F + 0.3F) % 1.0F, 0.62F, 1.0F).withAlpha(255.0F * a);
   }

   public void reopen() {
      this.openedAt = System.currentTimeMillis();
      this.needToClose = false;
   }

   @Override
   protected void init() {
      this.openedAt = System.currentTimeMillis();
   }

   protected static void setScale(double scale) {
      net.minecraft.client.util.Window w = mc.getWindow();
      w.scaleFactor = scale;
      int i = (int)((double)w.framebufferWidth / scale);
      w.scaledWidth = (double)w.framebufferWidth / scale > (double)i ? i + 1 : i;
      int j = (int)((double)w.framebufferHeight / scale);
      w.scaledHeight = (double)w.framebufferHeight / scale > (double)j ? j + 1 : j;
   }

   @Override
   public void render(DrawContext context, int mx, int my, float delta) {
      double saved = mc.getWindow().getScaleFactor();
      setScale(SCALE);
      Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
      RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0.0F, (float)mc.getWindow().getScaledWidth(), (float)mc.getWindow().getScaledHeight(), 0.0F, 1000.0F, 21000.0F), ProjectionType.ORTHOGRAPHIC);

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

   @Override
   public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
   }

   protected float smooth(Object key, float target, float speed) {
      float v = this.anim.getOrDefault(key, target);
      v += (target - v) * speed;
      if (Math.abs(target - v) < 0.002F) {
         v = target;
      }

      this.anim.put(key, v);
      return v;
   }

   protected void draw(CustomDrawContext ctx) {
      MatrixStack m = ctx.getMatrices();
      Vector2f mouse = GuiUtil.getMouse(SCALE);
      this.mouseX = mouse.getX();
      this.mouseY = mouse.getY();
      this.hits.clear();
      this.hovered = null;
      if (!this.searchFocus && this.editing == null) {
         PlayerInventoryComponent.updateMoveKeys();
      }

      float sw = (float)mc.getWindow().getScaledWidth();
      float sh = (float)mc.getWindow().getScaledHeight();
      float open = MathHelper.clamp((float)(System.currentTimeMillis() - this.openedAt) / 260.0F, 0.0F, 1.0F);
      float ease = 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
      Theme theme = Pain.getInstance().getThemeManager().getCurrentTheme();
      // фон: мир чуть размыт и притемнён, чтобы окна читались
       // Не используем экспериментальный fullscreen blur: при смене framebuffer он
       // мог оставить только затемнение и оборвать отрисовку панелей.
       DrawUtil.drawRect(m, 0.0F, 0.0F, sw, sh, new ColorRGBA(0, 0, 0, 70.0F * ease));
      this.drawSearch(ctx, m, theme, sw, ease);
      float x = 14.0F;
      int index = 0;

      for (Category cat : Category.values()) {
         if (cat == Category.THEMES) {
            continue;
         }

         float[] pos = POS.computeIfAbsent(cat, c -> new float[]{0.0F, 0.0F, 0.0F});
         if (pos[2] == 0.0F) {
            pos[0] = x;
            pos[1] = 38.0F;
            pos[2] = 1.0F;
         }

         x += PANEL_W + 8.0F;
         // окна выпадают по очереди
         float local = MathHelper.clamp(open * 1.6F - (float)index * 0.12F, 0.0F, 1.0F);
         float drop = 1.0F - (1.0F - local) * (1.0F - local);
         if (this.dragPanel == cat) {
            pos[0] = MathHelper.clamp(this.mouseX - this.dragDX, 0.0F, sw - PANEL_W);
            pos[1] = MathHelper.clamp(this.mouseY - this.dragDY, 0.0F, sh - HEAD_H);
         }

         this.drawPanel(ctx, m, theme, cat, pos[0], pos[1] - (1.0F - drop) * 14.0F, drop, sh);
         ++index;
      }

       if (this.darkAlpha()) {
          this.drawMusicPlayer(ctx, m, theme, sw, sh, ease);
       }

       this.drawTooltip(ctx, m, theme, sw, sh);
    }

    /** Мини-плеер: таскается за шапку независимо от вкладок, иконки из SVG-ассетов. */
    private void drawMusicPlayer(CustomDrawContext ctx, MatrixStack m, Theme theme, float sw, float sh, float a) {
       float w = PANEL_W;
       float h = 38.0F;
       float[] p = MUSIC_POS;
       if (p[2] == 0.0F) {
          float[] misc = POS.get(Category.MISC);
          p[0] = misc == null ? sw - w - 14.0F : Math.min(misc[0] + PANEL_W + 8.0F, sw - w - 6.0F);
          p[1] = misc == null ? 38.0F : misc[1];
          p[2] = 1.0F;
       }

       if (this.dragMusic) {
          p[0] = MathHelper.clamp(this.mouseX - this.dragMusicDX, 0.0F, Math.max(0.0F, sw - w));
          p[1] = MathHelper.clamp(this.mouseY - this.dragMusicDY, 0.0F, Math.max(0.0F, sh - h));
       }

       float x = p[0];
       float y = p[1];
       this.material(m, x, y, w, h, 5.0F, a, theme);

       this.hits.add(new Hit(x, y, w, 11.0F, () -> {
          this.dragMusic = true;
          this.dragMusicDX = this.mouseX - MUSIC_POS[0];
          this.dragMusicDY = this.mouseY - MUSIC_POS[1];
       }, null, null));

       Font small = Fonts.REGULAR.getFont(5.0F);
       String track = LyricsService.getTrack().isEmpty() ? "нет трека" : LyricsService.getTrack();
       ctx.drawText(small, fit(small, track, w - 12.0F), x + 6.0F, y + 3.0F, new ColorRGBA(232, 234, 242, (int)(255.0F * a)));
       ColorRGBA active = theme.getColor().withAlpha(255.0F * a);
       ColorRGBA dim = new ColorRGBA(180, 184, 196, (int)(255.0F * a));
       DrawUtil.drawTexture(m, Pain.id("icons/music/" + (LyricsService.isPlaying() ? "pause" : "note") + ".png"), x + 6.0F, y + 12.0F, 9.0F, 9.0F, active);
       DrawUtil.drawTexture(m, Pain.id("icons/music/prev.png"), x + 20.0F, y + 12.0F, 9.0F, 9.0F, dim);
       DrawUtil.drawTexture(m, Pain.id("icons/music/next.png"), x + w - 15.0F, y + 12.0F, 9.0F, 9.0F, dim);

       long len = LyricsService.getLengthMs();
       long pos = LyricsService.getPositionMs();
       float pct = len > 0L ? MathHelper.clamp((float)((double)pos / (double)len), 0.0F, 1.0F) : 0.0F;
       float bx = x + 6.0F;
       float bw = w - 12.0F;
       float by = y + 23.0F;
       DrawUtil.drawRoundedRect(m, bx, by, bw, 2.5F, BorderRadius.all(1.25F), new ColorRGBA(255, 255, 255, (int)(26.0F * a)));
       DrawUtil.drawRoundedRect(m, bx, by, Math.max(2.5F, bw * pct), 2.5F, BorderRadius.all(1.25F), active);

       this.hits.add(new Hit(x + 4.0F, y + 11.0F, 12.0F, 11.0F, LyricsService::togglePlay, null, null));
       this.hits.add(new Hit(x + 18.0F, y + 11.0F, 12.0F, 11.0F, LyricsService::previousTrack, null, null));
       this.hits.add(new Hit(x + w - 17.0F, y + 11.0F, 12.0F, 11.0F, LyricsService::nextTrack, null, null));
       this.hits.add(new Hit(bx, by - 3.0F, bw, 9.0F, () -> {
          float f = MathHelper.clamp((this.mouseX - bx) / Math.max(1.0F, bw), 0.0F, 1.0F);
          LyricsService.seekTo((long)(f * (double)Math.max(0L, len)));
       }, null, null));
    }

   protected void drawSearch(CustomDrawContext ctx, MatrixStack m, Theme theme, float sw, float a) {
      float w = 170.0F;
      float h = 16.0F;
      float x = (sw - w) / 2.0F;
      float y = 12.0F;
      float focus = this.smooth("search_focus", this.searchFocus ? 1.0F : 0.0F, 0.25F);
      this.material(m, x, y, w, h, 6.0F, a, theme);
      if (focus > 0.01F) {
         DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.6F, BorderRadius.all(6.0F), theme.getColor().withAlpha(190.0F * focus * a));
      }

      Font font = Fonts.REGULAR.getFont(6.5F);
      String shown = this.query.isEmpty() && !this.searchFocus ? "Поиск модулей..." : this.query + (this.searchFocus && System.currentTimeMillis() % 1000L < 520L ? "_" : "");
      Font lupa = Fonts.LUPA.getFont(6.0F);
      ctx.drawText(lupa, "", x + 8.0F, y + (h - lupa.height()) / 2.0F, new ColorRGBA(170, 170, 185, 220.0F * a));
      ctx.drawText(font, shown, x + 18.0F, y + 5.5F, new ColorRGBA(this.query.isEmpty() ? 150 : 235, this.query.isEmpty() ? 150 : 235, this.query.isEmpty() ? 162 : 242, 255.0F * a));
      this.hits.add(new Hit(x, y, w, h, () -> {
         this.searchFocus = true;
         this.editing = null;
      }, () -> this.query = "", null));
   }

   /** Материал окна: стекло для Liquid Tabs, глубокий чёрный для Tabs. */
    protected void material(MatrixStack m, float x, float y, float w, float h, float r, float a, Theme theme) {
      BorderRadius radius = BorderRadius.all(r);
      DrawUtil.drawRoundedRect(m, x, y, w, h, radius, new ColorRGBA(14, 16, 20, 242.0F * a));
      DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, radius, new ColorRGBA(112, 122, 138, 82.0F * a));
   }

   protected List<Module> modules(Category cat) {
      List<Module> out = new ArrayList<>();
      String q = this.query.toLowerCase(Locale.ROOT);

      for (Module module : Pain.getInstance().getModuleManager().getModules()) {
         if (module.getCategory() == cat && (q.isEmpty() || module.getName().toLowerCase(Locale.ROOT).contains(q))) {
            out.add(module);
         }
      }

      out.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
      return out;
   }

   protected void drawPanel(CustomDrawContext ctx, MatrixStack m, Theme theme, Category cat, float x, float y, float a, float sh) {
      List<Module> list = this.modules(cat);
      if (!this.query.isEmpty() && list.isEmpty()) {
         return;
      }

      boolean collapsed = COLLAPSED.contains(cat) && this.query.isEmpty();
      // высота содержимого: строки модулей плюс раскрытые настройки
      float content = 0.0F;
      if (!collapsed) {
         for (Module module : list) {
            content += ROW_H;
            float open = this.smooth("exp_" + module.getName(), this.expanded.contains(module) ? 1.0F : 0.0F, 0.25F);
            if (open > 0.0F) {
               content += this.settingsHeight(module) * open;
            }
         }

         content += 4.0F;
      }

      float maxH = Math.max(60.0F, sh - y - HEAD_H - 10.0F);
      float bodyH = Math.min(content, maxH);
      float shownH = this.smooth("body_" + cat, bodyH, 0.3F);
      float total = HEAD_H + shownH;
      this.material(m, x, y, PANEL_W, total, 6.0F, a, theme);
      float chip = 14.0F;
      float chipY = y + (HEAD_H - chip) / 2.0F;
      BorderRadius chipRadius = BorderRadius.all(4.0F);
      DrawUtil.drawRoundedRect(m, x + 7.0F, chipY, chip, chip, chipRadius,
            new ColorRGBA(28, 30, 35, 255.0F * a));
      DrawUtil.drawRoundedBorder(m, x + 7.0F, chipY, chip, chip, -0.5F, chipRadius,
            new ColorRGBA(105, 110, 122, 100.0F * a));
      ColorRGBA iconColor = new ColorRGBA(226, 229, 236, 255.0F * a);

      Font iconFont = Fonts.ICONS.getFont(8.0F);
      ctx.drawText(iconFont, cat.getIcon(), x + 7.0F + (chip - iconFont.width(cat.getIcon())) / 2.0F, chipY + (chip - iconFont.height()) / 2.0F, iconColor);
      ctx.drawText(Fonts.MEDIUM.getFont(8.0F), cat.getName(), x + 26.0F, y + (HEAD_H - 8.0F) / 2.0F + 0.5F, new ColorRGBA(246, 246, 250, 255.0F * a));
      String count = String.valueOf(list.size());
      Font small = Fonts.REGULAR.getFont(6.0F);
      float cw = small.width(count) + 8.0F;
      float countY = y + (HEAD_H - 9.0F) / 2.0F;
      float bx = x + PANEL_W - 8.0F - cw;
      DrawUtil.drawRoundedRect(m, bx, countY, cw, 9.0F, BorderRadius.all(4.5F),
            new ColorRGBA(24, 26, 31, 255.0F * a));
      DrawUtil.drawRoundedBorder(m, bx, countY, cw, 9.0F, -0.5F, BorderRadius.all(4.5F),
            new ColorRGBA(105, 110, 122, 82.0F * a));
      ctx.drawText(small, count, bx + 4.0F, countY + 2.5F,
            new ColorRGBA(215, 219, 228, 255.0F * a));

      this.hits.add(new Hit(x, y, PANEL_W, HEAD_H, () -> {
         this.dragPanel = cat;
         float[] pos = POS.get(cat);
         this.dragDX = this.mouseX - pos[0];
         this.dragDY = this.mouseY - pos[1];
      }, () -> {
         if (!COLLAPSED.remove(cat)) {
            COLLAPSED.add(cat);
         }
      }, null));
      if (shownH < 1.0F) {
         return;
      }

      float top = y + HEAD_H;
      float bottom = top + shownH;
      float max = Math.max(0.0F, content - bodyH);
      float sc = MathHelper.clamp(this.scroll.getOrDefault(cat, 0.0F), -max, 0.0F);
      this.scroll.put(cat, sc);
      float shownScroll = this.smooth("scroll_" + cat, sc, 0.3F);
      ctx.enableScissor((int)x, (int)top, (int)(x + PANEL_W), (int)bottom);
      float ry = top + 2.0F + shownScroll;

      for (Module module : list) {
         if (ry + ROW_H >= top && ry <= bottom) {
            this.drawModule(ctx, m, theme, module, x, ry, a, top, bottom);
         }

         ry += ROW_H;
         float open = this.anim.getOrDefault("exp_" + module.getName(), 0.0F);
         if (open > 0.01F) {
            float sh2 = this.settingsHeight(module);
            float visible = sh2 * open;
            if (ry + visible >= top && ry <= bottom) {
               ctx.enableScissor((int)x, (int)Math.max(top, ry), (int)(x + PANEL_W), (int)Math.min(bottom, ry + visible));
               this.drawSettings(ctx, m, theme, module, x, ry, a, Math.max(top, ry), Math.min(bottom, ry + visible));
               ctx.disableScissor();
            }

            ry += visible;
         }
      }

      ctx.disableScissor();
      this.hits.add(new Hit(x, top, PANEL_W, shownH, null, null, null).scroll(cat));
   }

   protected void drawModule(CustomDrawContext ctx, MatrixStack m, Theme theme, Module module, float x, float ry, float a, float top, float bottom) {
      boolean hover = this.mouseY >= top && this.mouseY <= bottom && GuiUtil.isHovered(x + 3.0F, ry, PANEL_W - 6.0F, ROW_H - 1.0F, this.mouseX, this.mouseY);
      if (hover) {
         this.hovered = module;
      }

      float h = this.smooth("hov_" + module.getName(), hover ? 1.0F : 0.0F, 0.25F);
      float on = module.getAnimation().getValue();
      ColorRGBA accent = theme.getColor();
      BorderRadius rowRadius = BorderRadius.all(4.0F);
      if (h > 0.01F) {
         DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F,
               rowRadius, new ColorRGBA(255, 255, 255, 12.0F * h * a));
      }
      if (on > 0.01F) {
         DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F,
               rowRadius, new ColorRGBA(38, 43, 51, 210.0F * on * a));
         DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 3.5F, 2.0F, ROW_H - 8.0F,
               BorderRadius.all(1.0F), accent.withAlpha(220.0F * on * a));
      }

      Font font = Fonts.MEDIUM.getFont(7.0F);
      ColorRGBA text = new ColorRGBA(175, 175, 188).mix(new ColorRGBA(255, 255, 255), Math.max(on, h * 0.6F)).withAlpha(255.0F * a);
      String label = this.bindingModule == module ? "Нажми клавишу..." : module.getName();
      ctx.drawText(font, label, x + 10.0F, ry + (ROW_H - 7.0F) / 2.0F, this.bindingModule == module ? accent.withAlpha(255.0F * a) : text);
      if (module.getKeyCode() > 0 && this.bindingModule != module) {
         String key = Keyboard.getKeyName(module.getKeyCode());
         if (key != null) {
            Font tiny = Fonts.MEDIUM.getFont(5.0F);
            float kw = tiny.width(key) + 6.0F;
            float kx = x + PANEL_W - 21.0F - kw;
            float ky = ry + (ROW_H - 8.0F) / 2.0F;
            DrawUtil.drawRoundedRect(m, kx, ky, kw, 8.0F, BorderRadius.all(2.5F), new ColorRGBA(255, 255, 255, 8.0F * a));
            DrawUtil.drawRoundedBorder(m, kx, ky, kw, 8.0F, -0.5F, BorderRadius.all(2.5F), new ColorRGBA(255, 255, 255, 14.0F * a));
            ctx.drawText(tiny, key, kx + 3.0F, ky + 2.3F, new ColorRGBA(165, 165, 180, 230.0F * a));
         }
      }

      if (!module.getSettings().isEmpty()) {
         // три точки: есть настройки; раскрыто — цвет темы
         float open = this.anim.getOrDefault("exp_" + module.getName(), 0.0F);
         ColorRGBA dots = new ColorRGBA(120, 120, 135).mix(accent, open).withAlpha(230.0F * a);

         for (int d = 0; d < 3; ++d) {
            DrawUtil.drawRoundedRect(m, x + PANEL_W - 15.0F + (float)d * 3.0F, ry + ROW_H / 2.0F - 1.1F, 1.6F, 1.6F, BorderRadius.all(0.8F), dots);
         }
      }

      this.hits.add(new Hit(x + 3.0F, ry, PANEL_W - 6.0F, ROW_H - 1.0F, module::toggle, () -> {
         if (!module.getSettings().isEmpty() && !this.expanded.remove(module)) {
            this.expanded.add(module);
         }
      }, () -> {
         this.bindingModule = module;
         this.bindingKey = null;
      }).clip(top, bottom));
   }

   protected List<Setting> visibleSettings(Module module) {
      List<Setting> out = new ArrayList<>();

      for (Setting s : module.getSettings()) {
         if (s.isVisible()) {
            out.add(s);
         }
      }

      return out;
   }

   protected float settingHeight(Setting s) {
      if (s instanceof NumberSetting) {
         return 20.0F;
      } else if (s instanceof MultiBooleanSetting multi) {
         return 12.0F + 10.0F * (float)multi.getBooleanSettings().size();
      } else if (s instanceof ColorSetting color && this.openColors.contains(color)) {
         return 24.0F;
      }

      return 13.0F;
   }

   protected float settingsHeight(Module module) {
      float h = 3.0F;

      for (Setting s : this.visibleSettings(module)) {
         h += this.settingHeight(s);
      }

      return h + 2.0F;
   }

   protected void drawSettings(CustomDrawContext ctx, MatrixStack m, Theme theme, Module module, float x, float y, float a, float top, float bottom) {
      float cardH = this.settingsHeight(module) - 2.0F;
      DrawUtil.drawRoundedRect(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH,
            BorderRadius.all(5.0F), new ColorRGBA(9, 11, 14, 232.0F * a));
      DrawUtil.drawRoundedBorder(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH,
            -0.5F, BorderRadius.all(5.0F), new ColorRGBA(112, 122, 138, 62.0F * a));
      DrawUtil.drawRect(m, x + 6.5F, y + 4.0F, 1.0F, Math.max(0.0F, cardH - 6.0F),
            theme.getColor().withAlpha(130.0F * a));

      float sy = y + 3.0F;

      for (Setting s : this.visibleSettings(module)) {
         float h = this.settingHeight(s);
         if (sy + h >= top && sy <= bottom) {
            this.drawSetting(ctx, m, theme, s, x + 9.0F, sy, PANEL_W - 18.0F, a, top, bottom);
         }

         sy += h;
      }
   }

   /** Стеклянные ползунки: в Liquid Tabs, Aurora Tabs и New Tabs. */
   protected boolean glassSliders() {
      return this.liquid() || this.aurora() || this instanceof NewTabsMenuScreen;
   }

   /** Ползунок из стекла: тёмный жёлоб с верхним бликом, заливка цветом темы и шарик-линза. */
   private void quietSlider(MatrixStack m, Theme theme, float x, float y, float w, float shown, float a) {
      float trackY = y + 12.0F;
      float trackH = 3.0F;
      float fill = Math.max(trackH, w * shown);
      DrawUtil.drawRoundedRect(m, x, trackY, w, trackH, BorderRadius.all(1.5F),
            new ColorRGBA(255, 255, 255, 26.0F * a));
      DrawUtil.drawRoundedRect(m, x, trackY, fill, trackH, BorderRadius.all(1.5F),
            theme.getColor().withAlpha(220.0F * a));
      float knobX = x + w * shown - 3.0F;
      DrawUtil.drawRoundedRect(m, knobX, trackY - 1.5F, 6.0F, 6.0F,
            BorderRadius.all(3.0F), new ColorRGBA(238, 240, 244, 255.0F * a));
   }

   private void glassSlider(MatrixStack m, Theme theme, float x, float y, float w, float shown, float a) {
      this.quietSlider(m, theme, x, y, w, shown, a);
   }

   private void maxSlider(MatrixStack m, float x, float y, float w, float shown, float a) {
      this.quietSlider(m, Pain.getInstance().getThemeManager().getCurrentTheme(), x, y, w, shown, a);
   }

   protected void drawSetting(CustomDrawContext ctx, MatrixStack m, Theme theme, Setting s, float x, float y, float w, float a, float top, float bottom) {
       Font font = Fonts.REGULAR.getFont(6.0F);
       ColorRGBA text = new ColorRGBA(205, 205, 215, 255.0F * a);
       ColorRGBA dim = new ColorRGBA(150, 150, 162, 230.0F * a);
       ColorRGBA accent = this.maximized() ? this.max1(1.0F) : theme.getColor();
      String name = fit(font, s.getName(), w - 42.0F);
      if (s instanceof BooleanSetting bool) {
         ctx.drawText(font, name, x, y + 3.5F, text);
         float on = this.smooth(bool, bool.isEnabled() ? 1.0F : 0.0F, 0.3F);
         float tx = x + w - 16.0F;
         float knobX = tx + 1.5F + 8.0F * on;
         DrawUtil.drawRoundedRect(m, tx, y + 2.0F, 16.0F, 8.0F, BorderRadius.all(4.0F),
               new ColorRGBA(38, 43, 51, 255.0F * a).mix(accent.withAlpha(220.0F * a), on));
         DrawUtil.drawRoundedBorder(m, tx, y + 2.0F, 16.0F, 8.0F, -0.5F,
               BorderRadius.all(4.0F), new ColorRGBA(120, 124, 136, 90.0F * a));
         DrawUtil.drawRoundedRect(m, knobX, y + 3.5F, 5.0F, 5.0F, BorderRadius.all(2.5F),
               new ColorRGBA(238, 240, 244, 255.0F * a));
         this.hits.add(new Hit(x, y, w, 12.0F, () -> bool.setEnabled(!bool.isEnabled()), null, null).clip(top, bottom));
      } else if (s instanceof NumberSetting num) {
         ctx.drawText(font, name, x, y + 2.0F, text);
         boolean numEditing = this.editingNumber == num;
         String value = numEditing ? this.numberBuffer + (System.currentTimeMillis() % 1000L < 520L ? "_" : "") : format(num);
         float boxW = 36.0F;
         float vx = x + w - boxW;
         DrawUtil.drawRoundedRect(m, vx, y + 0.5F, boxW, 11.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, (numEditing ? 26.0F : 10.0F) * a));
         DrawUtil.drawRoundedBorder(m, vx, y + 0.5F, boxW, 11.0F, -0.5F, BorderRadius.all(3.0F), accent.withAlpha((numEditing ? 150.0F : 40.0F) * a));
         String valueShown = fit(font, value, boxW - 6.0F);
         ctx.drawText(font, valueShown, vx + boxW - 3.0F - font.width(valueShown), y + 3.5F, numEditing ? text : accent.mix(new ColorRGBA(255, 255, 255), 0.35F).withAlpha(255.0F * a));
         float range = num.getMax() - num.getMin();
         if (this.slider == num) {
            this.sliderX = x;
            this.sliderW = w;
            this.applySlider();
         }

         float pct = range <= 0.0F ? 0.0F : (num.getCurrent() - num.getMin()) / range;
         float shown = this.smooth(num, pct, 0.35F);
         this.quietSlider(m, theme, x, y, w, shown, a);
         final float sx = x;
         final float swd = w;
         this.hits.add(new Hit(x - 2.0F, y + 8.0F, w + 4.0F, 11.0F, () -> {
            this.slider = num;
            this.sliderX = sx;
            this.sliderW = swd;
            this.applySlider();
         }, null, null).clip(top, bottom));
         // поле точного ввода: клик по значению — печатаешь число, Enter применяет
         this.hits.add(new Hit(vx - 1.0F, y, boxW + 2.0F, 12.0F, () -> {
            this.editingNumber = num;
            this.numberBuffer = format(num);
            this.searchFocus = false;
            this.editing = null;
            this.slider = null;
         }, null, null).clip(top, bottom));
      } else if (s instanceof ModeSetting mode) {
         ctx.drawText(font, name, x, y + 3.5F, text);
         String value = fit(font, mode.get(), w * 0.5F);
         float vw = font.width(value) + 16.0F;
         float vx = x + w - vw;
           DrawUtil.drawRoundedRect(m, vx, y + 1.5F, vw, 9.0F, BorderRadius.all(3.0F), accent.withAlpha(26.0F * a));
           DrawUtil.drawRoundedBorder(m, vx, y + 1.5F, vw, 9.0F, -0.5F, BorderRadius.all(3.0F), accent.withAlpha(70.0F * a));
         ctx.drawText(font, "<", vx + 2.5F, y + 3.5F, new ColorRGBA(150, 150, 165, 200.0F * a));
         ctx.drawText(font, ">", vx + vw - 2.5F - font.width(">"), y + 3.5F, new ColorRGBA(150, 150, 165, 200.0F * a));
         ctx.drawText(font, value, vx + 8.0F, y + 3.5F, accent.mix(new ColorRGBA(255, 255, 255), 0.45F).withAlpha(255.0F * a));
         this.hits.add(new Hit(x, y, w, 12.0F, () -> cycle(mode, 1), () -> cycle(mode, -1), null).clip(top, bottom));
      } else if (s instanceof MultiBooleanSetting multi) {
         ctx.drawText(font, name, x, y + 2.0F, text);
         float ry = y + 11.0F;

         for (MultiBooleanSetting.Value v : multi.getBooleanSettings()) {
            float on = this.smooth(v, v.isEnabled() ? 1.0F : 0.0F, 0.3F);
             if (on > 0.01F && !this.darkAlpha()) {
                DrawUtil.drawShadow(m, x + 2.0F, ry + 1.5F, 6.0F, 6.0F, 5.0F, BorderRadius.all(2.0F), accent.withAlpha(110.0F * on * a));
             }

            DrawUtil.drawRoundedRect(m, x + 2.0F, ry + 1.5F, 6.0F, 6.0F, BorderRadius.all(2.0F), new ColorRGBA(255, 255, 255, 12.0F * a).mix(accent.withAlpha(235.0F * a), on));
            DrawUtil.drawRoundedBorder(m, x + 2.0F, ry + 1.5F, 6.0F, 6.0F, -0.5F, BorderRadius.all(2.0F), new ColorRGBA(255, 255, 255, (40.0F - 25.0F * on) * a));
            if (on > 0.01F) {
               DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 3.5F, 2.0F, 2.0F, BorderRadius.all(1.0F), new ColorRGBA(255, 255, 255, 255.0F * on * a));
            }
            ctx.drawText(font, fit(font, v.getName(), w - 12.0F), x + 11.0F, ry + 2.0F, dim.mix(text, on));
            this.hits.add(new Hit(x, ry, w, 9.5F, v::toggle, null, null).clip(top, bottom));
            ry += 10.0F;
         }
      } else if (s instanceof ColorSetting color) {
         ctx.drawText(font, name, x, y + 3.5F, text);
         DrawUtil.drawRoundedRect(m, x + w - 14.0F, y + 2.5F, 14.0F, 7.0F, BorderRadius.all(2.5F), color.getColor().withAlpha(255.0F * a));
         DrawUtil.drawRoundedBorder(m, x + w - 14.0F, y + 2.5F, 14.0F, 7.0F, -0.5F, BorderRadius.all(2.5F), new ColorRGBA(255, 255, 255, 60.0F * a));
         this.hits.add(new Hit(x, y, w, 12.0F, () -> {
            if (!this.openColors.remove(color)) {
               this.openColors.add(color);
            }
         }, () -> color.setColor(theme.getColor()), null).clip(top, bottom));
         if (this.openColors.contains(color)) {
            // полоса оттенков: тянешь — меняется цвет, насыщенность и яркость сохраняются
            float hy = y + 14.0F;
            int steps = 12;

            for (int i = 0; i < steps; ++i) {
               ColorRGBA h0 = ColorRGBA.fromHSB((float)i / (float)steps, 0.85F, 1.0F).withAlpha(255.0F * a);
               ColorRGBA h1 = ColorRGBA.fromHSB((float)(i + 1) / (float)steps, 0.85F, 1.0F).withAlpha(255.0F * a);
               DrawUtil.drawRect(m, x + w * (float)i / (float)steps, hy, w / (float)steps + 0.3F, 5.0F, h0.mix(h1, 0.5F));
            }

            float hue = color.getColor().getHue();
            DrawUtil.drawRoundedRect(m, x + w * hue - 1.0F, hy - 1.0F, 2.0F, 7.0F, BorderRadius.all(1.0F), new ColorRGBA(255, 255, 255, 255.0F * a));
            if (this.hueDrag == color) {
               this.hueX = x;
               this.hueW = w;
               this.applyHue();
            }

            final float hx = x;
            final float hw = w;
            this.hits.add(new Hit(x, hy - 2.0F, w, 9.0F, () -> {
               this.hueDrag = color;
               this.hueX = hx;
               this.hueW = hw;
               this.applyHue();
            }, null, null).clip(top, bottom));
         }
      } else if (s instanceof KeySetting key) {
         ctx.drawText(font, name, x, y + 3.5F, text);
         String label = this.bindingKey == key ? "..." : key.getKeyCode() <= 0 ? "нет" : String.valueOf(Keyboard.getKeyName(key.getKeyCode()));
         float lw = font.width(label) + 8.0F;
         DrawUtil.drawRoundedRect(m, x + w - lw, y + 1.5F, lw, 9.0F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, 18.0F * a));
         ctx.drawText(font, label, x + w - lw + 4.0F, y + 3.5F, text);
         this.hits.add(new Hit(x, y, w, 12.0F, () -> {
            this.bindingKey = key;
            this.bindingModule = null;
         }, () -> key.setKeyCode(-1), null).clip(top, bottom));
      } else if (s instanceof StringSetting str) {
         boolean active = this.editing == str;
         String value = str.get() + (active && System.currentTimeMillis() % 1000L < 520L ? "_" : "");
         DrawUtil.drawRoundedRect(m, x, y + 1.0F, w, 10.5F, BorderRadius.all(3.0F), new ColorRGBA(255, 255, 255, (active ? 24.0F : 12.0F) * a));
         ctx.drawText(font, fit(font, value.isEmpty() ? s.getName() : value, w - 6.0F), x + 3.0F, y + 3.5F, value.isEmpty() ? dim : text);
         this.hits.add(new Hit(x, y, w, 12.0F, () -> {
            this.editing = str;
            this.searchFocus = false;
         }, () -> str.set(""), null).clip(top, bottom));
      } else if (s instanceof ButtonSetting button) {
         DrawUtil.drawRoundedRect(m, x, y + 1.0F, w, 10.5F, BorderRadius.all(3.0F), accent.withAlpha(50.0F * a));
         ctx.drawText(font, name, x + (w - font.width(name)) / 2.0F, y + 3.5F, text);
         this.hits.add(new Hit(x, y, w, 12.0F, () -> {
            if (button.getRunnable() != null) {
               button.getRunnable().run();
            }
         }, null, null).clip(top, bottom));
      } else {
         ctx.drawText(font, name, x, y + 3.5F, dim);
      }
   }

   protected void drawTooltip(CustomDrawContext ctx, MatrixStack m, Theme theme, float sw, float sh) {
      Module module = this.hovered;
      float show = this.smooth("tooltip", module != null ? 1.0F : 0.0F, 0.2F);
      if (module != null) {
         this.anim.put("tooltip_text", 0.0F);
         this.lastTooltip = module;
      }

      if (show < 0.02F || this.lastTooltip == null) {
         return;
      }

      String text = this.lastTooltip.getInfo().description();
      Font font = Fonts.REGULAR.getFont(6.5F);
      text = fit(font, text, sw * 0.6F);
      float w = font.width(text) + 16.0F;
      float h = 14.0F;
      float x = (sw - w) / 2.0F;
      float y = sh - 26.0F + (1.0F - show) * 6.0F;
      this.material(m, x, y, w, h, 4.0F, show, theme);
      ctx.drawText(font, text, x + 8.0F, y + 4.5F, new ColorRGBA(225, 225, 235, 255.0F * show));
   }

   protected Module lastTooltip;

   protected void applySlider() {
      NumberSetting num = this.slider;
      float pct = MathHelper.clamp((this.mouseX - this.sliderX) / Math.max(1.0F, this.sliderW), 0.0F, 1.0F);
      float value = num.getMin() + (num.getMax() - num.getMin()) * pct;
      float inc = num.getIncrement();
      if (inc > 0.0F) {
         value = pct >= 1.0F ? num.getMax()
               : num.getMin() + (float)Math.round((value - num.getMin()) / inc) * inc;
      }

      num.setCurrent(MathHelper.clamp(value, num.getMin(), num.getMax()));
   }

   protected void commitNumber() {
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

   protected void applyHue() {
      ColorSetting color = this.hueDrag;
      float hue = MathHelper.clamp((this.mouseX - this.hueX) / Math.max(1.0F, this.hueW), 0.0F, 0.999F);
      ColorRGBA old = color.getColor();
      float sat = Math.max(0.35F, old.getSaturation());
      float bri = Math.max(0.5F, old.getBrightness());
      color.setColor(ColorRGBA.fromHSB(hue, sat, bri).withAlpha(old.getAlpha()));
   }

   protected static void cycle(ModeSetting mode, int dir) {
      List<ModeSetting.Value> values = mode.getValues();
      int index = 0;

      for (int i = 0; i < values.size(); ++i) {
         if (values.get(i).getName().equals(mode.get())) {
            index = i;
         }
      }

      mode.set(values.get(Math.floorMod(index + dir, values.size())).getName());
   }

   protected static String format(NumberSetting num) {
      String inc = String.valueOf(num.getIncrement());
      int scale = inc.contains(".") && !inc.endsWith(".0") ? inc.split("\\.")[1].length() : 0;
      String rounded = String.format(Locale.US, "%." + Math.min(scale, 3) + "f", num.getCurrent());
      // число, введённое вручную точнее шага ползунка, показываем как есть
      if (Math.abs(Float.parseFloat(rounded) - num.getCurrent()) > 1.0E-5F) {
         String exact = String.format(Locale.US, "%.4f", num.getCurrent());
         return exact.replaceAll("0+$", "").replaceAll("\\.$", "");
      }

      return rounded;
   }

   protected static String fit(Font font, String text, float max) {
      if (font.width(text) <= max) {
         return text;
      }

      String t = text;

      while (t.length() > 1 && font.width(t + "...") > max) {
         t = t.substring(0, t.length() - 1);
      }

      return t + "...";
   }

   @Override
   public boolean mouseClicked(double mx, double my, int button) {
      this.searchFocus = false;
      this.editing = null;
      if (this.editingNumber != null) {
         this.commitNumber();
         this.editingNumber = null;
      }
      if (this.bindingModule != null || this.bindingKey != null) {
         // ЛКМ и ПКМ отменяют ожидание, СКМ (2) и боковые кнопки (3+) назначаются как бинд — как в стилях Rock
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

      for (int i = this.hits.size() - 1; i >= 0; --i) {
         Hit hit = this.hits.get(i);
         if (hit.contains(this.mouseX, this.mouseY)) {
            Runnable action = button == 0 ? hit.left : button == 1 ? hit.right : button == 2 ? hit.middle : null;
            if (action != null) {
               action.run();
               return true;
            }

            if (hit.scrollOf == null) {
               return true;
            }
         }
      }

      return true;
   }

   @Override
   public boolean mouseReleased(double mx, double my, int button) {
       this.dragPanel = null;
       this.dragMusic = false;
       this.slider = null;
       this.hueDrag = null;
       return true;
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
      for (int i = this.hits.size() - 1; i >= 0; --i) {
         Hit hit = this.hits.get(i);
         if (hit.scrollOf != null && hit.contains(this.mouseX, this.mouseY)) {
            this.scroll.put(hit.scrollOf, this.scroll.getOrDefault(hit.scrollOf, 0.0F) + (float)vertical * 24.0F);
            return true;
         }
      }

      return true;
   }

   @Override
   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (this.editingNumber != null) {
         if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.editingNumber = null;
         } else if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            this.commitNumber();
            this.editingNumber = null;
         } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !this.numberBuffer.isEmpty()) {
            this.numberBuffer = this.numberBuffer.substring(0, this.numberBuffer.length() - 1);
         }

         return true;
      }

      if (this.bindingModule != null || this.bindingKey != null) {
         int code = keyCode == GLFW.GLFW_KEY_ESCAPE ? this.currentBind() : keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE ? -1 : keyCode;
         if (this.bindingModule != null) {
            this.bindingModule.setKeyCode(code);
         } else {
            this.bindingKey.setKeyCode(code);
         }

         this.bindingModule = null;
         this.bindingKey = null;
         return true;
      }

      if (this.editing != null) {
         String value = this.editing.get();
         if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            this.editing = null;
         } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !value.isEmpty()) {
            this.editing.set(value.substring(0, value.length() - 1));
         }

         return true;
      }

      if (this.searchFocus) {
         if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
            this.searchFocus = false;
         } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !this.query.isEmpty()) {
            this.query = this.query.substring(0, this.query.length() - 1);
         }

         return true;
      }

      if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == Menu.INSTANCE.getKeyCode() && System.currentTimeMillis() - this.openedAt > 300L) {
         this.close();
         return true;
      }

      return false;
   }

   protected int currentBind() {
      return this.bindingModule != null ? this.bindingModule.getKeyCode() : this.bindingKey.getKeyCode();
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

      if (this.editing != null) {
         this.editing.set(this.editing.get() + chr);
      } else if (this.searchFocus) {
         this.query = this.query + chr;
      } else if (Character.isLetterOrDigit(chr) && this.bindingModule == null && this.bindingKey == null) {
         // начал печатать — сразу поиск
         this.searchFocus = true;
         this.query = this.query + chr;
      }

      return true;
   }

   @Override
   public void close() {
      this.searchFocus = false;
      this.editing = null;
      this.editingNumber = null;
      this.numberBuffer = "";
      this.bindingModule = null;
      this.bindingKey = null;
       this.dragPanel = null;
       this.dragMusic = false;
       this.slider = null;
       Menu.INSTANCE.setEnabled(false);
      mc.setScreen(null);
   }

   @Override
   public boolean shouldPause() {
      return false;
   }

   protected static final class Hit {
      final float x;
      final float y;
      final float w;
      final float h;
      final Runnable left;
      final Runnable right;
      final Runnable middle;
      float clipTop = -1.0E9F;
      float clipBottom = 1.0E9F;
      Object scrollOf;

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

      Hit scroll(Object cat) {
         this.scrollOf = cat;
         return this;
      }

      boolean contains(float mx, float my) {
         return my >= this.clipTop && my <= this.clipBottom && mx >= this.x && mx <= this.x + this.w && my >= this.y && my <= this.y + this.h;
      }
   }
}
