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
      if (focus > 0.01F && !this.darkAlpha()) {
         DrawUtil.drawShadow(m, x, y, w, h, 12.0F, BorderRadius.all(6.0F), theme.getColor().withAlpha(70.0F * focus * a));
      }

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
      ColorRGBA clear = new ColorRGBA(255, 255, 255, 0);
      if (this.liquid()) {
         DrawUtil.drawShadow(m, x, y + 1.0F, w, h, 14.0F, radius, new ColorRGBA(0, 0, 0, 70.0F * a));
         DrawUtil.drawRoundedRect(m, x, y, w, h, radius, new ColorRGBA(16, 20, 30, 130.0F * a));
         ColorRGBA hi = new ColorRGBA(255, 255, 255, 44.0F * a);
         DrawUtil.drawRoundedRect(m, x + 1.0F, y + 0.75F, w - 2.0F, Math.min(h * 0.4F, 12.0F), BorderRadius.top(r, r), Gradient.of(hi, clear, hi, clear));
         DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, radius, new ColorRGBA(255, 255, 255, 80.0F * a));
      } else if (this.testTabs()) {
         // чёрная жидкость: край ползёт волной, по поверхности скользит блик, кант светится темой
         float sec = (float)(System.currentTimeMillis() % 3600000L) / 1000.0F;
         DrawUtil.drawShadow(m, x, y + 2.0F, w, h, 16.0F, radius, new ColorRGBA(0, 0, 0, 170.0F * a));
         DrawUtil.drawLiquidPanel(m, x, y, w, h, radius, sec,
               new ColorRGBA(0, 0, 0, 240.0F * a),
               theme.getColor().withAlpha((int)(160.0F * a)),
               new ColorRGBA(255, 255, 255, (int)(70.0F * a)));
       } else if (this.darkAlpha()) {
          // Dark Alpha: плоская тёмная панель — заливка и тонкая кромка, без свечения и теней
          BorderRadius flat = BorderRadius.all(r);
           DrawUtil.drawRoundedRect(m, x, y, w, h, flat, new ColorRGBA(14, 15, 18, 214.0F * a));
           DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, flat, new ColorRGBA(96, 100, 110, 95.0F * a));
       } else if (this.maximized()) {
           // Maximized: фиолетовая бездна, хроматический кант, сетка, глитч-срезы и плавающие частицы
           float sec = this.seconds();
           float ph = x * 0.0025F + y * 0.0017F;
           ColorRGBA h1 = ColorRGBA.fromHSB((sec * 0.055F + ph) % 1.0F, 0.82F, 1.0F).withAlpha(255.0F * a);
           ColorRGBA h2 = ColorRGBA.fromHSB((sec * 0.055F + ph + 0.33F) % 1.0F, 0.82F, 1.0F).withAlpha(255.0F * a);
           ColorRGBA h3 = ColorRGBA.fromHSB((sec * 0.055F + ph + 0.66F) % 1.0F, 0.82F, 1.0F).withAlpha(255.0F * a);
           ColorRGBA none = new ColorRGBA(255, 255, 255, 0);
           float pulse = 0.5F + 0.5F * (float)Math.sin(sec * 2.4F + ph * 7.0F);
           DrawUtil.drawShadow(m, x + 1.0F, y + 2.0F, w, h, 18.0F, radius, new ColorRGBA(0, 0, 0, 195.0F * a));
           DrawUtil.drawShadow(m, x, y, w, h, 26.0F, radius, h1.withAlpha((10.0F + 18.0F * pulse) * a));
           DrawUtil.drawRoundedRect(m, x, y, w, h, radius, Gradient.of(
                 new ColorRGBA(16, 9, 34, 248.0F * a), new ColorRGBA(4, 3, 12, 250.0F * a),
                 new ColorRGBA(24, 8, 38, 248.0F * a), new ColorRGBA(3, 2, 10, 250.0F * a)));
           ColorRGBA grid = h2.withAlpha(14.0F * a);
           for (float gy = y + 6.0F; gy < y + h - 3.0F; gy += 9.0F) {
              DrawUtil.drawRect(m, x + 3.0F, gy, w - 6.0F, 0.5F, grid);
           }

           for (float gx = x + 6.0F; gx < x + w - 3.0F; gx += 11.0F) {
              DrawUtil.drawRect(m, gx, y + 3.0F, 0.5F, h - 6.0F, grid);
           }

           float band = Math.min(h * 0.42F, 24.0F);
           DrawUtil.drawRoundedRect(m, x + 1.0F, y + 0.8F, w - 2.0F, band, BorderRadius.top(r, r), Gradient.of(h1.withAlpha(36.0F * a), h2.withAlpha(18.0F * a), h3.withAlpha(30.0F * a), none));
           for (int i = 0; i < 2; i++) {
              float g = (float)Math.sin(sec * (1.7F + i * 0.6F) + ph + i * 2.3F);
              if (g > 0.72F) {
                 float gy = y + 4.0F + (h - 8.0F) * (0.5F + 0.5F * (float)Math.sin(sec * 0.9F + i * 1.7F));
                 float gw = Math.max(10.0F, w * (0.2F + 0.3F * g));
                 float gx = x + 2.0F + (w - gw - 4.0F) * (0.5F + 0.5F * (float)Math.cos(sec * 1.3F + i));
                 DrawUtil.drawRect(m, gx, gy, gw, i == 0 ? 1.0F : 2.0F, (i == 0 ? h1 : h3).withAlpha(26.0F * a));
              }
           }

           float beamW = Math.max(18.0F, w * 0.33F);
           float beamX = x + 1.0F + (w - beamW - 2.0F) * (0.5F + 0.5F * (float)Math.sin(sec * 1.05F + ph));
           DrawUtil.drawShadow(m, beamX, y - 0.6F, beamW, 3.0F, 10.0F, BorderRadius.all(1.5F), h2.withAlpha(105.0F * a));
           DrawUtil.drawRoundedRect(m, beamX, y + 0.3F, beamW, 1.1F, BorderRadius.all(0.55F), Gradient.of(none, none, h1.withAlpha(235.0F * a), h3.withAlpha(150.0F * a)));
           DrawUtil.drawRoundedBorder(m, x - 0.5F, y, w + 1.0F, h, -0.5F, radius, h1.withAlpha((72.0F + 55.0F * pulse) * a));
           DrawUtil.drawRoundedBorder(m, x + 0.5F, y, w - 1.0F, h, -0.5F, radius, h2.withAlpha((52.0F + 40.0F * pulse) * a));
           DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, radius, new ColorRGBA(255, 255, 255, (26.0F + 18.0F * pulse) * a));
           float cl = Math.min(9.0F, Math.min(w, h) * 0.14F);
           ColorRGBA corner = h3.withAlpha(210.0F * a);
           DrawUtil.drawRect(m, x + 2.0F, y + 2.0F, cl, 1.2F, corner);
           DrawUtil.drawRect(m, x + 2.0F, y + 2.0F, 1.2F, cl, corner);
           DrawUtil.drawRect(m, x + w - cl - 2.0F, y + 2.0F, cl, 1.2F, corner);
           DrawUtil.drawRect(m, x + w - 3.2F, y + 2.0F, 1.2F, cl, corner);
           for (int i = 0; i < 4; i++) {
              float tw = 0.5F + 0.5F * (float)Math.sin(sec * (1.3F + i * 0.4F) + i * 2.0F);
              float px = x + 4.0F + (w - 8.0F) * (0.5F + 0.5F * (float)Math.sin(sec * (0.37F + i * 0.09F) + i * 1.8F));
              float py = y + 4.0F + (h - 8.0F) * (0.5F + 0.5F * (float)Math.cos(sec * (0.43F + i * 0.12F) + i * 2.4F));
              DrawUtil.drawRoundedRect(m, px, py, 1.3F, 1.3F, BorderRadius.all(0.65F), (i % 2 == 0 ? h1 : h3).withAlpha((40.0F + 70.0F * tw) * a));
           }
        } else if (this.aurora()) {
          // индиго-стекло: сверху ползёт северное сияние, по кромке бежит искра
         float sec = this.seconds();
         ColorRGBA a1 = this.aurora1(a);
         ColorRGBA a2 = this.aurora2(a);
         ColorRGBA none = new ColorRGBA(255, 255, 255, 0);
         DrawUtil.drawShadow(m, x, y + 2.0F, w, h, 20.0F, radius, new ColorRGBA(0, 0, 0, 170.0F * a));
         DrawUtil.drawShadow(m, x, y, w, h, 26.0F, radius, a1.withAlpha(20.0F * a));
         DrawUtil.drawRoundedRect(m, x, y, w, h, radius, Gradient.of(new ColorRGBA(16, 15, 34, 244.0F * a), new ColorRGBA(7, 7, 16, 248.0F * a), new ColorRGBA(16, 15, 34, 244.0F * a), new ColorRGBA(7, 7, 16, 248.0F * a)));
         float band = Math.min(h * 0.45F, 26.0F);
         DrawUtil.drawRoundedRect(m, x + 1.0F, y + 1.0F, w - 2.0F, band, BorderRadius.top(r, r), Gradient.of(a1.withAlpha(44.0F * a), none, a2.withAlpha(32.0F * a), none));
         float sp = 0.5F + 0.5F * (float)Math.sin(sec * 0.9F + x * 0.01F);
         float sparkW = Math.max(18.0F, w * 0.35F);
         float sparkX = x + 2.0F + (w - sparkW - 4.0F) * sp;
         DrawUtil.drawShadow(m, sparkX, y - 1.0F, sparkW, 3.0F, 8.0F, BorderRadius.all(1.5F), a1.withAlpha(80.0F * a));
         DrawUtil.drawRoundedRect(m, sparkX, y + 0.4F, sparkW, 1.0F, BorderRadius.all(0.5F), Gradient.of(none, none, a1.withAlpha(220.0F * a), a2.withAlpha(140.0F * a)));
         DrawUtil.drawRoundedBorder(m, x + 0.5F, y + 0.5F, w - 1.0F, h - 1.0F, -0.5F, radius, new ColorRGBA(255, 255, 255, 18.0F * a));
         DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, radius, a2.withAlpha(52.0F * a));
      } else {
         DrawUtil.drawShadow(m, x, y + 2.0F, w, h, 16.0F, radius, new ColorRGBA(0, 0, 0, 165.0F * a));
         ColorRGBA top = new ColorRGBA(15, 15, 19, 246.0F * a);
         ColorRGBA low = new ColorRGBA(7, 7, 10, 246.0F * a);
         DrawUtil.drawRoundedRect(m, x, y, w, h, radius, Gradient.of(top, low, top, low));
         ColorRGBA sheen = new ColorRGBA(255, 255, 255, 9.0F * a);
         DrawUtil.drawRoundedRect(m, x + 0.5F, y + 0.5F, w - 1.0F, Math.min(h * 0.4F, 10.0F), BorderRadius.top(r, r), Gradient.of(sheen, clear, sheen, clear));
         DrawUtil.drawRect(m, x + r, y + 0.6F, w - 2.0F * r, 0.6F, new ColorRGBA(255, 255, 255, 16.0F * a));
         DrawUtil.drawRoundedBorder(m, x, y, w, h, -0.5F, radius, new ColorRGBA(255, 255, 255, 17.0F * a));
      }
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
      ColorRGBA c1 = theme.getColor().withAlpha(255.0F * a);
      ColorRGBA c2 = theme.getSecondColor().withAlpha(255.0F * a);
      // заголовок: иконка в плашке цвета темы, название, число модулей, линия со свечением
      float chip = 14.0F;
      float chipY = y + (HEAD_H - chip) / 2.0F;
       ColorRGBA iconColor;
        if (this.darkAlpha()) {
           BorderRadius chipRadius = BorderRadius.all(4.0F);
           DrawUtil.drawRoundedRect(m, x + 7.0F, chipY, chip, chip, chipRadius, new ColorRGBA(28, 30, 35, 255.0F * a));
           DrawUtil.drawRoundedBorder(m, x + 7.0F, chipY, chip, chip, -0.5F, chipRadius, new ColorRGBA(105, 110, 122, 120.0F * a));
          iconColor = new ColorRGBA(226, 229, 236, 255.0F * a);
        } else if (this.maximized()) {
           // хроматическая линза: три смещённых кольца и светящееся ядро
           BorderRadius orb = BorderRadius.all(chip / 2.0F);
           DrawUtil.drawShadow(m, x + 6.0F, chipY, chip, chip, 11.0F, orb, this.max2(0.55F * a));
           DrawUtil.drawRoundedRect(m, x + 6.0F, chipY, chip, chip, orb, Gradient.of(this.max1(a), this.max2(a), this.max3(a), this.max1(a)));
           DrawUtil.drawRoundedBorder(m, x + 5.4F, chipY - 0.6F, chip + 1.2F, chip + 1.2F, -0.5F, BorderRadius.all((chip + 1.2F) / 2.0F), this.max3(0.85F * a));
           DrawUtil.drawRoundedBorder(m, x + 6.0F, chipY, chip, chip, -0.5F, orb, new ColorRGBA(255, 255, 255, 170.0F * a));
           DrawUtil.drawRoundedRect(m, x + 6.0F + chip / 2.0F - 1.3F, chipY + chip / 2.0F - 1.3F, 2.6F, 2.6F, BorderRadius.all(1.3F), new ColorRGBA(255, 255, 255, 255.0F * a));
           iconColor = new ColorRGBA(10, 5, 22, 255.0F * a);
        } else if (this.aurora()) {
           // круглая линза с переливом вместо квадратной плашки

         ColorRGBA a1 = this.aurora1(a);
         ColorRGBA a2 = this.aurora2(a);
         BorderRadius orb = BorderRadius.all(chip / 2.0F);
         DrawUtil.drawShadow(m, x + 7.0F, chipY, chip, chip, 10.0F, orb, a1.withAlpha(90.0F * a));
         DrawUtil.drawRoundedRect(m, x + 7.0F, chipY, chip, chip, orb, Gradient.of(a1.withAlpha(220.0F * a), a2.withAlpha(220.0F * a), a2.withAlpha(220.0F * a), a1.withAlpha(220.0F * a)));
         DrawUtil.drawRoundedBorder(m, x + 7.0F, chipY, chip, chip, -0.5F, orb, new ColorRGBA(255, 255, 255, 90.0F * a));
         iconColor = new ColorRGBA(10, 10, 20, 255.0F * a);
      } else {
         DrawUtil.drawShadow(m, x + 7.0F, chipY, chip, chip, 8.0F, BorderRadius.all(4.0F), theme.getColor().withAlpha(60.0F * a));
         DrawUtil.drawRoundedRect(m, x + 7.0F, chipY, chip, chip, BorderRadius.all(4.0F), Gradient.of(theme.getColor().withAlpha(70.0F * a), theme.getSecondColor().withAlpha(40.0F * a), theme.getColor().withAlpha(70.0F * a), theme.getSecondColor().withAlpha(40.0F * a)));
         DrawUtil.drawRoundedBorder(m, x + 7.0F, chipY, chip, chip, -0.5F, BorderRadius.all(4.0F), theme.getColor().withAlpha(110.0F * a));
         iconColor = theme.getColor().mix(new ColorRGBA(255, 255, 255), 0.35F).withAlpha(255.0F * a);
      }

      Font iconFont = Fonts.ICONS.getFont(8.0F);
      ctx.drawText(iconFont, cat.getIcon(), x + 7.0F + (chip - iconFont.width(cat.getIcon())) / 2.0F, chipY + (chip - iconFont.height()) / 2.0F, iconColor);
      ctx.drawText(Fonts.MEDIUM.getFont(8.0F), cat.getName(), x + 26.0F, y + (HEAD_H - 8.0F) / 2.0F + 0.5F, new ColorRGBA(246, 246, 250, 255.0F * a));
      String count = String.valueOf(list.size());
      Font small = Fonts.REGULAR.getFont(6.0F);
      float cw = small.width(count) + 8.0F;
      float countY = y + (HEAD_H - 9.0F) / 2.0F;
       if (this.darkAlpha()) {
          float bx = x + PANEL_W - 8.0F - cw;
           DrawUtil.drawRoundedRect(m, bx, countY, cw, 9.0F, BorderRadius.all(4.5F), new ColorRGBA(24, 26, 31, 255.0F * a));
           DrawUtil.drawRoundedBorder(m, bx, countY, cw, 9.0F, -0.5F, BorderRadius.all(4.5F), new ColorRGBA(105, 110, 122, 100.0F * a));
          ctx.drawText(small, count, bx + 4.0F, countY + 2.5F, new ColorRGBA(215, 219, 228, 255.0F * a));
        } else if (this.maximized()) {
           float bx = x + PANEL_W - 8.0F - cw;
           DrawUtil.drawShadow(m, bx, countY, cw, 9.0F, 7.0F, BorderRadius.all(4.5F), this.max1(0.4F * a));
           DrawUtil.drawRoundedRect(m, bx, countY, cw, 9.0F, BorderRadius.all(4.5F), new ColorRGBA(7, 4, 18, 225.0F * a));
           DrawUtil.drawRoundedBorder(m, bx - 0.4F, countY - 0.4F, cw + 0.8F, 9.8F, -0.5F, BorderRadius.all(4.9F), this.max2(0.85F * a));
           ctx.drawText(small, count, bx + 4.0F, countY + 2.5F, this.max3(a));
        } else if (this.aurora()) {
           ColorRGBA a1 = this.aurora1(a);
           DrawUtil.drawRoundedRect(m, x + PANEL_W - 8.0F - cw, countY, cw, 9.0F, BorderRadius.all(4.5F), a1.withAlpha(28.0F * a));
         DrawUtil.drawRoundedBorder(m, x + PANEL_W - 8.0F - cw, countY, cw, 9.0F, -0.5F, BorderRadius.all(4.5F), a1.withAlpha(90.0F * a));
         ctx.drawText(small, count, x + PANEL_W - 8.0F - cw + 4.0F, countY + 2.5F, new ColorRGBA(235, 235, 250, 255.0F * a));
      } else {
         DrawUtil.drawRoundedRect(m, x + PANEL_W - 8.0F - cw, countY, cw, 9.0F, BorderRadius.all(4.5F), new ColorRGBA(255, 255, 255, 12.0F * a));
         DrawUtil.drawRoundedBorder(m, x + PANEL_W - 8.0F - cw, countY, cw, 9.0F, -0.5F, BorderRadius.all(4.5F), new ColorRGBA(255, 255, 255, 14.0F * a));
         ctx.drawText(small, count, x + PANEL_W - 8.0F - cw + 4.0F, countY + 2.5F, new ColorRGBA(215, 215, 225, 230.0F * a));
      }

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
      ColorRGBA aur1 = ColorRGBA.fromHSB((this.seconds() * 0.035F + (float)(module.getName().hashCode() & 0xFF) / 255.0F * 0.12F) % 1.0F, 0.62F, 1.0F);
      ColorRGBA aur2 = ColorRGBA.fromHSB((this.seconds() * 0.035F + 0.3F + (float)(module.getName().hashCode() & 0xFF) / 255.0F * 0.12F) % 1.0F, 0.62F, 1.0F);
       if (this.darkAlpha()) {
          if (h > 0.01F) {
              DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, 10.0F * h * a));
          }

          if (on > 0.01F) {
              DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, 18.0F * on * a));
           }
        } else if (this.maximized()) {
           float sec = this.seconds();
           float ph = (float)(module.getName().hashCode() & 0xFF) / 255.0F;
           ColorRGBA c1 = ColorRGBA.fromHSB((sec * 0.055F + ph * 0.15F) % 1.0F, 0.82F, 1.0F);
           ColorRGBA c2 = ColorRGBA.fromHSB((sec * 0.055F + ph * 0.15F + 0.33F) % 1.0F, 0.82F, 1.0F);
           ColorRGBA c3 = ColorRGBA.fromHSB((sec * 0.055F + ph * 0.15F + 0.66F) % 1.0F, 0.82F, 1.0F);
           ColorRGBA none = new ColorRGBA(255, 255, 255, 0);
           if (h > 0.01F) {
              DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, BorderRadius.all(5.0F), Gradient.of(c1.withAlpha(20.0F * h * a), none, c2.withAlpha(14.0F * h * a), none));
              DrawUtil.drawRoundedBorder(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, -0.4F, BorderRadius.all(5.0F), c3.withAlpha(70.0F * h * a));
           }

           if (on > 0.01F) {
              DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, BorderRadius.all(5.0F), Gradient.of(c1.withAlpha(36.0F * on * a), c2.withAlpha(16.0F * on * a), c3.withAlpha(28.0F * on * a), none));
              float sx = x + 5.0F + (PANEL_W - 12.0F) * ((sec * 0.4F + ph) % 1.0F);
              DrawUtil.drawRoundedRect(m, sx, ry + 1.2F, 2.0F, ROW_H - 3.0F, BorderRadius.all(1.0F), Gradient.of(none, c1.withAlpha(110.0F * on * a), c2.withAlpha(90.0F * on * a), none));
              float dy = ry + ROW_H / 2.0F - 2.0F;
              DrawUtil.drawShadow(m, x + 3.6F, dy - 0.7F, 5.4F, 5.4F, 8.0F, BorderRadius.all(2.7F), c2.withAlpha(180.0F * on * a));
              DrawUtil.drawRoundedRect(m, x + 4.3F, dy, 4.0F, 4.0F, BorderRadius.all(2.0F), Gradient.of(c1.withAlpha(255.0F * on * a), c2.withAlpha(255.0F * on * a), c3.withAlpha(255.0F * on * a), c1.withAlpha(255.0F * on * a)));
              DrawUtil.drawRoundedRect(m, x + 5.1F, dy + 0.8F, 2.4F, 2.4F, BorderRadius.all(1.2F), new ColorRGBA(255, 255, 255, 255.0F * on * a));
              float laserW = (PANEL_W - 20.0F) * on;
              DrawUtil.drawShadow(m, x + 10.0F, ry + ROW_H - 2.0F, laserW, 2.0F, 6.0F, BorderRadius.all(1.0F), c2.withAlpha(120.0F * on * a));
              DrawUtil.drawRoundedRect(m, x + 10.0F, ry + ROW_H - 1.8F, laserW, 0.9F, BorderRadius.all(0.45F), Gradient.of(c1.withAlpha(60.0F * on * a), c2.withAlpha(240.0F * on * a), c3.withAlpha(160.0F * on * a), none));
           }
        } else if (this.aurora()) {
           if (h > 0.01F) {
              ColorRGBA none = new ColorRGBA(255, 255, 255, 0);
              DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, BorderRadius.all(5.0F), Gradient.of(aur1.withAlpha(20.0F * h * a), none, aur2.withAlpha(14.0F * h * a), none));
         }

         if (on > 0.01F) {
            ColorRGBA none = new ColorRGBA(255, 255, 255, 0);
            DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, BorderRadius.all(5.0F), Gradient.of(aur1.withAlpha(34.0F * on * a), none, aur2.withAlpha(20.0F * on * a), none));
            float dy = ry + ROW_H / 2.0F - 1.9F;
            DrawUtil.drawShadow(m, x + 3.6F, dy - 0.6F, 5.0F, 5.0F, 7.0F, BorderRadius.all(2.5F), aur1.withAlpha(150.0F * on * a));
            DrawUtil.drawRoundedRect(m, x + 4.6F, dy, 3.8F, 3.8F, BorderRadius.all(1.9F), Gradient.of(aur1.withAlpha(255.0F * on * a), aur2.withAlpha(255.0F * on * a), aur2.withAlpha(255.0F * on * a), aur1.withAlpha(255.0F * on * a)));
            DrawUtil.drawRoundedBorder(m, x + 4.6F, dy, 3.8F, 3.8F, -0.4F, BorderRadius.all(1.9F), new ColorRGBA(255, 255, 255, 120.0F * on * a));
            DrawUtil.drawRoundedRect(m, x + 10.0F, ry + ROW_H - 1.7F, (PANEL_W - 20.0F) * on, 0.8F, BorderRadius.all(0.4F), Gradient.of(none, none, aur1.withAlpha(190.0F * on * a), aur2.withAlpha(90.0F * on * a)));
         }
      } else {
         if (h > 0.01F) {
            DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, 9.0F * h * a));
         }

         if (on > 0.01F) {
            ColorRGBA from = accent.withAlpha(46.0F * on * a);
            ColorRGBA to = theme.getSecondColor().withAlpha(0.0F);
            DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 0.5F, PANEL_W - 8.0F, ROW_H - 2.0F, BorderRadius.all(4.0F), Gradient.of(from, from, to, to));
            DrawUtil.drawShadow(m, x + 4.0F, ry + 3.5F, 2.0F, ROW_H - 8.0F, 6.0F, BorderRadius.all(1.0F), accent.withAlpha(150.0F * on * a));
            DrawUtil.drawRoundedRect(m, x + 4.0F, ry + 3.5F, 2.0F, ROW_H - 8.0F, BorderRadius.all(1.0F), Gradient.of(accent.withAlpha(255.0F * on * a), theme.getSecondColor().withAlpha(255.0F * on * a), accent.withAlpha(255.0F * on * a), theme.getSecondColor().withAlpha(255.0F * on * a)));
         }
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
        if (this.darkAlpha()) {
           DrawUtil.drawRoundedRect(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH, BorderRadius.all(5.0F), new ColorRGBA(9, 10, 13, 232.0F * a));
           DrawUtil.drawRoundedBorder(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH, -0.5F, BorderRadius.all(5.0F), new ColorRGBA(105, 110, 122, 80.0F * a));
           DrawUtil.drawRect(m, x + 6.5F, y + 4.0F, 1.0F, Math.max(0.0F, cardH - 6.0F), theme.getColor().withAlpha(120.0F * a));
        } else if (this.maximized()) {
           ColorRGBA c1 = this.max1(a);
           ColorRGBA c2 = this.max2(a);
           ColorRGBA c3 = this.max3(a);
           ColorRGBA none = new ColorRGBA(255, 255, 255, 0);
           DrawUtil.drawShadow(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH, 10.0F, BorderRadius.all(6.0F), c1.withAlpha(30.0F * a));
           DrawUtil.drawRoundedRect(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH, BorderRadius.all(6.0F), new ColorRGBA(7, 5, 18, 205.0F * a));
           for (float gy = y + 5.0F; gy < y + cardH; gy += 7.0F) {
              DrawUtil.drawRect(m, x + 7.0F, gy, PANEL_W - 14.0F, 0.5F, c2.withAlpha(10.0F * a));
           }

           DrawUtil.drawRoundedBorder(m, x + 4.5F, y + 0.5F, PANEL_W - 9.0F, cardH + 1.0F, -0.5F, BorderRadius.all(6.5F), c2.withAlpha(90.0F * a));
           DrawUtil.drawRoundedRect(m, x + 6.0F, y + 2.0F, PANEL_W - 12.0F, 0.8F, BorderRadius.all(0.4F), Gradient.of(none, c1.withAlpha(220.0F * a), c2.withAlpha(220.0F * a), none));
           DrawUtil.drawRoundedRect(m, x + 6.5F, y + 4.0F, 0.8F, Math.max(0.0F, cardH - 6.0F), BorderRadius.all(0.4F), c3.withAlpha(150.0F * a));
        } else if (this.aurora()) {
           ColorRGBA a1 = this.aurora1(a);
           DrawUtil.drawRoundedRect(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH, BorderRadius.all(6.0F), new ColorRGBA(9, 9, 20, 178.0F * a));
          DrawUtil.drawRoundedBorder(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH, -0.5F, BorderRadius.all(6.0F), a1.withAlpha(42.0F * a));
          DrawUtil.drawRoundedRect(m, x + 6.5F, y + 4.0F, 0.8F, Math.max(0.0F, cardH - 6.0F), BorderRadius.all(0.4F), a1.withAlpha(120.0F * a));
       } else {
         DrawUtil.drawRoundedRect(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH, BorderRadius.all(5.0F), new ColorRGBA(0, 0, 0, 80.0F * a));
         DrawUtil.drawRoundedBorder(m, x + 5.0F, y + 1.0F, PANEL_W - 10.0F, cardH, -0.5F, BorderRadius.all(5.0F), new ColorRGBA(255, 255, 255, 8.0F * a));
         DrawUtil.drawRoundedRect(m, x + 6.5F, y + 4.0F, 0.8F, Math.max(0.0F, cardH - 6.0F), BorderRadius.all(0.4F), theme.getColor().withAlpha(70.0F * a));
      }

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
   private void glassSlider(MatrixStack m, Theme theme, float x, float y, float w, float shown, float a) {
      float ty = y + 12.0F;
      float th = 4.0F;
      BorderRadius r = BorderRadius.all(2.0F);
      ColorRGBA c1 = theme.getColor().withAlpha(255.0F * a);
      ColorRGBA c2 = theme.getSecondColor().withAlpha(255.0F * a);
      DrawUtil.drawRoundedRect(m, x, ty, w, th, r, new ColorRGBA(10, 12, 18, 150.0F * a));
      DrawUtil.drawRoundedBorder(m, x, ty, w, th, -0.4F, r, new ColorRGBA(255, 255, 255, 26.0F * a));
      float fw = Math.max(th, w * shown);
      DrawUtil.drawShadow(m, x, ty - 1.0F, fw, th + 2.0F, 6.0F, r, theme.getColor().withAlpha(90.0F * a));
      DrawUtil.drawRoundedRect(m, x, ty, fw, th, r, Gradient.of(c2, c2, c1, c1));
      DrawUtil.drawRoundedRect(m, x, ty, fw, 1.0F, BorderRadius.top(2.0F, 2.0F), new ColorRGBA(255, 255, 255, 90.0F * a));
      float ks = 8.0F;
      float kx = x + w * shown - ks / 2.0F;
      float ky = ty + th / 2.0F - ks / 2.0F;
      DrawUtil.drawShadow(m, kx, ky + 1.0F, ks, ks, 5.0F, BorderRadius.all(ks / 2.0F), new ColorRGBA(0, 0, 0, 120.0F * a));
      DrawUtil.drawRoundedRect(m, kx, ky, ks, ks, BorderRadius.all(ks / 2.0F), new ColorRGBA(235, 240, 255, 230.0F * a));
      DrawUtil.drawRoundedRect(m, kx + 1.5F, ky + 1.0F, ks - 3.0F, 2.5F, BorderRadius.all(1.25F), new ColorRGBA(255, 255, 255, 255.0F * a));
       DrawUtil.drawRoundedBorder(m, kx, ky, ks, ks, -0.4F, BorderRadius.all(ks / 2.0F), new ColorRGBA(255, 255, 255, 140.0F * a));
    }

    /** Хроматический ползунок Maximized: жёлоб с кантом, спектральная заливка и светящаяся линза. */
    private void maxSlider(MatrixStack m, float x, float y, float w, float shown, float a) {
       float ty = y + 12.0F;
       float th = 4.0F;
       BorderRadius r = BorderRadius.all(2.0F);
       ColorRGBA c1 = this.max1(a);
       ColorRGBA c2 = this.max2(a);
       ColorRGBA c3 = this.max3(a);
       ColorRGBA none = new ColorRGBA(255, 255, 255, 0);
       DrawUtil.drawRoundedRect(m, x, ty, w, th, r, new ColorRGBA(8, 5, 18, 180.0F * a));
       DrawUtil.drawRoundedBorder(m, x - 0.3F, ty - 0.3F, w + 0.6F, th + 0.6F, -0.5F, BorderRadius.all(2.3F), c2.withAlpha(90.0F * a));
       float fw = Math.max(th, w * shown);
       DrawUtil.drawShadow(m, x, ty - 1.0F, fw, th + 2.0F, 8.0F, r, c1.withAlpha(110.0F * a));
       DrawUtil.drawRoundedRect(m, x, ty, fw, th, r, Gradient.of(c1, c2, c3, c1));
       DrawUtil.drawRoundedRect(m, x, ty, fw, 1.0F, BorderRadius.top(2.0F, 2.0F), new ColorRGBA(255, 255, 255, 120.0F * a));
       float ks = 8.0F;
       float kx = x + w * shown - ks / 2.0F;
       float ky = ty + th / 2.0F - ks / 2.0F;
       DrawUtil.drawShadow(m, kx, ky + 1.0F, ks, ks, 6.0F, BorderRadius.all(4.0F), c3.withAlpha(180.0F * a));
       DrawUtil.drawRoundedRect(m, kx - 0.4F, ky - 0.4F, ks + 0.8F, ks + 0.8F, BorderRadius.all(4.4F), Gradient.of(c1, c2, c3, c1));
       DrawUtil.drawRoundedRect(m, kx, ky, ks, ks, BorderRadius.all(4.0F), new ColorRGBA(238, 240, 255, 240.0F * a));
       DrawUtil.drawRoundedRect(m, kx + 1.4F, ky + 1.0F, ks - 2.8F, 2.4F, BorderRadius.all(1.2F), new ColorRGBA(255, 255, 255, 255.0F * a));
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
            if (this.darkAlpha()) {
               float knobX = tx + (on > 0.5F ? 10.0F : 2.0F);
               DrawUtil.drawRoundedRect(m, tx, y + 2.0F, 16.0F, 8.0F, BorderRadius.all(4.0F), on > 0.01F ? accent.withAlpha(220.0F * on * a) : new ColorRGBA(255, 255, 255, 16.0F * a));
               DrawUtil.drawRoundedRect(m, knobX, y + 3.5F, 4.0F, 5.0F, BorderRadius.all(2.5F), new ColorRGBA(230, 232, 238, 245.0F * a));
               DrawUtil.drawRoundedBorder(m, tx, y + 2.0F, 16.0F, 8.0F, -0.4F, BorderRadius.all(4.0F), new ColorRGBA(120, 124, 136, 110.0F * a));
            } else if (this.maximized()) {
               float knobX = tx + 1.5F + 8.0F * on;
              DrawUtil.drawShadow(m, tx, y + 2.0F, 16.0F, 8.0F, 9.0F, BorderRadius.all(4.0F), this.max2(0.55F * on * a));
              DrawUtil.drawRoundedRect(m, tx, y + 2.0F, 16.0F, 8.0F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, 14.0F * a));
              if (on > 0.01F) {
                 DrawUtil.drawRoundedRect(m, tx, y + 2.0F, 16.0F, 8.0F, BorderRadius.all(4.0F), Gradient.of(this.max1(on * a), this.max2(on * a), this.max3(on * a), this.max1(on * a)));
              }

              DrawUtil.drawRoundedBorder(m, tx - 0.4F, y + 1.6F, 16.8F, 8.8F, -0.5F, BorderRadius.all(4.4F), this.max3(0.9F * a));
              DrawUtil.drawShadow(m, knobX, y + 3.5F, 5.0F, 5.0F, 4.0F, BorderRadius.all(2.5F), new ColorRGBA(0, 0, 0, 110.0F * a));
              DrawUtil.drawRoundedRect(m, knobX, y + 3.5F, 5.0F, 5.0F, BorderRadius.all(2.5F), new ColorRGBA(255, 255, 255, 255.0F * a));
          } else {
             if (on > 0.01F) {
                DrawUtil.drawShadow(m, tx, y + 2.0F, 16.0F, 8.0F, 7.0F, BorderRadius.all(4.0F), accent.withAlpha(110.0F * on * a));
             }

             DrawUtil.drawRoundedRect(m, tx, y + 2.0F, 16.0F, 8.0F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, 14.0F * a));
             if (on > 0.01F) {
                DrawUtil.drawRoundedRect(m, tx, y + 2.0F, 16.0F, 8.0F, BorderRadius.all(4.0F), Gradient.of(accent.withAlpha(235.0F * on * a), accent.withAlpha(235.0F * on * a), theme.getSecondColor().withAlpha(235.0F * on * a), theme.getSecondColor().withAlpha(235.0F * on * a)));
             }

             DrawUtil.drawRoundedBorder(m, tx, y + 2.0F, 16.0F, 8.0F, -0.5F, BorderRadius.all(4.0F), new ColorRGBA(255, 255, 255, (22.0F - 12.0F * on) * a));
             DrawUtil.drawShadow(m, tx + 1.5F + 8.0F * on, y + 3.5F, 5.0F, 5.0F, 3.0F, BorderRadius.all(2.5F), new ColorRGBA(0, 0, 0, 90.0F * a));
             DrawUtil.drawRoundedRect(m, tx + 1.5F + 8.0F * on, y + 3.5F, 5.0F, 5.0F, BorderRadius.all(2.5F), new ColorRGBA(255, 255, 255, 255.0F * a));
          }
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
            if (this.darkAlpha()) {
              float fill = Math.max(2.0F, w * shown);
               DrawUtil.drawRoundedRect(m, x, y + 12.0F, w, 2.0F, BorderRadius.all(1.0F), new ColorRGBA(255, 255, 255, 16.0F * a));
               DrawUtil.drawRoundedRect(m, x, y + 12.0F, fill, 2.0F, BorderRadius.all(1.0F), accent.withAlpha(220.0F * a));
               float kx = x + w * shown - 2.5F;
               DrawUtil.drawRoundedRect(m, kx, y + 9.5F, 5.0F, 7.0F, BorderRadius.all(2.5F), accent.withAlpha(245.0F * a));
           } else if (this.maximized()) {
               this.maxSlider(m, x, y, w, shown, a);
           } else if (this.glassSliders()) {
              this.glassSlider(m, theme, x, y, w, shown, a);
           } else {
             DrawUtil.drawRoundedRect(m, x, y + 12.0F, w, 3.0F, BorderRadius.all(1.5F), new ColorRGBA(255, 255, 255, 14.0F * a));
             ColorRGBA c1 = accent.withAlpha(255.0F * a);
             ColorRGBA c2 = theme.getSecondColor().withAlpha(255.0F * a);
             float fill = Math.max(3.0F, w * shown);
             DrawUtil.drawShadow(m, x, y + 12.0F, fill, 3.0F, 6.0F, BorderRadius.all(1.5F), accent.withAlpha(80.0F * a));
             DrawUtil.drawRoundedRect(m, x, y + 12.0F, fill, 3.0F, BorderRadius.all(1.5F), Gradient.of(c2, c2, c1, c1));
             float kx = x + w * shown - 3.5F;
             DrawUtil.drawShadow(m, kx, y + 10.0F, 7.0F, 7.0F, 6.0F, BorderRadius.all(3.5F), accent.withAlpha(140.0F * a));
             DrawUtil.drawRoundedRect(m, kx, y + 10.0F, 7.0F, 7.0F, BorderRadius.all(3.5F), new ColorRGBA(255, 255, 255, 255.0F * a));
             DrawUtil.drawRoundedBorder(m, kx, y + 10.0F, 7.0F, 7.0F, -0.7F, BorderRadius.all(3.5F), accent.withAlpha(200.0F * a));
          }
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
