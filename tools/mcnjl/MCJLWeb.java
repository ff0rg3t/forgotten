// MCJLWeb.java — инжектор Minecraft с браузерным GUI.
// Никакого AWT/Swing: поднимается HTTP-сервер на 127.0.0.1, страница открывается в браузере.
// Всё то же, что у Swing-версии: сканирование JVM, поиск Minecraft, attach, shim-агент, entry-класс.
//
// сборка: javac MCJL.java MCJLWeb.java && jar cfm MCJL.jar MCJL.manifest MCJL*  (см. manifest)
// запуск: java -jar MCJL.jar   -> браузер открывается сам на http://127.0.0.1:7878
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;

public class MCJLWeb {
   private static final ArrayDeque<String> LOG = new ArrayDeque<>();
   private static final java.util.Set<String> LOG_KEYS = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
   private static String selfJar;
   private static int port;

   private record VmRow(String pid, String cmd, boolean mc) {
   }

   public static void main(String[] args) {
      try {
         selfJar = new File(MCJLWeb.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getAbsolutePath();
      } catch (Exception e) {
         selfJar = null;
      }

      int base = args.length > 0 && args[0].matches("\\d+") ? Integer.parseInt(args[0]) : 7878;
      HttpServer server = null;
      for (port = base; port < base + 40; port++) {
         try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
            break;
         } catch (IOException e) {
            // порт занят — берём следующий
         }
      }

      if (server == null) {
         System.out.println("свободного порта не нашлось (" + base + ".." + (base + 40) + ")");
         return;
      }

      server.createContext("/", MCJLWeb::serveIndex);
      server.createContext("/api/processes", MCJLWeb::serveProcesses);
      server.createContext("/api/inject", MCJLWeb::serveInject);
      server.createContext("/api/upload", MCJLWeb::serveUpload);
      server.createContext("/api/log", MCJLWeb::serveLog);
      server.createContext("/favicon.ico", ex -> reply(ex, 204, new byte[0], "image/x-icon"));
      server.start();
      log("сервер вёб-ui: http://127.0.0.1:" + port);
      openBrowser("http://127.0.0.1:" + port);

      try {
         new java.util.concurrent.CountDownLatch(1).await();
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
      }
   }

   // ------------------------------------------------------------------- endpoints

   private static void serveIndex(HttpExchange ex) throws IOException {
      if (!ex.getRequestMethod().equals("GET")) {
         reply(ex, 405, "GET only".getBytes(StandardCharsets.UTF_8), "text/plain");
         return;
      }

      reply(ex, 200, PAGE.getBytes(StandardCharsets.UTF_8), "text/html; charset=utf-8");
   }

   private static void serveProcesses(HttpExchange ex) throws IOException {
      StringBuilder json = new StringBuilder("[");
      boolean first = true;
      for (VmRow row : scanProcesses()) {
         if (!first) {
            json.append(",");
         }

         first = false;
         json.append("{\"pid\":\"").append(jsonEsc(row.pid())).append("\",\"cmd\":\"").append(jsonEsc(row.cmd()))
            .append("\",\"mc\":").append(row.mc()).append("}");
      }

      json.append("]");
      reply(ex, 200, json.toString().getBytes(StandardCharsets.UTF_8), "application/json; charset=utf-8");
   }

   private static void serveLog(HttpExchange ex) throws IOException {
      StringBuilder out = new StringBuilder();
      synchronized (LOG) {
         for (String line : LOG) {
            out.append(line).append('\n');
         }
      }

      reply(ex, 200, out.toString().getBytes(StandardCharsets.UTF_8), "text/plain; charset=utf-8");
   }

   /** Загрузка jar через браузер: multipart -> tmp-файл, путь возвращаем json'ом */
   private static void serveUpload(HttpExchange ex) throws IOException {
      if (!ex.getRequestMethod().equals("POST")) {
         reply(ex, 405, "POST only".getBytes(StandardCharsets.UTF_8), "text/plain");
         return;
      }

      try (InputStream in = ex.getRequestBody()) {
         byte[] body = in.readAllBytes();
         if (body.length == 0) {
            reply(ex, 400, "{\"error\":\"пустой body\"}".getBytes(StandardCharsets.UTF_8), "application/json");
            return;
         }

         String ctype = ex.getRequestHeaders().getFirst("Content-Type");
         String boundary = ctype != null && ctype.contains("boundary=") ? ctype.substring(ctype.indexOf("boundary=") + 9).trim() : "";
         byte[] needle = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
         byte[] closeNeedle = ("--" + boundary + "--").getBytes(StandardCharsets.ISO_8859_1);
         int b = indexOf(body, needle, 0);
         if (b < 0) {
            reply(ex, 400, "{\"error\":\"не вижу boundary\"}".getBytes(StandardCharsets.UTF_8), "application/json");
            return;
         }

         // идём по частям: от границы части до следующей границы
         while (b >= 0) {
            int headEnd = indexOf(body, "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1), b);
            if (headEnd < 0) {
               break;
            }

            String head = new String(body, b, headEnd - b, StandardCharsets.ISO_8859_1);
            int next = indexOf(body, needle, b + 1);
            if (head.contains("filename=")) {
               int contentStart = headEnd + 4;
               int contentEnd = (next >= 0 ? next : body.length) - 2;
            File tmp = File.createTempFile("mcnl-upload-", ".jar");
            try (OutputStream out = Files.newOutputStream(tmp.toPath())) {
               out.write(body, contentStart, Math.max(0, contentEnd - contentStart));
            }

            tmp.deleteOnExit();
               log("upload ok: " + tmp.getAbsolutePath() + " (" + tmp.length() + " байт)");
               reply(ex, 200, ("{\"path\":\"" + jsonEsc(tmp.getAbsolutePath()) + "\"}").getBytes(StandardCharsets.UTF_8), "application/json");
               return;
            }

            // следующая часть; трейлер "--boundary--" останавливает проход
            b = next >= 0 && bytesStartWith(body, next, closeNeedle) ? -1 : next;
         }

         reply(ex, 400, "{\"error\":\"файл в multipart не найден\"}".getBytes(StandardCharsets.UTF_8), "application/json");
      }
   }

   private static boolean bytesStartWith(byte[] data, int at, byte[] prefix) {
      if (at < 0 || at > data.length - prefix.length) {
         return false;
      }

      for (int i = 0; i < prefix.length; i++) {
         if (data[at + i] != prefix[i]) {
            return false;
         }
      }

      return true;
   }

   private static void serveInject(HttpExchange ex) throws IOException {
      Map<String, String> form = parseForm(ex.getRequestBody());
      String pid = form.getOrDefault("pid", "");
      String jarPath = form.getOrDefault("jar", "");
      String entry = form.getOrDefault("entry", "").trim();
      if (pid.isEmpty() || jarPath.isEmpty()) {
         reply(ex, 400, "{\"error\":\"pid и jar обязательны\"}".getBytes(StandardCharsets.UTF_8), "application/json");
         return;
      }

      File jarFile = new File(jarPath);
      if (!jarFile.isFile()) {
         log("PID " + pid + ": пути нет: " + jarPath);
         reply(ex, 400, "{\"error\":\"путь заявлен, файла нет\"}".getBytes(StandardCharsets.UTF_8), "application/json");
         return;
      }

      new Thread(() -> {
         try {
            String agent;
            String agentArgs = "";
            if (selfJar == null) {
               log("не могу найти свой jar (запуск был не через java -jar) — шим недоступен");
               return;
            }

            if (hasAgentClass(jarPath)) {
               agent = jarPath;
               log("PID " + pid + ": jar сам агент — loadAgent напрямую");
            } else if (jarFile.length() < 80L * 1024 * 1024 * 1024) {
               agent = selfJar;
               agentArgs = "-target=" + jarPath;
               if (!entry.isEmpty()) {
                  agentArgs += ";-entry=" + entry;
               }

               log("PID " + pid + ": jar не агент — инжект через шим " + selfJar + (entry.isEmpty() ? "" : ", entry=" + entry));
            } else {
               log("PID " + pid + ": файл подозрительно огромный, инжект отказа");
               return;
            }

            VirtualMachine vm = VirtualMachine.attach(pid);
            try {
               vm.loadAgent(agent, agentArgs);
               Properties props = vm.getSystemProperties();
               String marker = props.getProperty("MCJL.loaded");
               log("PID " + pid + ": loadAgent ok, маркер MCJL.loaded=" + marker);
            } finally {
               vm.detach();
            }
         } catch (Throwable t) {
            log("PID " + pid + ": ошибка инжекта — " + t);
         }
      }, "mcnl-inject").start();

      reply(ex, 200, "{\"ok\":true}".getBytes(StandardCharsets.UTF_8), "application/json");
   }

   // ------------------------------------------------------------------- scan

   private static List<VmRow> scanProcesses() {
      List<VmRow> rows = new ArrayList<>();
      for (VirtualMachineDescriptor d : VirtualMachine.list()) {
         long pid = -1L;
         try {
            pid = Long.parseLong(d.id());
         } catch (NumberFormatException ignored) {
         }

         String cmd = pid <= 0 ? "" : ProcessHandle.of(pid).map(p -> p.info().commandLine().orElse("")).orElse("");
         boolean mc = isMc(d.displayName(), cmd);
         rows.add(new VmRow(d.id(), cmd.isEmpty() ? String.valueOf(d.displayName()) : cmd, mc));
      }

      rows.sort((a, b) -> Boolean.compare(b.mc(), a.mc()));
      return rows;
   }

   private static boolean isMc(String displayName, String cmd) {
      String lower = (displayName == null ? "" : displayName) + " " + cmd;
      lower = lower.toLowerCase();
      return lower.contains("minecraft") || lower.contains("net.minecraft") || lower.contains("fabric")
         || lower.contains("quilt") || lower.contains("forge") || lower.contains("neoforge") || lower.contains("mc.jar");
   }

   private static boolean hasAgentClass(String jarPath) {
      try (JarFile jar = new JarFile(jarPath)) {
         Manifest manifest = jar.getManifest();
         return manifest != null && manifest.getMainAttributes().getValue("Agent-Class") != null;
      } catch (IOException e) {
         return false;
      }
   }

   // ------------------------------------------------------------------- helpers

   private static Map<String, String> parseForm(InputStream in) throws IOException {
      Map<String, String> out = new LinkedHashMap<>();
      String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      for (String pair : raw.split("&")) {
         int eq = pair.indexOf('=');
         if (eq <= 0) {
            continue;
         }

         String key = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
         String value = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
         out.put(key, value);
      }

      return out;
   }

   private static String jsonEsc(String s) {
      StringBuilder out = new StringBuilder();
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         if (c == '"' || c == '\\') {
            out.append('\\').append(c);
         } else if (c == '\n') {
            out.append("\\n");
         } else if (c == '\r') {
            out.append("\\r");
         } else if (c < 32) {
            out.append(String.format("\\u%04x", (int)c));
         } else {
            out.append(c);
         }
      }

      return out.toString();
   }

   private static int indexOf(byte[] haystack, byte[] needle, int from) {
      for (int i = Math.max(0, from); i <= haystack.length - needle.length; i++) {
         boolean ok = true;
         for (int j = 0; j < needle.length && ok; j++) {
            if (haystack[i + j] != needle[j]) {
               ok = false;
            }
         }

         if (ok) {
            return i;
         }
      }

      return -1;
   }

   private static void log(String line) {
      String stamped = new java.util.Date() + " " + line;
      synchronized (LOG) {
         LOG.addLast(stamped);
         while (LOG.size() > 250) {
            LOG.removeFirst();
         }
      }
   }

   private static void reply(HttpExchange ex, int code, byte[] body, String ctype) throws IOException {
      ex.getResponseHeaders().set("Content-Type", ctype);
      ex.sendResponseHeaders(code, body.length == 0 ? -1 : body.length);
      try (OutputStream out = ex.getResponseBody()) {
         out.write(body);
      }
   }

   private static void openBrowser(String url) {
      String[][] commands = {{"xdg-open", url}, {"gio", "open " + url}, {"kde-open", url}};
      for (String[] cmd : commands) {
         try {
            Runtime.getRuntime().exec(cmd);
            log("браузер должен открыться: " + url);
            return;
         } catch (Throwable e) {
            // следующий кандидат
         }
      }

      log("открой руками: " + url);
   }

   // ------------------------------------------------------------------- page

   private static final String PAGE = """
      <!doctype html>
      <html lang="ru"><head><meta charset="utf-8">
      <title>MCJL — инжектор в Minecraft</title>
      <style>
        :root { color-scheme: dark; }
        body { background: #0e1013; color: #d7dae0; font: 14px/1.5 system-ui, sans-serif; margin: 0; padding: 24px; }
        h1 { font-size: 18px; font-weight: 600; color: #fff; }
        row, section { max-width: 900px; margin: 0 auto; }
        table { width: 100%%; border-collapse: collapse; background: #16191e; border-radius: 10px; overflow: hidden; }
        th, td { padding: 7px 12px; text-align: left; font-size: 12.5px; border-bottom: 1px solid #23282f; }
        th { color: #8f97a5; font-weight: 500; position: sticky; top: 0; background: #1c2027; }
        tr.mc td { background: #182a22; }
        tr.sel td { background: #23343c !important; }
        tr:hover td { background: #212832; cursor: pointer; }
        .badge { color: #7ee2a8; font-weight: 600; }
        input { background: #16191e; border: 1px solid #2c323b; border-radius: 7px; color: #d7dae0; padding: 7px 10px; width: 100%%; box-sizing: border-box; }
        button { background: #2f6feb; color: #fff; border: 0; border-radius: 7px; padding: 8px 18px; cursor: pointer; font-weight: 600; }
        button:hover { background: #3f7ef3; }
        button.ghost { background: #23282f; }
        #log { background: #0a0c0f; border: 1px solid #1d2127; border-radius: 10px; padding: 10px 12px;
               font: 12px/1.5 ui-monospace, monospace; color: #9aa4b2; height: 190px; overflow-y: auto; white-space: pre-wrap; }
        .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
        .hint { color: #8f97a5; font-size: 12px; }
      </style></head>
      <body>
      <section>
        <h1>MCJL — инжектор в Minecraft <span class="hint">browser-UI</span></h1>
        <p class="hint">выбери процесс, укажи jar (путь или файл), при желании entry-класс — и «Инжект»</p>
        <table><thead><tr><th>MC</th><th>PID</th><th>команда/класс</th></tr></thead><tbody id="rows"></tbody></table>
        <p style="margin: 14px 0 6px"><label>Jar (путь):</label> <div style="display:flex; gap:8px">
        <input id="jar" placeholder="/path/to/Pain.v1.3.jar"> <button class="ghost" id="pick">загрузить файл…</button>
        <input type="file" id="file" accept=".jar" hidden></div></p>
        <div class="grid" style="margin-bottom: 10px">
          <label>Класс инита (entry):<input id="entry" placeholder="tech.pain.client.inject.InjectEntry"></label>
          <label style="display:flex; align-items:end"><button id="go" style="width:100%%">Инжект</button></label>
        </div>
        <div id="log"></div>
      </section>
      <script>
        let selPid = null;
        async function scans() {
          let rows = await (await fetch('/api/processes')).json();
          let body = document.getElementById('rows');
          const prev = selPid;
          body.innerHTML = '';
          let firstMc = null;
          for (const r of rows) {
            let tr = document.createElement('tr');
            if (r.mc) tr.className += ' mc';
            if (r.pid === selPid) tr.className += ' sel';
            tr.innerHTML = '<td>' + (r.mc ? '<span class="badge">[MC]</span>' : '') + '</td><td>' + r.pid + '</td><td>' + r.cmd + '</td>';
            tr.onclick = () => { selPid = r.pid; scans(); };
            body.appendChild(tr);
            if (r.mc && !firstMc) firstMc = r.pid;
          }
          if (!selPid && firstMc) { selPid = firstMc; scans(); }
        }
        async function updateLog() {
          let t = await (await fetch('/api/log')).text();
          const log = document.getElementById('log');
          log.textContent = t;
          log.scrollTop = log.scrollHeight;
        }
        document.getElementById('go').onclick = async () => {
          if (!selPid) { alert('выбери процесс'); return; }
          let jar = document.getElementById('jar').value.trim();
          if (!jar) { alert('укажи путь к jar или загрузи файл'); return; }
          const fd = new URLSearchParams();
          fd.set('pid', selPid);
          fd.set('jar', jar);
          fd.set('entry', document.getElementById('entry').value);
          await fetch('/api/inject', { method: 'POST', body: fd });
        };
        document.getElementById('pick').onclick = () => document.getElementById('file').click();
        document.getElementById('file').onchange = async (e) => {
          const f = e.target.files[0];
          if (!f) return;
          const fd = new FormData(); fd.append('file', f, f.name);
          const resp = await (await fetch('/api/upload', { method: 'POST', body: fd })).json();
          if (resp.path) document.getElementById('jar').value = resp.path;
        };
        setInterval(scans, 2000); setInterval(updateLog, 800); scans(); updateLog();
      </script>
      </body></html>
      """;
}
