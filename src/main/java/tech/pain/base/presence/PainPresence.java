package tech.pain.base.presence;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import tech.pain.client.modules.impl.render.Nametags;

/**
 * Значки Pain: кто из игроков тоже сидит в Pain. Раз в минуту клиент получает список ников с сайта;
 * если включено «Показывать меня другим Pain», шлёт туда свой ник (только ник, без пароля и токена).
 * Ошибки сети молча пропускаются: без сайта значков просто не будет.
 */
public final class PainPresence {
   public static final String SERVER = "http://de-bots4.h1cloud.net:25065";
   private static final long PERIOD_MS = 60_000L;
   private static volatile Set<String> online = Collections.emptySet();
   private static boolean started;

   private PainPresence() {
   }

   public static synchronized void start() {
      if (started) {
         return;
      }

      started = true;
      Thread thread = new Thread(PainPresence::loop, "pain-presence");
      thread.setDaemon(true);
      thread.start();
   }

   public static boolean isPainUser(String nick) {
      return nick != null && online.contains(nick.toLowerCase(Locale.ROOT));
   }

   private static void loop() {
      while (true) {
         try {
            if (Nametags.INSTANCE.sendsPresence()) {
               post(MinecraftClient.getInstance().getSession().getUsername());
            }

            fetch();
         } catch (Exception ignored) {
         }

         try {
            Thread.sleep(PERIOD_MS);
         } catch (InterruptedException e) {
            return;
         }
      }
   }

   private static void post(String nick) throws Exception {
      if (nick == null || nick.isEmpty()) {
         return;
      }

      JsonObject body = new JsonObject();
      body.addProperty("nick", nick);
      HttpURLConnection con = open("/api/presence", "POST");
      con.setDoOutput(true);
      con.setRequestProperty("Content-Type", "application/json");
      try (OutputStream out = con.getOutputStream()) {
         out.write(body.toString().getBytes(StandardCharsets.UTF_8));
      }

      con.getResponseCode();
      con.disconnect();
   }

   private static void fetch() throws Exception {
      HttpURLConnection con = open("/api/presence", "GET");
      if (con.getResponseCode() == 200) {
         try (InputStream in = con.getInputStream()) {
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray nicks = json.getAsJsonArray("nicks");
            Set<String> set = new HashSet<>();
            for (JsonElement element : nicks) {
               set.add(element.getAsString().toLowerCase(Locale.ROOT));
            }

            online = set;
         }
      }

      con.disconnect();
   }

   private static HttpURLConnection open(String path, String method) throws Exception {
      HttpURLConnection con = (HttpURLConnection)URI.create(SERVER + path).toURL().openConnection();
      con.setRequestMethod(method);
      con.setConnectTimeout(4000);
      con.setReadTimeout(4000);
      return con;
   }
}
