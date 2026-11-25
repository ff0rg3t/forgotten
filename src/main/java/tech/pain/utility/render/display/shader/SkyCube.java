package tech.pain.utility.render.display.shader;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

/**
 * Куб вокруг камеры для небесных шейдеров: шейдеру нужно только направление взгляда.
 * Своя геометрия на прямом GL — не зависит от буферов и программ Minecraft.
 */
public final class SkyCube {
   private static final float R = 100.0F;
   private static int vao = -1;
   private static int vbo;

   private SkyCube() {
   }

   public static void draw() {
      if (vao == -1) {
         build();
      }

      GlStateManager._glBindVertexArray(vao);
      GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 36);
      GlStateManager._glBindVertexArray(0);
   }

   private static void build() {
      // шесть граней: по два треугольника, обход не важен — отсечение выключено
      float[][] faces = new float[][]{
         {-R, R, -R, R, R, -R, R, R, R, -R, R, R},
         {-R, -R, -R, -R, -R, R, R, -R, R, R, -R, -R},
         {-R, -R, -R, R, -R, -R, R, R, -R, -R, R, -R},
         {-R, -R, R, -R, R, R, R, R, R, R, -R, R},
         {-R, -R, -R, -R, R, -R, -R, R, R, -R, -R, R},
         {R, -R, -R, R, -R, R, R, R, R, R, R, -R}
      };
      int[] order = new int[]{0, 1, 2, 0, 2, 3};
      FloatBuffer buffer = MemoryUtil.memAllocFloat(faces.length * 6 * 3);

      for (float[] face : faces) {
         for (int index : order) {
            buffer.put(face[index * 3]).put(face[index * 3 + 1]).put(face[index * 3 + 2]);
         }
      }

      buffer.flip();
      vao = GlStateManager._glGenVertexArrays();
      GlStateManager._glBindVertexArray(vao);
      vbo = GL15.glGenBuffers();
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
      GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer, GL15.GL_STATIC_DRAW);
      GL20.glEnableVertexAttribArray(0);
      GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 12, 0L);
      GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
      GlStateManager._glBindVertexArray(0);
      MemoryUtil.memFree(buffer);
   }
}
