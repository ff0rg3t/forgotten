package tech.pain.utility.render.display.shader;

import com.mojang.blaze3d.platform.GlStateManager;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

/**
 * Своя GL-программа в обход загрузчика шейдеров Minecraft: под Iris незнакомые ключи
 * не грузятся («Missing program ... in override list»), поэтому небо собираем сами.
 */
public final class RawProgram {
   private final int program;
   private final Map<String, Integer> uniforms = new HashMap<>();

   private RawProgram(int program) {
      this.program = program;
   }

   /** Собирает программу из файлов ресурсов вида «sky/vertex.vsh». null — не получилось. */
   public static RawProgram load(String vertexPath, String fragmentPath) {
      String vertexSource = read(vertexPath);
      String fragmentSource = read(fragmentPath);
      if (vertexSource == null || fragmentSource == null) {
         return null;
      }

      int vertex = compile(GL20.GL_VERTEX_SHADER, vertexSource, vertexPath);
      int fragment = compile(GL20.GL_FRAGMENT_SHADER, fragmentSource, fragmentPath);
      if (vertex == 0 || fragment == 0) {
         if (vertex != 0) {
            GL20.glDeleteShader(vertex);
         }

         if (fragment != 0) {
            GL20.glDeleteShader(fragment);
         }

         return null;
      }

      int program = GL20.glCreateProgram();
      GL20.glAttachShader(program, vertex);
      GL20.glAttachShader(program, fragment);
      GL20.glLinkProgram(program);
      GL20.glDeleteShader(vertex);
      GL20.glDeleteShader(fragment);
      if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) {
         System.err.println("[Forgotten] Небо-шейдер не слинковался: " + vertexPath + " / " + fragmentPath + "\n" + GL20.glGetProgramInfoLog(program));
         GL20.glDeleteProgram(program);
         return null;
      }

      return new RawProgram(program);
   }

   private static String read(String path) {
      try (InputStream in = RawProgram.class.getResourceAsStream("/assets/pain/shaders/core/" + path)) {
         if (in == null) {
            System.err.println("[Forgotten] Нет файла небо-шейдера: " + path);
            return null;
         }

         return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      } catch (Exception e) {
         System.err.println("[Forgotten] Не прочитать небо-шейдер " + path + ": " + e);
         return null;
      }
   }

   private static int compile(int type, String source, String path) {
      int shader = GL20.glCreateShader(type);
      GL20.glShaderSource(shader, source);
      GL20.glCompileShader(shader);
      if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
         System.err.println("[Forgotten] Небо-шейдер не собрался: " + path + "\n" + GL20.glGetShaderInfoLog(shader));
         GL20.glDeleteShader(shader);
         return 0;
      }

      return shader;
   }

   public RawProgram use() {
      GlStateManager._glUseProgram(this.program);
      return this;
   }

   private int location(String name) {
      return this.uniforms.computeIfAbsent(name, n -> GL20.glGetUniformLocation(this.program, n));
   }

   public void uniform1f(String name, float value) {
      int location = this.location(name);
      if (location >= 0) {
         GL20.glUniform1f(location, value);
      }

   }

   public void uniform2f(String name, float x, float y) {
      int location = this.location(name);
      if (location >= 0) {
         GL20.glUniform2f(location, x, y);
      }

   }

   public void uniform3f(String name, float x, float y, float z) {
      int location = this.location(name);
      if (location >= 0) {
         GL20.glUniform3f(location, x, y, z);
      }

   }

   public void uniform4f(String name, float x, float y, float z, float w) {
      int location = this.location(name);
      if (location >= 0) {
         GL20.glUniform4f(location, x, y, z, w);
      }

   }

   public void matrix(String name, Matrix4f matrix) {
      int location = this.location(name);
      if (location < 0) {
         return;
      }

      try (MemoryStack stack = MemoryStack.stackPush()) {
         FloatBuffer buffer = stack.mallocFloat(16);
         matrix.get(buffer);
         GL20.glUniformMatrix4fv(location, false, buffer);
      }
   }
}
