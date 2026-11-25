package tech.pain.client.modules.impl.render;

import com.darkmagician6.eventapi.EventTarget;
import java.io.BufferedOutputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.option.Perspective;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import tech.pain.Pain;
import tech.pain.base.events.impl.player.EventUpdate;
import tech.pain.base.events.impl.render.EventRender2D;
import tech.pain.base.events.impl.render.EventRender3D;
import tech.pain.base.font.Font;
import tech.pain.base.font.Fonts;
import tech.pain.client.modules.api.Category;
import tech.pain.client.modules.api.Module;
import tech.pain.client.modules.api.ModuleAnnotation;
import tech.pain.client.modules.api.setting.impl.BooleanSetting;
import tech.pain.client.modules.api.setting.impl.KeySetting;
import tech.pain.client.modules.api.setting.impl.ModeSetting;
import tech.pain.client.modules.api.setting.impl.NumberSetting;
import tech.pain.utility.game.player.PlayerIntersectionUtil;
import tech.pain.utility.render.display.Keyboard;
import tech.pain.utility.render.display.base.BorderRadius;
import tech.pain.utility.render.display.base.color.ColorRGBA;
import tech.pain.utility.render.display.shader.DrawUtil;
import tech.pain.utility.render.level.Render3DUtil;

/**
 * Камера для съёмки. Ставишь её в точку (берётся текущий вид), включаешь запись — и играешь как обычно,
 * от первого лица или в F5. Кадры чередуются: твой выводится на экран, а следующий рисуется с камеры
 * (мир с шейдерами, без руки и HUD), на экран не попадает и уходит в ffmpeg → mp4/mov.
 * Под Iris мир за кадр два раза не нарисовать, поэтому так; fps на экране во время записи примерно вдвое ниже.
 * Кадры читаются из видеопамяти асинхронно (через два буфера), чтобы запись не проседала fps;
 * длительность видео идёт по реальному времени: если fps ниже частоты видео, кадры дублируются.
 */
@ModuleAnnotation(
   name = "Camera",
   category = Category.RENDER,
   description = "Ставишь камеру и пишешь с неё видео mp4/mov: с шейдерами, без HUD; играть при этом можно"
)
public final class CameraRecorder extends Module {
   public static final CameraRecorder INSTANCE = new CameraRecorder();
   private final KeySetting placeKey = new KeySetting("Поставить камеру здесь", GLFW.GLFW_KEY_F8);
   private final KeySetting recordKey = new KeySetting("Запись старт / стоп", GLFW.GLFW_KEY_F9);
   private final ModeSetting format = new ModeSetting("Формат", "mp4", "mov");
   private final ModeSetting fps = new ModeSetting("Кадров в секунду", "30", "60");
   private final ModeSetting encoder = new ModeSetting("Кодирование", "Видеокарта (VAAPI)", "Процессор (x264)");
   private final NumberSetting quality = new NumberSetting("Качество (меньше — лучше)", 18.0F, 10.0F, 32.0F, 1.0F);
   private final BooleanSetting showCamera = new BooleanSetting("Показывать камеру в мире", true);
   private Vec3d camPos;
   private float camYaw;
   private float camPitch;
   private Object world;
   private final boolean[] held = new boolean[2];
   // запись
   private volatile boolean recording;
   private Process ffmpeg;
   private Thread writer;
   private final ArrayBlockingQueue<Object[]> frames = new ArrayBlockingQueue<>(3);
   private final ArrayBlockingQueue<byte[]> pool = new ArrayBlockingQueue<>(4);
   private int[] pbo;
   private int pboIndex;
   private boolean pboPending;
   private int pendingCount;
   private int recW;
   private int recH;
   private long startNanos;
   private long written;
   private Path file;
   private Perspective savedPerspective;

   private CameraRecorder() {
   }

   // кадры чередуются: один рисуется для тебя и выводится на экран, следующий — с камеры и уходит в видео
   private boolean cameraPass;

   public boolean active() {
      return this.cameraPass && this.isEnabled() && this.recording && this.camPos != null && mc.player != null;
   }

   /** Сейчас рисуется кадр камеры: на экран он не выводится, рука и HUD в нём не рисуются. */
   public boolean cameraPass() {
      return this.cameraPass;
   }

   /** Начало кадра (GameRenderer.render): во время записи каждый второй кадр — с камеры. */
   public void beginFrame() {
      // кадр камеры — только когда видео нужен новый кадр, и никогда два подряд: остальные кадры твои
      boolean due = false;
      if (this.recording) {
         long target = (System.nanoTime() - this.startNanos) * (long)Integer.parseInt(this.fps.get()) / 1000000000L + 1L;
         due = target > this.written + (this.pboPending ? (long)this.pendingCount : 0L);
      }

      this.cameraPass = this.recording && due && !this.cameraPass && this.camPos != null && mc.player != null && mc.world != null;
   }

   private Vec3d viewPos;
   private float viewYaw;
   private float viewPitch;
   private boolean viewThird;

   public void saveView(Vec3d pos, float yaw, float pitch, boolean thirdPerson) {
      this.viewPos = pos;
      this.viewYaw = yaw;
      this.viewPitch = pitch;
      this.viewThird = thirdPerson;
   }

   /** После кадра камеры возвращает игровой камере твой вид: между кадрами её читают Aura и повороты. */
   public void restoreView() {
      if (this.viewPos == null) {
         return;
      }

      net.minecraft.client.render.Camera camera = mc.gameRenderer.getCamera();
      tech.pain.utility.mixin.accessors.CameraAccessor access = (tech.pain.utility.mixin.accessors.CameraAccessor)camera;
      access.setCustomRotation(this.viewYaw, this.viewPitch);
      access.pain$setPos(this.viewPos.x, this.viewPos.y, this.viewPos.z);
      access.pain$setThirdPerson(this.viewThird);
      this.viewPos = null;
   }

   // на время записи размытие в движении шейдеров выключено: смена ракурса для него выглядит как рывок
   private boolean blurOff;

   public boolean blurOff() {
      return this.blurOff;
   }

   public Vec3d camPos() {
      return this.camPos;
   }

   public float camYaw() {
      return this.camYaw;
   }

   public float camPitch() {
      return this.camPitch;
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.stopRecording();
   }

   private void notify(String text) {
      Pain.getInstance().getNotifyManager().addNotification("", Text.of("Camera: " + text));
   }

   @EventTarget
   public void onUpdate(EventUpdate event) {
      if (mc.player == null || mc.world == null) {
         return;
      }

      if (this.world != null && mc.world != this.world) {
         // другой мир — камера там не стоит
         this.stopRecording();
         this.camPos = null;
      }

      this.world = mc.world;
      KeySetting[] keys = {this.placeKey, this.recordKey};

      for (int i = 0; i < keys.length; ++i) {
         boolean down = PlayerIntersectionUtil.isKey(keys[i]);
         if (down && !this.held[i]) {
            if (i == 0) {
               this.place();
            } else if (this.recording) {
               this.stopRecording();
            } else {
               this.startRecording();
            }
         }

         this.held[i] = down;
      }
   }

   private void place() {
      if (this.recording) {
         this.notify("во время записи камеру не переставить");
         return;
      }

      net.minecraft.client.render.Camera camera = mc.gameRenderer.getCamera();
      this.camPos = camera.getPos();
      this.camYaw = camera.getYaw();
      this.camPitch = camera.getPitch();
      this.notify("поставлена. " + key(this.recordKey) + " — начать запись");
   }

   private void startRecording() {
      if (this.camPos == null) {
         this.place();
      }

      Framebuffer fb = mc.getFramebuffer();
      this.recW = fb.textureWidth;
      this.recH = fb.textureHeight;

      try {
         Path dir = Path.of(System.getProperty("user.home"), "Videos", "Forgotten");
         Files.createDirectories(dir);
         String name = "Forgotten_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + "." + this.format.get();
         this.file = dir.resolve(name);
         List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", this.recW + "x" + this.recH, "-framerate", this.fps.get(), "-i", "-"));
         String q = String.valueOf((int)this.quality.getCurrent());
         // кадр из видеопамяти лежит вверх ногами; стороны должны быть чётными для h264
         String even = "scale=trunc(iw/2)*2:trunc(ih/2)*2";
         if (this.encoder.is("Видеокарта (VAAPI)")) {
            cmd.addAll(List.of("-vaapi_device", "/dev/dri/renderD128", "-vf", "vflip," + even + ",format=nv12,hwupload", "-c:v", "h264_vaapi", "-qp", q));
         } else {
            cmd.addAll(List.of("-vf", "vflip," + even, "-c:v", "libx264", "-preset", "veryfast", "-crf", q, "-pix_fmt", "yuv420p"));
         }

         cmd.addAll(List.of("-movflags", "+faststart", this.file.toString()));
         ProcessBuilder pb = new ProcessBuilder(cmd);
         pb.redirectErrorStream(true);
         pb.redirectOutput(dir.resolve("ffmpeg.log").toFile());
         this.ffmpeg = pb.start();
      } catch (Exception e) {
         this.notify("не запустился ffmpeg: " + e.getMessage());
         return;
      }

      this.blurOff = true;
      Shaders.INSTANCE.refreshNow();
      this.frames.clear();
      this.pool.clear();

      for (int i = 0; i < 4; ++i) {
         this.pool.add(new byte[this.recW * this.recH * 4]);
      }

      final Process process = this.ffmpeg;
      this.writer = new Thread(() -> {
         try (OutputStream out = new BufferedOutputStream(process.getOutputStream(), 1 << 20)) {
            while (true) {
               Object[] frame = this.frames.poll(200L, TimeUnit.MILLISECONDS);
               if (frame == null) {
                  if (!this.recording) {
                     break;
                  }

                  continue;
               }

               byte[] data = (byte[])frame[0];
               int count = (Integer)frame[1];

               for (int i = 0; i < count; ++i) {
                  out.write(data);
               }

               this.pool.offer(data);
            }
         } catch (Exception ignored) {
         }
      }, "Forgotten-Camera-Writer");
      this.writer.setDaemon(true);
      this.writer.start();
      this.startNanos = System.nanoTime();
      this.written = 0L;
      this.pboPending = false;
      this.recording = true;
      this.notify("запись идёт → " + this.file.getFileName());
   }

   private void stopRecording() {
      if (!this.recording) {
         return;
      }

      this.recording = false;
      this.cameraPass = false;
      this.blurOff = false;
      Shaders.INSTANCE.refreshNow();

      final Process process = this.ffmpeg;
      final Thread thread = this.writer;
      final Path out = this.file;
      Thread finish = new Thread(() -> {
         try {
            if (thread != null) {
               thread.join(5000L);
            }

            if (process != null && !process.waitFor(60L, TimeUnit.SECONDS)) {
               process.destroy();
            }

            boolean ok = process != null && process.exitValue() == 0 && out != null && Files.size(out) > 0L;
            mc.execute(() -> this.notify(ok ? "сохранено: " + out : "ffmpeg не справился, смотри ~/Videos/Forgotten/ffmpeg.log"));
         } catch (Exception e) {
            mc.execute(() -> this.notify("ошибка при сохранении: " + e.getMessage()));
         }
      }, "Forgotten-Camera-Finish");
      finish.setDaemon(true);
      finish.start();
   }

   /** Вызывается сразу после отрисовки мира (шейдеры уже применены, HUD ещё нет). */
   public void capture() {
      if (!this.recording || !this.cameraPass) {
         return;
      }

      Framebuffer fb = mc.getFramebuffer();
      if (fb.textureWidth != this.recW || fb.textureHeight != this.recH) {
         this.stopRecording();
         this.notify("размер окна изменился — запись остановлена");
         return;
      }

      if (this.ffmpeg == null || !this.ffmpeg.isAlive()) {
         this.stopRecording();
         return;
      }

      int size = this.recW * this.recH * 4;
      if (this.pbo == null) {
         this.pbo = new int[]{GL15.glGenBuffers(), GL15.glGenBuffers()};
      }

      long due = (System.nanoTime() - this.startNanos) * (long)Integer.parseInt(this.fps.get()) / 1000000000L + 1L;
      int count = (int)(due - this.written);
      // забираем кадр, прочитанный в прошлый раз (он уже дошёл из видеопамяти)
      if (this.pboPending) {
         GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, this.pbo[this.pboIndex ^ 1]);
         ByteBuffer mapped = GL15.glMapBuffer(GL21.GL_PIXEL_PACK_BUFFER, GL15.GL_READ_ONLY);
         if (mapped != null) {
            byte[] data = this.pool.poll();
            if (data != null && this.pendingCount > 0) {
               mapped.get(data, 0, Math.min(size, mapped.remaining()));
               if (this.frames.offer(new Object[]{data, this.pendingCount})) {
                  this.written += (long)this.pendingCount;
               } else {
                  this.pool.offer(data);
               }
            } else if (data != null) {
               this.pool.offer(data);
            }

            GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
         }

         this.pboPending = false;
         count = (int)(due - this.written);
      }

      if (count <= 0) {
         GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
         return;
      }

      // читаем текущий кадр в свой буфер, без ожидания видеокарты
      int previousRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
      GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fb.fbo);
      GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, this.pbo[this.pboIndex]);
      GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, (long)size, GL15.GL_STREAM_READ);
      GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
      GL11.glReadPixels(0, 0, this.recW, this.recH, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
      GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
      GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousRead);
      this.pendingCount = count;
      this.pboPending = true;
      this.pboIndex ^= 1;
   }

   @EventTarget
   public void onRender3D(EventRender3D event) {
      if (this.camPos == null || this.recording || !this.showCamera.isEnabled()) {
         return;
      }

      // маленький «корпус» камеры и луч, куда она смотрит
      int color = Pain.getInstance().getThemeManager().getCurrentTheme().getColor().getRGB();
      double s = 0.18;
      Render3DUtil.drawBox(new Box(this.camPos.x - s, this.camPos.y - s, this.camPos.z - s, this.camPos.x + s, this.camPos.y + s, this.camPos.z + s), color, 1.5F);
      double yaw = Math.toRadians((double)this.camYaw);
      double pitch = Math.toRadians((double)this.camPitch);
      Vec3d dir = new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
      Render3DUtil.drawLine(this.camPos, this.camPos.add(dir.multiply(1.5)), color, 2.0F, true);
   }

   @EventTarget
   public void onRender2D(EventRender2D event) {
      if (!this.recording) {
         return;
      }

      // индикатор записи виден только тебе: HUD в видео не попадает
      long sec = (System.nanoTime() - this.startNanos) / 1000000000L;
      String text = String.format("REC  %02d:%02d", sec / 60L, sec % 60L);
      Font font = Fonts.MEDIUM.getFont(8.0F);
      float w = font.width(text) + 22.0F;
      float x = (float)mc.getWindow().getScaledWidth() - w - 10.0F;
      float pulse = 0.5F + 0.5F * (float)Math.sin((double)System.currentTimeMillis() / 250.0);
      DrawUtil.drawRoundedRect(event.getContext().getMatrices(), x, 10.0F, w, 15.0F, BorderRadius.all(4.0F), new ColorRGBA(8, 8, 12, 200));
      DrawUtil.drawRoundedRect(event.getContext().getMatrices(), x + 7.0F, 15.0F, 5.0F, 5.0F, BorderRadius.all(2.5F), new ColorRGBA(255, 50, 60, 140.0F + 115.0F * pulse));
      event.getContext().drawText(font, text, x + 16.0F, 14.0F, new ColorRGBA(245, 245, 250));
   }

   private static String key(KeySetting setting) {
      String name = setting.getKeyCode() <= 0 ? null : Keyboard.getKeyName(setting.getKeyCode());
      return name == null ? "бинд" : name;
   }
}
