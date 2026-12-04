package tech.pain.client.screens.menu.space;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormat.DrawMode;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import tech.pain.Pain;
import tech.pain.client.modules.api.Category;

/**
 * Настоящий 3D-космос для меню Space.
 *
 * Перспективная камера считается на CPU, сцена выводится треугольниками: звёзды на бесконечности,
 * планеты — сферы с текстурами реальных планет (Solar System Scope, CC BY 4.0, по данным NASA),
 * освещение от Солнца слева, затемнение к краю диска, облака Земли отдельным слоем, кольца Сатурна.
 * Каждая категория меню — своя планета; при переключении камера перелетает к ней.
 * Планету можно крутить мышью как глобус (с инерцией) и приближать колесом.
 */
public final class SpaceScene {
   private static final float NEAR = 0.05F;
   private static final float TRAVEL_MS = 1300.0F;
   private static final float AMBIENT = 0.035F;
   // насколько игрок может наклонить планету к себе/от себя (~77 градусов)
   private static final float MAX_TILT = 1.35F;
   private static final float MAX_SPIN_SPEED = 12.0F;
   // направление на Солнце: слева, чуть сверху и спереди
   private static final float[] SUN = normalize(-0.86F, 0.26F, -0.44F);
   private static final Identifier RING = Pain.id("textures/space/saturn_ring.png");
   private static final int STAR_COUNT = 1100;
   private static final float[][] STARS = new float[STAR_COUNT][];

   static {
      Random random = new Random(1977L);
      for (int i = 0; i < STAR_COUNT; ++i) {
         // равномерно по сфере
         float z = random.nextFloat() * 2.0F - 1.0F;
         float a = random.nextFloat() * 6.2831855F;
         float r = (float)Math.sqrt(1.0F - z * z);
         float magnitude = (float)Math.pow(random.nextFloat(), 3.0);
         float tint = random.nextFloat();
         int red;
         int green;
         int blue;
         if (tint < 0.12F) {
            red = 196; green = 212; blue = 255;      // голубые горячие
         } else if (tint < 0.26F) {
            red = 255; green = 214; blue = 170;      // оранжевые холодные
         } else {
            red = 248; green = 246; blue = 240;      // обычные белые
         }

         STARS[i] = new float[]{r * (float)Math.cos(a), r * (float)Math.sin(a), z, 0.45F + magnitude * 1.25F, red, green, blue, 70.0F + magnitude * 185.0F};
      }
   }

   public static final class Planet {
      public final String name;
      public final String facts;
      final Identifier texture;
      final Identifier clouds;
      final boolean rings;
      final float radius;
      final float tiltX;
      final float tiltZ;
      final float spin;
      final float x;
      final float y;
      final float z;
      final int dotColor;
      // поворот, который задал игрок мышью, и инерция после броска
      float userSpin;
      float userTilt;
      float spinVel;
      float tiltVel;

      Planet(String name, String facts, String texture, String clouds, boolean rings, float radius, float tiltZDeg, float tiltXDeg, float spinDegPerSec, int index, int dotColor) {
         this.name = name;
         this.facts = facts;
         this.texture = Pain.id("textures/space/" + texture + ".png");
         this.clouds = clouds == null ? null : Pain.id("textures/space/" + clouds + ".png");
         this.rings = rings;
         this.radius = radius;
         this.tiltZ = (float)Math.toRadians(tiltZDeg);
         this.tiltX = (float)Math.toRadians(tiltXDeg);
         this.spin = (float)Math.toRadians(spinDegPerSec);
         // планеты стоят по порядку от Солнца, уходя вправо и в глубину
         this.x = (float)index * 9.0F;
         this.y = index % 2 == 0 ? 0.6F : -0.6F;
         this.z = (float)index * 6.0F;
         this.dotColor = dotColor;
      }

      /** Радиус, по которому подбирается дистанция камеры (у Сатурна учитываются кольца). */
      float frame() {
         return this.rings ? this.radius * 2.3F : this.radius;
      }
   }

   public final Planet mercury = new Planet("Меркурий", "1-я планета, радиус 2 440 км, сутки 58,6 земных", "mercury", null, false, 0.55F, 0.0F, -8.0F, 1.2F, 0, 0xFF9A938C);
   public final Planet venus = new Planet("Венера", "2-я планета, радиус 6 052 км, вращается в обратную сторону", "venus", null, false, 0.92F, 2.6F, -8.0F, -1.0F, 1, 0xFFE3CFA0);
   public final Planet earth = new Planet("Земля", "3-я планета, радиус 6 371 км, сутки 23 ч 56 мин", "earth", "earth_clouds", false, 1.0F, 23.4F, -12.0F, 4.0F, 2, 0xFF5A7FB0);
   public final Planet mars = new Planet("Марс", "4-я планета, радиус 3 390 км, сутки 24 ч 37 мин", "mars", null, false, 0.72F, 25.2F, -10.0F, 3.8F, 3, 0xFFB8664A);
   public final Planet jupiter = new Planet("Юпитер", "5-я планета, радиус 69 911 км, сутки 9 ч 56 мин", "jupiter", null, false, 1.9F, 3.1F, -6.0F, 7.0F, 4, 0xFFCBB394);
   public final Planet saturn = new Planet("Сатурн", "6-я планета, радиус 58 232 км, сутки 10 ч 34 мин", "saturn", null, true, 1.6F, 14.0F, -24.0F, 6.5F, 5, 0xFFD9C38F);
   private final Planet[] planets = new Planet[]{this.mercury, this.venus, this.earth, this.mars, this.jupiter, this.saturn};
   private final Map<Category, Planet> byCategory = new EnumMap<>(Category.class);
   // текстура -> GL id, для которого уже построены мипмапы (после перезагрузки ресурсов id меняется)
   private final Map<Identifier, Integer> prepared = new HashMap<>();
   private final long born = System.currentTimeMillis();

   // камера
   private float camX;
   private float camY;
   private float camZ;
   private float yaw;
   private float pitch;
   private float fromX;
   private float fromY;
   private float fromZ;
   private long travelStart;
   private float travelDir;
   private Planet target;

   // куда на экране ставить текущую планету и какого она размера
   private float anchorX = Float.NaN;
   private float anchorY;
   private float radiusPx = 120.0F;

   // приближение колесом и перетаскивание планеты мышью
   private float zoom = 1.0F;
   private float zoomTarget = 1.0F;
   private Planet grabbed;
   private float grabX;
   private float grabY;
   private long lastFrame;
   private float frameSec;

   // проекция текущего кадра
   private float cx;
   private float cy;
   private float focal;

   // буферы сферы, переиспользуются между кадрами
   private float[] vx = new float[0];
   private float[] vy = new float[0];
   private float[] vz = new float[0];
   private float[] nx = new float[0];
   private float[] ny = new float[0];
   private float[] nz = new float[0];
   private float[] sx = new float[0];
   private float[] sy = new float[0];
   private float[] shade = new float[0];
   private boolean[] ok = new boolean[0];
   private final float[] tmp = new float[3];

   public SpaceScene() {
      // планеты по смыслу категорий
      this.byCategory.put(Category.COMBAT, this.mars);       // бог войны
      this.byCategory.put(Category.MOVEMENT, this.mercury);  // вестник, самый быстрый
      this.byCategory.put(Category.PLAYER, this.earth);      // дом игрока
      this.byCategory.put(Category.RENDER, this.venus);      // красота и картинка
      this.byCategory.put(Category.MISC, this.jupiter);      // всё остальное — самая большая
      this.focus(this.earth, true);
   }

   public Planet planetFor(Category category) {
      return this.byCategory.getOrDefault(category, this.earth);
   }

   public Planet target() {
      return this.target;
   }

   /** Перелёт к планете. instant — без анимации (первое открытие). */
   public void focus(Planet planet, boolean instant) {
      if (planet == this.target && !instant) {
         return;
      }

      this.fromX = this.camX;
      this.fromY = this.camY;
      this.fromZ = this.camZ;
      this.travelDir = this.target == null ? 1.0F : Math.signum(planet.x - this.target.x);
      this.target = planet;
      this.travelStart = instant ? 0L : System.currentTimeMillis();
   }

   /** Точка экрана, где должен стоять центр текущей планеты, и её радиус в пикселях. */
   public void layout(float x, float y, float radius) {
      this.anchorX = x;
      this.anchorY = y;
      this.radiusPx = radius;
   }

   /** 0 — камера в пути, 1 — прилетели. Для подписи планеты. */
   public float arrival() {
      if (this.travelStart == 0L) {
         return 1.0F;
      }

      float t = (float)(System.currentTimeMillis() - this.travelStart) / TRAVEL_MS;
      return clamp01((t - 0.7F) / 0.3F);
   }

   // ───────────────────────────── мышь ─────────────────────────────

   /** Курсор над текущей планетой (у Сатурна — вместе с кольцами)? */
   public boolean over(float mx, float my) {
      if (this.target == null || Float.isNaN(this.anchorX)) {
         return false;
      }

      float dx = mx - this.anchorX;
      float dy = my - this.anchorY;
      float r = this.radiusPx * this.zoom * 1.04F;
      return dx * dx + dy * dy <= r * r;
   }

   /** Взять планету мышью. false — курсор не на планете или камера ещё летит. */
   public boolean grab(float mx, float my) {
      if (this.travelStart != 0L || !this.over(mx, my)) {
         return false;
      }

      this.grabbed = this.target;
      this.grabbed.spinVel = 0.0F;
      this.grabbed.tiltVel = 0.0F;
      this.grabX = mx;
      this.grabY = my;
      return true;
   }

   /** Вызывается каждый кадр, пока кнопка зажата: точка под курсором едет вместе с мышью, как на глобусе. */
   public void drag(float mx, float my) {
      Planet p = this.grabbed;
      if (p == null) {
         return;
      }

      // смещение на радиус шара = поворот на 1 радиан
      float body = Math.max(8.0F, this.radiusPx * this.zoom * p.radius / p.frame());
      float ds = (mx - this.grabX) / body;
      float dt = -(my - this.grabY) / body;
      this.grabX = mx;
      this.grabY = my;
      p.userSpin += ds;
      p.userTilt = clamp(p.userTilt + dt, -MAX_TILT, MAX_TILT);
      if (this.frameSec > 0.0F) {
         p.spinVel += (ds / this.frameSec - p.spinVel) * 0.35F;
         p.tiltVel += (dt / this.frameSec - p.tiltVel) * 0.35F;
      }
   }

   /** Отпустили — планета докручивается по инерции. */
   public void release() {
      if (this.grabbed != null) {
         this.grabbed.spinVel = clamp(this.grabbed.spinVel, -MAX_SPIN_SPEED, MAX_SPIN_SPEED);
         this.grabbed.tiltVel = clamp(this.grabbed.tiltVel, -MAX_SPIN_SPEED, MAX_SPIN_SPEED);
         this.grabbed = null;
      }
   }

   public boolean grabbing() {
      return this.grabbed != null;
   }

   /** Колесо мыши: шаг ~12%, от 0.7x до 1.7x. */
   public void zoom(float steps) {
      this.zoomTarget = clamp(this.zoomTarget * (float)Math.pow(1.12, steps), 0.7F, 1.7F);
   }

   /** Инерция после броска, плавно затухает. */
   private void coast() {
      float decay = (float)Math.exp(-this.frameSec * 2.2F);

      for (Planet p : this.planets) {
         if (p == this.grabbed) {
            continue;
         }

         p.userSpin += p.spinVel * this.frameSec;
         p.userTilt += p.tiltVel * this.frameSec;
         if (p.userTilt > MAX_TILT || p.userTilt < -MAX_TILT) {
            p.userTilt = clamp(p.userTilt, -MAX_TILT, MAX_TILT);
            p.tiltVel = 0.0F;
         }

         p.spinVel *= decay;
         p.tiltVel *= decay;
         if (Math.abs(p.spinVel) < 0.002F) {
            p.spinVel = 0.0F;
         }

         if (Math.abs(p.tiltVel) < 0.002F) {
            p.tiltVel = 0.0F;
         }
      }
   }

   private float[] viewpoint(Planet p) {
      // камера смотрит вдоль +Z прямо на планету. Центр проекции сдвинут в anchor (сдвиг объектива),
      // поэтому планета стоит справа от окна, но остаётся на оптической оси и не вытягивается в эллипс.
      // Дистанция подобрана так, чтобы видимый радиус диска был ровно radiusPx.
      float k = this.focal / Math.max(20.0F, this.radiusPx * this.zoom);
      float d = p.frame() * (float)Math.sqrt(1.0F + k * k);
      return new float[]{p.x, p.y, p.z - d};
   }

   private void updateCamera() {
      float[] to = this.viewpoint(this.target);
      if (this.travelStart == 0L) {
         this.camX = to[0];
         this.camY = to[1];
         this.camZ = to[2];
         this.yaw = 0.0F;
         this.pitch = 0.0F;
         return;
      }

      float t = Math.min(1.0F, (float)(System.currentTimeMillis() - this.travelStart) / TRAVEL_MS);
      float e = t < 0.5F ? 4.0F * t * t * t : 1.0F - (float)Math.pow(-2.0F * t + 2.0F, 3.0) / 2.0F;
      this.camX = this.fromX + (to[0] - this.fromX) * e;
      this.camY = this.fromY + (to[1] - this.fromY) * e;
      this.camZ = this.fromZ + (to[2] - this.fromZ) * e;
      // в пути камера чуть поворачивается по ходу движения — звёзды проплывают мимо
      float arc = (float)Math.sin(Math.PI * (double)t);
      this.yaw = arc * 0.2F * this.travelDir;
      this.pitch = arc * -0.04F;
      if (t >= 1.0F) {
         this.travelStart = 0L;
      }
   }

   private boolean project(float wx, float wy, float wz, float[] out) {
      float rx = wx - this.camX;
      float ry = wy - this.camY;
      float rz = wz - this.camZ;
      float cyaw = (float)Math.cos(this.yaw);
      float syaw = (float)Math.sin(this.yaw);
      float x1 = rx * cyaw - rz * syaw;
      float z1 = rx * syaw + rz * cyaw;
      float cp = (float)Math.cos(this.pitch);
      float sp = (float)Math.sin(this.pitch);
      float y2 = ry * cp - z1 * sp;
      float z2 = ry * sp + z1 * cp;
      if (z2 < NEAR) {
         return false;
      }

      out[0] = this.cx + this.focal * x1 / z2;
      out[1] = this.cy - this.focal * y2 / z2;
      out[2] = z2;
      return true;
   }

   private float seconds() {
      return (float)(System.currentTimeMillis() - this.born) / 1000.0F;
   }

   // ───────────────────────────── сцена ─────────────────────────────

   public void render(MatrixStack m, float sw, float sh, float alpha) {
      this.cx = Float.isNaN(this.anchorX) ? sw * 0.7F : this.anchorX;
      this.cy = Float.isNaN(this.anchorX) ? sh / 2.0F : this.anchorY;
      // узкий угол обзора (~40 градусов по вертикали): меньше перспективных искажений у краёв
      this.focal = sh * 1.35F;
      long now = System.nanoTime();
      this.frameSec = this.lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.lastFrame) / 1.0E9F);
      this.lastFrame = now;
      this.zoom += (this.zoomTarget - this.zoom) * (1.0F - (float)Math.exp(-this.frameSec * 12.0F));
      this.coast();
      this.updateCamera();
      Matrix4f matrix = m.peek().getPositionMatrix();
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableCull();
      RenderSystem.disableDepthTest();

      try {
         this.drawBackground(matrix, sw, sh, alpha);
         this.drawStars(matrix, sw, sh, alpha);
         Planet[] order = Arrays.copyOf(this.planets, this.planets.length);
         float[] dist = new float[order.length];

         for (int i = 0; i < order.length; ++i) {
            float dx = order[i].x - this.camX;
            float dy = order[i].y - this.camY;
            float dz = order[i].z - this.camZ;
            dist[i] = dx * dx + dy * dy + dz * dz;
         }

         // дальние раньше ближних
         for (int i = 0; i < order.length; ++i) {
            for (int j = i + 1; j < order.length; ++j) {
               if (dist[j] > dist[i]) {
                  float d = dist[i];
                  dist[i] = dist[j];
                  dist[j] = d;
                  Planet p = order[i];
                  order[i] = order[j];
                  order[j] = p;
               }
            }
         }

         for (Planet planet : order) {
            this.drawPlanet(matrix, planet, sw, sh, alpha);
         }
      } finally {
         RenderSystem.enableDepthTest();
         RenderSystem.enableCull();
         RenderSystem.disableBlend();
      }
   }

   private void drawBackground(Matrix4f matrix, float sw, float sh, float alpha) {
      RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
      BufferBuilder b = RenderSystem.renderThreadTesselator().begin(DrawMode.QUADS, VertexFormats.POSITION_COLOR);
      int a = (int)(255.0F * alpha);
      b.vertex(matrix, 0.0F, sh, 0.0F).color(2, 3, 6, a);
      b.vertex(matrix, sw, sh, 0.0F).color(2, 3, 6, a);
      b.vertex(matrix, sw, 0.0F, 0.0F).color(4, 5, 10, a);
      b.vertex(matrix, 0.0F, 0.0F, 0.0F).color(4, 5, 10, a);
      draw(b);
   }

   private void drawStars(Matrix4f matrix, float sw, float sh, float alpha) {
      RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
      BufferBuilder b = RenderSystem.renderThreadTesselator().begin(DrawMode.QUADS, VertexFormats.POSITION_COLOR);
      float cyaw = (float)Math.cos(this.yaw);
      float syaw = (float)Math.sin(this.yaw);
      float cp = (float)Math.cos(this.pitch);
      float sp = (float)Math.sin(this.pitch);

      for (float[] s : STARS) {
         // звёзды бесконечно далеко: только поворот камеры, без сдвига
         float x1 = s[0] * cyaw - s[2] * syaw;
         float z1 = s[0] * syaw + s[2] * cyaw;
         float y2 = s[1] * cp - z1 * sp;
         float z2 = s[1] * sp + z1 * cp;
         if (z2 <= 0.05F) {
            continue;
         }

         float px = this.cx + this.focal * x1 / z2;
         float py = this.cy - this.focal * y2 / z2;
         if (px < -2.0F || py < -2.0F || px > sw + 2.0F || py > sh + 2.0F) {
            continue;
         }

         float h = s[3] / 2.0F;
         int a = (int)(s[7] * alpha);
         int r = (int)s[4];
         int g = (int)s[5];
         int bl = (int)s[6];
         b.vertex(matrix, px - h, py + h, 0.0F).color(r, g, bl, a);
         b.vertex(matrix, px + h, py + h, 0.0F).color(r, g, bl, a);
         b.vertex(matrix, px + h, py - h, 0.0F).color(r, g, bl, a);
         b.vertex(matrix, px - h, py - h, 0.0F).color(r, g, bl, a);
      }

      draw(b);
   }

   private void drawPlanet(Matrix4f matrix, Planet p, float sw, float sh, float alpha) {
      if (!this.project(p.x, p.y, p.z, this.tmp)) {
         return;
      }

      float px = this.tmp[0];
      float py = this.tmp[1];
      float pr = this.focal * p.radius / this.tmp[2];
      float reach = pr * (p.rings ? 2.4F : 1.1F);
      if (px + reach < 0.0F || px - reach > sw || py + reach < 0.0F || py - reach > sh) {
         return;
      }

      if (pr < 1.6F) {
         // совсем далеко — просто светлая точка
         RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
         BufferBuilder b = RenderSystem.renderThreadTesselator().begin(DrawMode.QUADS, VertexFormats.POSITION_COLOR);
         float h = Math.max(0.6F, pr);
         int c = p.dotColor;
         int a = (int)(230.0F * alpha);
         b.vertex(matrix, px - h, py + h, 0.0F).color(c >> 16 & 255, c >> 8 & 255, c & 255, a);
         b.vertex(matrix, px + h, py + h, 0.0F).color(c >> 16 & 255, c >> 8 & 255, c & 255, a);
         b.vertex(matrix, px + h, py - h, 0.0F).color(c >> 16 & 255, c >> 8 & 255, c & 255, a);
         b.vertex(matrix, px - h, py - h, 0.0F).color(c >> 16 & 255, c >> 8 & 255, c & 255, a);
         draw(b);
         return;
      }

      int lat = pr > 120.0F ? 64 : pr > 60.0F ? 48 : pr > 18.0F ? 28 : 14;
      int lon = lat * 2;
      float time = this.seconds();
      if (p.rings) {
         this.drawRings(matrix, p, alpha, false);
      }

      this.drawSphere(matrix, p, p.texture, p.radius, time * p.spin + p.userSpin, alpha, lat, lon, false, 0.0F, 0.0F, 0.0F);
      if (p.clouds != null) {
         this.drawSphere(matrix, p, p.clouds, p.radius * 1.012F, time * (p.spin + 0.012F) + p.userSpin, alpha * 0.92F, lat, lon, false, 0.0F, 0.0F, 0.0F);
      }

      if (p.rings) {
         this.drawRings(matrix, p, alpha, true);
      }
   }

   /** Миниатюра планеты для списка категорий — та же сфера, но в ортографии. */
   public void drawIcon(MatrixStack m, Planet p, float x, float y, float radius, float alpha) {
      Matrix4f matrix = m.peek().getPositionMatrix();
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableCull();
      RenderSystem.disableDepthTest();

      try {
         this.drawSphere(matrix, p, p.texture, radius, this.seconds() * p.spin + p.userSpin, alpha, 12, 24, true, x, y, radius);
      } finally {
         RenderSystem.enableDepthTest();
         RenderSystem.enableCull();
         RenderSystem.disableBlend();
      }
   }

   private void ensure(int n) {
      if (this.vx.length < n) {
         this.vx = new float[n];
         this.vy = new float[n];
         this.vz = new float[n];
         this.nx = new float[n];
         this.ny = new float[n];
         this.nz = new float[n];
         this.sx = new float[n];
         this.sy = new float[n];
         this.shade = new float[n];
         this.ok = new boolean[n];
      }
   }

   private void prepare(Identifier texture) {
      AbstractTexture t = MinecraftClient.getInstance().getTextureManager().getTexture(texture);
      int id = t.getGlId();
      Integer done = this.prepared.get(texture);
      if (done == null || done != id) {
         this.prepared.put(texture, id);
         // Мипмапы + трилинейный и анизотропный фильтр: 4K-текстура чёткая вблизи
         // и не рябит в маленьких иконках и у края диска.
         RenderSystem.activeTexture(GL13.GL_TEXTURE0);
         RenderSystem.bindTexture(id);
         GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 12);
         GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, 12.0F);
         GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
         GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
         GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
         if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic) {
            float max = GL11.glGetFloat(EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D, EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT, Math.min(8.0F, max));
         }
      }

      RenderSystem.setShaderTexture(0, texture);
   }

   private void drawSphere(Matrix4f matrix, Planet p, Identifier texture, float radius, float spinAngle, float alpha, int lat, int lon, boolean icon, float iconX, float iconY, float iconR) {
      int cols = lon + 1;
      this.ensure((lat + 1) * cols);
      float[] m = basis(p);

      for (int i = 0; i <= lat; ++i) {
         double theta = Math.PI / 2.0 - Math.PI * (double)i / (double)lat;
         float ct = (float)Math.cos(theta);
         float st = (float)Math.sin(theta);

         for (int j = 0; j <= lon; ++j) {
            double phi = Math.PI * 2.0 * (double)j / (double)lon - Math.PI + (double)spinAngle;
            float x0 = ct * (float)Math.cos(phi);
            float y0 = st;
            float z0 = ct * (float)Math.sin(phi);
            // наклон оси планеты и поворот, который задал игрок мышью
            float x2 = m[0] * x0 + m[3] * y0 + m[6] * z0;
            float y2 = m[1] * x0 + m[4] * y0 + m[7] * z0;
            float z1 = m[2] * x0 + m[5] * y0 + m[8] * z0;
            int k = i * cols + j;
            this.nx[k] = x2;
            this.ny[k] = y2;
            this.nz[k] = z1;
            float lambert = x2 * SUN[0] + y2 * SUN[1] + z1 * SUN[2];
            float light = clamp01(lambert * 1.15F + 0.06F);
            light = light * light * (3.0F - 2.0F * light);
            float mu;
            if (icon) {
               this.sx[k] = iconX + x2 * iconR;
               this.sy[k] = iconY - y2 * iconR;
               this.ok[k] = true;
               mu = Math.max(0.0F, -z1);
            } else {
               float wx = p.x + radius * x2;
               float wy = p.y + radius * y2;
               float wz = p.z + radius * z1;
               this.vx[k] = wx;
               this.vy[k] = wy;
               this.vz[k] = wz;
               this.ok[k] = this.project(wx, wy, wz, this.tmp);
               this.sx[k] = this.tmp[0];
               this.sy[k] = this.tmp[1];
               float ex = this.camX - wx;
               float ey = this.camY - wy;
               float ez = this.camZ - wz;
               float len = (float)Math.sqrt(ex * ex + ey * ey + ez * ez);
               mu = len > 0.0F ? Math.max(0.0F, (x2 * ex + y2 * ey + z1 * ez) / len) : 1.0F;
            }

            // затемнение к краю диска, как у настоящих планет
            float limb = 0.62F + 0.38F * (float)Math.sqrt(mu);
            this.shade[k] = (AMBIENT + (1.0F - AMBIENT) * light) * limb;
         }
      }

      this.prepare(texture);
      RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
      BufferBuilder b = RenderSystem.renderThreadTesselator().begin(DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
      int a = (int)(255.0F * alpha);

      for (int i = 0; i < lat; ++i) {
         float v0 = (float)i / (float)lat;
         float v1 = (float)(i + 1) / (float)lat;

         for (int j = 0; j < lon; ++j) {
            int k00 = i * cols + j;
            int k01 = k00 + 1;
            int k10 = k00 + cols;
            int k11 = k10 + 1;
            if (!this.ok[k00] || !this.ok[k01] || !this.ok[k10] || !this.ok[k11]) {
               continue;
            }

            // отсечение задней стороны сферы
            float fx = this.nx[k00] + this.nx[k01] + this.nx[k10] + this.nx[k11];
            float fy = this.ny[k00] + this.ny[k01] + this.ny[k10] + this.ny[k11];
            float fz = this.nz[k00] + this.nz[k01] + this.nz[k10] + this.nz[k11];
            if (icon) {
               if (fz > 0.0F) {
                  continue;
               }
            } else {
               float qx = (this.vx[k00] + this.vx[k11]) * 0.5F - this.camX;
               float qy = (this.vy[k00] + this.vy[k11]) * 0.5F - this.camY;
               float qz = (this.vz[k00] + this.vz[k11]) * 0.5F - this.camZ;
               if (fx * qx + fy * qy + fz * qz > 0.0F) {
                  continue;
               }
            }

            float u0 = (float)j / (float)lon;
            float u1 = (float)(j + 1) / (float)lon;
            this.vertex(b, matrix, k00, u0, v0, a);
            this.vertex(b, matrix, k10, u0, v1, a);
            this.vertex(b, matrix, k11, u1, v1, a);
            this.vertex(b, matrix, k00, u0, v0, a);
            this.vertex(b, matrix, k11, u1, v1, a);
            this.vertex(b, matrix, k01, u1, v0, a);
         }
      }

      draw(b);
      RenderSystem.setShaderTexture(0, 0);
   }

   private void vertex(BufferBuilder b, Matrix4f matrix, int k, float u, float v, int a) {
      int c = (int)(255.0F * clamp01(this.shade[k]));
      b.vertex(matrix, this.sx[k], this.sy[k], 0.0F).texture(u, v).color(c, c, c, a);
   }

   /** Кольца Сатурна. front=false — задняя половина (до планеты), true — передняя (после). */
   private void drawRings(Matrix4f matrix, Planet p, float alpha, boolean front) {
      int segments = 120;
      int bands = 5;
      float inner = p.radius * 1.24F;
      float outer = p.radius * 2.27F;
      float[] m = basis(p);
      // нормаль плоскости колец = ось планеты
      float axx = m[3];
      float axy = m[4];
      float axz = m[5];
      // лёд колец хорошо отражает, поэтому они светлые даже при скользящем свете
      float lit = 0.78F + 0.22F * Math.abs(axx * SUN[0] + axy * SUN[1] + axz * SUN[2]);
      int a = (int)(235.0F * alpha);
      float dcx = p.x - this.camX;
      float dcy = p.y - this.camY;
      float dcz = p.z - this.camZ;
      float planetDist = dcx * dcx + dcy * dcy + dcz * dcz;
      this.prepare(RING);
      RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
      BufferBuilder b = RenderSystem.renderThreadTesselator().begin(DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
      float[] p0 = new float[3];
      float[] p1 = new float[3];
      float[] p2 = new float[3];
      float[] p3 = new float[3];

      for (int s = 0; s < segments; ++s) {
         float a0 = (float)(Math.PI * 2.0 * (double)s / (double)segments);
         float a1 = (float)(Math.PI * 2.0 * (double)(s + 1) / (double)segments);
         float mid = (a0 + a1) * 0.5F;
         float[] center = this.ringPoint(p, (inner + outer) * 0.5F, mid, m);
         float ex = center[0] - this.camX;
         float ey = center[1] - this.camY;
         float ez = center[2] - this.camZ;
         boolean isFront = ex * ex + ey * ey + ez * ez < planetDist;
         if (isFront != front) {
            continue;
         }

         for (int band = 0; band < bands; ++band) {
            float u0 = (float)band / (float)bands;
            float u1 = (float)(band + 1) / (float)bands;
            float r0 = inner + (outer - inner) * u0;
            float r1 = inner + (outer - inner) * u1;
            float[] w0 = this.ringPoint(p, r0, a0, m);
            float[] w1 = this.ringPoint(p, r1, a0, m);
            float[] w2 = this.ringPoint(p, r1, a1, m);
            float[] w3 = this.ringPoint(p, r0, a1, m);
            if (!this.project(w0[0], w0[1], w0[2], p0) || !this.project(w1[0], w1[1], w1[2], p1) || !this.project(w2[0], w2[1], w2[2], p2) || !this.project(w3[0], w3[1], w3[2], p3)) {
               continue;
            }

            int c0 = (int)(255.0F * lit * this.ringShadow(p, w0));
            int c1 = (int)(255.0F * lit * this.ringShadow(p, w1));
            int c2 = (int)(255.0F * lit * this.ringShadow(p, w2));
            int c3 = (int)(255.0F * lit * this.ringShadow(p, w3));
            b.vertex(matrix, p0[0], p0[1], 0.0F).texture(u0, 0.0F).color(c0, c0, c0, a);
            b.vertex(matrix, p1[0], p1[1], 0.0F).texture(u1, 0.0F).color(c1, c1, c1, a);
            b.vertex(matrix, p2[0], p2[1], 0.0F).texture(u1, 1.0F).color(c2, c2, c2, a);
            b.vertex(matrix, p3[0], p3[1], 0.0F).texture(u0, 1.0F).color(c3, c3, c3, a);
         }
      }

      draw(b);
      RenderSystem.setShaderTexture(0, 0);
   }

   /** Тень планеты на кольцах: 1 — освещено, ~0.12 — в тени. Луч от точки кольца к Солнцу упирается в шар? */
   private float ringShadow(Planet p, float[] w) {
      float dx = p.x - w[0];
      float dy = p.y - w[1];
      float dz = p.z - w[2];
      float t = dx * SUN[0] + dy * SUN[1] + dz * SUN[2];
      if (t <= 0.0F) {
         return 1.0F;
      }

      float qx = dx - t * SUN[0];
      float qy = dy - t * SUN[1];
      float qz = dz - t * SUN[2];
      float miss = (float)Math.sqrt(qx * qx + qy * qy + qz * qz) / p.radius;
      // мягкий край тени
      float s = clamp01((miss - 0.94F) / 0.12F);
      return 0.12F + 0.88F * s * s * (3.0F - 2.0F * s);
   }

   private float[] ringPoint(Planet p, float r, float angle, float[] m) {
      float x0 = r * (float)Math.cos(angle);
      float z0 = r * (float)Math.sin(angle);
      return new float[]{p.x + m[0] * x0 + m[6] * z0, p.y + m[1] * x0 + m[7] * z0, p.z + m[2] * x0 + m[8] * z0};
   }

   /**
    * Ориентация планеты: наклон оси (tiltX к камере, tiltZ вбок), затем наклон, заданный мышью,
    * вокруг горизонтали экрана. Столбцы матрицы — куда переходят оси X, Y, Z.
    */
   private static float[] basis(Planet p) {
      float ctx = (float)Math.cos(p.tiltX);
      float stx = (float)Math.sin(p.tiltX);
      float ctz = (float)Math.cos(p.tiltZ);
      float stz = (float)Math.sin(p.tiltZ);
      float cu = (float)Math.cos(p.userTilt);
      float su = (float)Math.sin(p.userTilt);
      float[] m = new float[9];

      for (int c = 0; c < 3; ++c) {
         float x = c == 0 ? 1.0F : 0.0F;
         float y = c == 1 ? 1.0F : 0.0F;
         float z = c == 2 ? 1.0F : 0.0F;
         float y1 = y * ctx - z * stx;
         float z1 = y * stx + z * ctx;
         float x2 = x * ctz - y1 * stz;
         float y2 = x * stz + y1 * ctz;
         m[c * 3] = x2;
         m[c * 3 + 1] = y2 * cu - z1 * su;
         m[c * 3 + 2] = y2 * su + z1 * cu;
      }

      return m;
   }

   private static void draw(BufferBuilder b) {
      BuiltBuffer built = b.endNullable();
      if (built != null) {
         BufferRenderer.drawWithGlobalProgram(built);
      }
   }

   private static float clamp(float v, float min, float max) {
      return v < min ? min : Math.min(v, max);
   }

   private static float clamp01(float v) {
      return v < 0.0F ? 0.0F : Math.min(v, 1.0F);
   }

   private static float[] normalize(float x, float y, float z) {
      float len = (float)Math.sqrt(x * x + y * y + z * z);
      return new float[]{x / len, y / len, z / len};
   }
}
