package tech.pain.base.irc;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Минимальный клиент IRC (RFC 1459/2812): один сервер, один канал, сообщения в памяти.
 * Чтение идёт в отдельном потоке, отправка — в своём (порядок сохраняется, окно не ждёт сеть).
 */
public final class IrcConnection {
   public static final IrcConnection INSTANCE = new IrcConnection();
   private static final int MAX_LINES = 400;
   // строка от сервера длиннее этого отбрасывается по хвосту: по протоколу IRC-строка до 512 байт
   private static final int MAX_LINE = 2000;
   // текст своего сообщения в байтах: вместе с префиксом и командой должен влезть в 512
   private static final int MAX_TEXT_BYTES = 400;
   private static final int TIMEOUT_MS = 10000;
   private final List<IrcLine> lines = new ArrayList<>();
   private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "pain-irc-send");
      t.setDaemon(true);
      return t;
   });
   private volatile Socket socket;
   private volatile BufferedWriter out;
   private volatile String state = "не подключен";
   private volatile String channel = "";
   private volatile String nick = "";
   private volatile boolean registered;
   private volatile int version;
   private int nickTries;

   private IrcConnection() {
   }

   public String state() {
      return this.state;
   }

   public String channel() {
      return this.channel;
   }

   public String nick() {
      return this.nick;
   }

   public boolean connected() {
      Socket s = this.socket;
      return s != null && s.isConnected() && !s.isClosed();
   }

   /** Меняется при каждом новом сообщении или очистке: по нему окно решает, пересчитывать ли строки. */
   public int version() {
      return this.version;
   }

   /** Копия истории для отрисовки. */
   public synchronized List<IrcLine> history() {
      return new ArrayList<>(this.lines);
   }

   public synchronized void clear() {
      this.lines.clear();
      this.version++;
   }

   public void connect(String host, int port, boolean tls, String nick, String channel) {
      this.disconnect();
      this.nick = nick;
      this.channel = channel;
      this.registered = false;
      this.nickTries = 0;
      this.state = "подключение к " + host + ":" + port + "...";
      Thread thread = new Thread(() -> this.run(host, port, tls), "pain-irc");
      thread.setDaemon(true);
      thread.start();
   }

   public void disconnect() {
      Socket s = this.socket;
      this.socket = null;
      this.out = null;
      this.registered = false;
      if (s != null) {
         this.state = "отключен";
         try {
            s.close();
         } catch (IOException ignored) {
         }
      }
   }

   private void run(String host, int port, boolean tls) {
      Socket s = null;
      try {
         s = tls ? SSLSocketFactory.getDefault().createSocket() : new Socket();
         // сокет публикуем до соединения: disconnect() закроет его и во время подключения, и во время TLS
         this.socket = s;
         s.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
         s.setSoTimeout(TIMEOUT_MS);
         if (s instanceof SSLSocket ssl) {
            ssl.startHandshake();
         }

         // на чтение таймаут не ставим: IRC может молчать минутами, сервер сам шлёт PING
         s.setSoTimeout(0);
         this.out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
         this.send("NICK " + this.nick);
         this.send("USER " + this.nick + " 0 * :Forgotten client");
         this.state = "подключение...";
         try (BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = readBounded(in, MAX_LINE)) != null) {
               if (!line.isEmpty()) {
                  this.handle(line);
               }
            }
         }

         // сервер сам закрыл соединение: сокет всё ещё наш, значит отключение не по команде
         if (this.socket == s) {
            this.add(IrcLine.system("соединение закрыто сервером"));
         }
      } catch (Exception e) {
         // ошибку показываем, только если отключение не наше: disconnect() уже убрал сокет
         if (this.socket == s) {
            this.add(IrcLine.system("ошибка: " + e.getMessage()));
         }
      } finally {
         // чужой поток не трогаем: при переподключении сокет уже новый
         if (this.socket == s) {
            this.socket = null;
            this.out = null;
            this.registered = false;
            this.state = "отключен";
         }
      }
   }

   /** Строка из потока без роста памяти: всё сверх max символов отбрасывается, до конца строки читаем. null — поток закрыт. */
   private static String readBounded(BufferedReader in, int max) throws IOException {
      StringBuilder sb = new StringBuilder();
      int c;
      while ((c = in.read()) != -1) {
         if (c == '\n') {
            return sb.toString();
         }

         if (c != '\r' && sb.length() < max) {
            sb.append((char)c);
         }
      }

      return null;
   }

   private void handle(String line) {
      if (line.startsWith("PING")) {
         this.send("PONG" + line.substring(4));
         return;
      }

      String prefix = "";
      String rest = line;
      if (line.startsWith(":")) {
         int sp = line.indexOf(' ');
         if (sp < 0) {
            return;
         }

         prefix = line.substring(1, sp);
         rest = line.substring(sp + 1);
      }

      String from = prefix.contains("!") ? prefix.substring(0, prefix.indexOf('!')) : prefix;
      String[] parts = rest.split(" ", 3);
      String cmd = parts[0];
      switch (cmd) {
         case "001":
            if (this.registered) {
               break;
            }

            this.registered = true;
            this.state = "в сети как " + this.nick;
            if (!this.channel.isEmpty()) {
               this.send("JOIN " + this.channel);
            }
            break;
         case "433":
            // ник занят: пробуем с подчёркиванием, до трёх раз
            if (!this.registered && this.nickTries < 3) {
               ++this.nickTries;
               this.nick = this.nick + "_";
               this.send("NICK " + this.nick);
            }
            break;
         case "PRIVMSG":
            if (parts.length == 3) {
               String target = parts[1];
               String text = parts[2].startsWith(":") ? parts[2].substring(1) : parts[2];
               boolean priv = !target.startsWith("#") && !target.startsWith("&");
               this.add(new IrcLine(priv ? "[лс] " + from : from, text, false));
            }
            break;
         case "JOIN":
            if (!from.isEmpty()) {
               this.add(IrcLine.system(from + " зашёл в " + this.channel));
            }
            break;
         case "PART":
         case "QUIT":
            if (!from.isEmpty()) {
               this.add(IrcLine.system(from + " вышел"));
            }
            break;
         case "ERROR":
            this.add(IrcLine.system(rest));
            break;
         default:
            break;
      }
   }

   /** Отправка одной строки протокола: в отдельном потоке, по порядку. Переводы строк режем, чтобы нельзя было вставить лишнюю команду. */
   public void send(String raw) {
      BufferedWriter w = this.out;
      if (w == null) {
         return;
      }

      String clean = raw.replace('\r', ' ').replace('\n', ' ');
      this.sender.execute(() -> {
         try {
            w.write(clean + "\r\n");
            w.flush();
         } catch (IOException e) {
            this.add(IrcLine.system("не отправлено: " + e.getMessage()));
         }
      });
   }

   /** Переход в другой канал (команда /join). */
   public void join(String next) {
      if (!this.connected()) {
         this.add(IrcLine.system("сначала подключись"));
         return;
      }

      this.channel = next;
      this.send("JOIN " + next);
   }

   /** Смена ника (команда /nick). */
   public void changeNick(String next) {
      if (!this.connected()) {
         this.nick = next;
         return;
      }

      this.send("NICK " + next);
   }

   /** Сообщение в текущий канал от себя (в истории отмечается отдельно). */
   public void say(String text) {
      String clean = truncateUtf8(text, MAX_TEXT_BYTES);
      if (this.channel.isEmpty() || !this.connected()) {
         this.add(IrcLine.system("сначала подключись и выбери канал"));
         return;
      }

      this.send("PRIVMSG " + this.channel + " :" + clean);
      this.add(new IrcLine(this.nick, clean, true));
   }

   /** Обрезка по байтам UTF-8: кириллица весит два байта, а лимит IRC считается в байтах. */
   static String truncateUtf8(String text, int maxBytes) {
      int bytes = 0;
      int i = 0;
      while (i < text.length()) {
         int cp = text.codePointAt(i);
         int size = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
         if (bytes + size > maxBytes) {
            break;
         }

         bytes += size;
         i += Character.charCount(cp);
      }

      return text.substring(0, i);
   }

   public synchronized void add(IrcLine line) {
      this.lines.add(line);
      if (this.lines.size() > MAX_LINES) {
         this.lines.subList(0, this.lines.size() - MAX_LINES).clear();
      }

      this.version++;
   }

   /** Строка истории: ник, текст и признак своего сообщения. */
   public static final class IrcLine {
      public final String who;
      public final String text;
      public final boolean mine;
      public final boolean system;

      IrcLine(String who, String text, boolean mine) {
         this.who = who;
         this.text = text;
         this.mine = mine;
         this.system = false;
      }

      private IrcLine(String text) {
         this.who = "";
         this.text = text;
         this.mine = false;
         this.system = true;
      }

      public static IrcLine system(String text) {
         return new IrcLine(text);
      }
   }
}
