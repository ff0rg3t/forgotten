// MCJL.java — инжектор GUI: ищет JVM-процессы Minecraft через jdk.attach (Agent Load API),
// грузит выбранный jar в живой процесс. Есть два режима:
//
//   1) целевой jar сам агент (в манифесте есть Agent-Class)  -> loadAgent(целевой jar)
//   2) целевой jar обычный (Fabric-мод и т.п.)              -> вместо него loadAgent(MCJL.jar)
//      шим-агент MCJLBootstrap.agentmain добавляет jar в classpath игры и вызывает entry-класс
//
// сборка (в этой папке):
//   javac MCJL.java
//   jar cfm MCJL.jar MCJL.manifest MCJL.class 'MCJL$*.class' MCJLBootstrap.class
// запуск: java -jar MCJL.jar
//
// если целевой jar — Fabric-мод: entry = класс с пустым конструктором, который делает инициализацию мода
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.io.File;
import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.DefaultListModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;

/** Шим-агент: он и есть то, что грузится в целевую JVM, если выбранный jar не агент сам по себе */
class MCJLBootstrap {
   /** Instrumentation этой JVM — мод забирает через рефлексию для retransform целей */
   public static volatile Instrumentation INST;

   /** Загрузчик игры: у Fabric это KnotClassLoader — в нём живут классы Minecraft и Fabric API */
   private static ClassLoader gameClassLoader() {
      ClassLoader found = null;
      for (Thread thread : Thread.getAllStackTraces().keySet()) {
         ClassLoader cl = thread.getContextClassLoader();
         if (cl != null && cl.getClass().getName().startsWith("net.fabricmc.loader")) {
            found = cl;
            break;
         }
      }

      // запуск вне Fabric (dev runner, чистый java) — системный
      return found != null ? found : ClassLoader.getSystemClassLoader();
   }

   public static void agentmain(String args, Instrumentation inst) throws Exception {
      INST = inst;
      String target = null;
      String entry = null;
      if (args != null) {
         for (String part : args.split(";", -1)) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2) {
               if (kv[0].equals("-target")) target = kv[1];
               if (kv[0].equals("-entry")) entry = kv[1];
            }
         }
      }

      if (target == null) {
         // без target — MCJL.jar грузится как обычный агент, ничего не делаем
         System.setProperty("MCJL.loaded", "true");
         return;
      }

      File jar = new File(target);
      if (!jar.isFile()) {
         throw new IOException("target jar не существует: " + target);
      }

      // jar попадает в системный classpath; JarFile ЗАКРЫВАТЬ нельзя — javadoc Instrumentation требует держать открытым
      inst.appendToSystemClassLoaderSearch(new JarFile(jar));

      if (entry != null && !entry.isEmpty()) {
         // загрузчик мода: self-first по jar-целям, родитель — игровой KnotClassLoader.
         // Критично: модовые классы должны быть определены ДЕТЬМИ Knot-загрузчика, иначе
         // Minecraft-классы из system-загрузчика для них недостижимы (NoClassDefFoundError)
         ClassLoader parent = gameClassLoader();
         URLClassLoader loader = new URLClassLoader(new java.net.URL[]{jar.toURI().toURL()}, parent);
         Class<?> clazz = Class.forName(entry, true, loader);
         clazz.getDeclaredConstructor().newInstance();
      }

      System.setProperty("MCJL.loaded", "true");
   }
}

/** GUI: список JVM, выбор jar, инжект, консоль статуса */
public class MCJL extends JFrame {

   record VmRow(String pid, String cmd, boolean mc) {
      @Override
      public String toString() {
         return (this.mc ? "[MC] " : "     ") + this.pid + "  " + this.cmd;
      }
   }

   private final DefaultListModel<VmRow> processes = new DefaultListModel<>();
   private final JList<VmRow> list = new JList<>(this.processes);
   private final JTextField jarField = new JTextField(44);
   private final JTextField entryField = new JTextField(28);
   private final JTextArea console = new JTextArea(10, 80);
   private final JCheckBox autoRefresh = new JCheckBox("авто-обновление каждые 2с", true);
   private final JLabel status = new JLabel(" ");
   private final Timer refreshTimer;

   public MCJL() throws Exception {
      super("MCJL — инжектор в Minecraft");
      setLook();

      this.setDefaultCloseOperation(EXIT_ON_CLOSE);
      this.setLayout(new BorderLayout(8, 8));

      // --- панель: целевой jar + entry ---
      JPanel top = new JPanel(new BorderLayout(6, 6));
      top.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));

      JPanel farRow = new JPanel(new BorderLayout(6, 6));
      farRow.add(new JLabel("Jar:"), BorderLayout.WEST);
      farRow.add(this.jarField, BorderLayout.CENTER);
      JButton browse = new JButton("...");
      browse.addActionListener(e -> this.pickJar());
      farRow.add(browse, BorderLayout.EAST);

      JPanel entryRow = new JPanel(new BorderLayout(6, 6));
      entryRow.add(new JLabel("Класс инита (опционально, для не-агентного jar):"), BorderLayout.WEST);
      entryRow.add(this.entryField, BorderLayout.CENTER);

      top.add(farRow, BorderLayout.NORTH);
      top.add(entryRow, BorderLayout.SOUTH);

      // --- панель: список процессов ---
      this.list.setPrototypeCellValue(new VmRow("00000", "x".repeat(64), false));
      JScrollPane listScrollPane = new JScrollPane(this.list);
      listScrollPane.setPreferredSize(new Dimension(760, 190));

      JPanel mid = new JPanel(new BorderLayout(6, 6));
      mid.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
      mid.add(listScrollPane, BorderLayout.CENTER);

      JPanel midButtons = new JPanel();
      JButton refresh = new JButton("Обновить");
      refresh.addActionListener(e -> this.refreshProcesses());
      JButton inject = new JButton("Инжект");
      inject.addActionListener(e -> this.injectSelected());
      midButtons.add(refresh);
      midButtons.add(inject);
      midButtons.add(this.autoRefresh);
      mid.add(midButtons, BorderLayout.SOUTH);

      // --- консоль ---
      this.console.setEditable(false);
      this.console.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
      JScrollPane consoleScroll = new JScrollPane(this.console);

      JPanel bottom = new JPanel(new BorderLayout(6, 6));
      bottom.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
      bottom.add(consoleScroll, BorderLayout.CENTER);
      bottom.add(this.status, BorderLayout.SOUTH);

      this.add(top, BorderLayout.NORTH);
      this.add(mid, BorderLayout.CENTER);
      this.add(bottom, BorderLayout.SOUTH);
      this.setSize(800, 540);
      this.setLocationRelativeTo(null);

      // авто-обновление списка процессов
      this.refreshTimer = new Timer(2000, e -> {
         if (this.autoRefresh.isSelected()) {
            this.refreshProcesses();
         }
      });
      this.refreshTimer.start();

      this.log("MCJL запущен, путь jar: " + selfJarPath());
   }

   /** GTK LookAndFeel на некоторых системах рендерит белые окна — Nimbus надёжнее */
   private static void setLook() {
      String[] candidates = {"javax.swing.plaf.nimbus.NimbusLookAndFeel", UIManager.getCrossPlatformLookAndFeelClassName()};
      for (String laf : candidates) {
         try {
            UIManager.setLookAndFeel(laf);
            return;
         } catch (Exception ignored) {
         }
      }
   }

   private void pickJar() {
      JFileChooser chooser = new JFileChooser();
      chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JAR", "jar"));
      if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
         this.jarField.setText(chooser.getSelectedFile().getAbsolutePath());
      }
   }

   /** Сбор МС-процессов: descriptor DisplayName + ProcessHandle.commandLine(), метка mc — эвристика */
   private void refreshProcesses() {
      SwingWorker<List<VmRow>, Void> worker = new SwingWorker<>() {
         @Override
         protected List<VmRow> doInBackground() {
            List<VmRow> out = new ArrayList<>();
            for (VirtualMachineDescriptor d : VirtualMachine.list()) {
               long pid = parseSafePid(d.id());
               String cmd = pid <= 0 ? "" : (ProcessHandle.of(pid).map(p -> p.info().commandLine().orElse("")).orElse(""));
               boolean mc = isMc(d.displayName(), cmd);
               String cmdText = cmd.isEmpty() ? String.valueOf(d.displayName()) : cmd;
               out.add(new VmRow(d.id(), cmdText, mc));
            }

            out.sort((a, b) -> Boolean.compare(b.mc, a.mc));
            return out;
         }

         @Override
         protected void done() {
            try {
               List<VmRow> rows = this.get();
               int prevIndex = MCJL.this.list.getSelectedIndex();
               VmRow prev = prevIndex >= 0 ? MCJL.this.processes.get(prevIndex) : null;
               MCJL.this.processes.clear();
               rows.forEach(MCJL.this.processes::addElement);
               // выделение сохраняем, mc-строки при отсутствии выборки — выбираем первую сами
               if (prev != null) {
                  for (int i = 0; i < MCJL.this.processes.size(); i++) {
                     if (MCJL.this.processes.get(i).pid().equals(prev.pid())) {
                        MCJL.this.list.setSelectedIndex(i);
                        break;
                     }
                  }
               } else if (MCJL.this.processes.size() > 0 && MCJL.this.processes.get(0).mc()) {
                  MCJL.this.list.setSelectedIndex(0);
               }

               MCJL.this.status.setText("JVM найдено: " + MCJL.this.processes.size() + ", MC: " + rows.stream().filter(r -> r.mc).count());
            } catch (Exception e) {
               MCJL.this.log("скан упал: " + e);
            }
         }
      };
      worker.execute();
   }

   private static boolean isMc(String displayName, String cmd) {
      String all = (displayName == null ? "" : displayName) + " " + cmd;
      String lower = all.toLowerCase();
      return lower.contains("minecraft") || lower.contains("net.minecraft") || lower.contains("fabric")
         || lower.contains("quilt") || lower.contains("forge") || lower.contains("neoforge") || lower.contains("mc.jar");
   }

   private static long parseSafePid(String id) {
      try {
         return Long.parseLong(id);
      } catch (NumberFormatException e) {
         return -1L;
      }
   }

   /** Инжект выбранного процесса: агентный jar напрямую, обычный — через шим-агент MCJL.jar */
   private void injectSelected() {
      VmRow selected = this.list.getSelectedValue();
      if (selected == null) {
         this.log("выбери процесс в списке");
         return;
      }

      String jarPath = this.jarField.getText().trim();
      if (jarPath.isEmpty()) {
         this.log("не указан jar для инжекта");
         return;
      }

      String entryClass = this.entryField.getText().trim();
      String shell = selfJarPath();

      SwingWorker<Void, Void> worker = new SwingWorker<>() {
         @Override
         protected Void doInBackground() {
            try {
               // если jar — сам агент, грузим его как агент; иначе — шим: MCJL.jar как агент,
               // который подсовывает jar в classpath через appendToSystemClassLoaderSearch и зовёт entry
               String agent;
               String agentArgs = "";
               if (hasAgentClass(jarPath)) {
                  agent = jarPath;
                  MCJL.this.log("PID " + selected.pid() + ": jar сам агент, loadAgent напрямую");
               } else {
                  if (shell == null) {
                     MCJL.this.log("PID " + selected.pid() + ": не вижу свой jar (запущен не через java -jar) — шим-агент недоступен");
                     return null;
                  }

                  agent = shell;
                  agentArgs = "-target=" + jarPath;
                  if (!entryClass.isEmpty()) {
                     agentArgs += ";-entry=" + entryClass;
                  }

                  MCJL.this.log("PID " + selected.pid() + ": jar не агент, инжект через шим " + shell);
               }

               VirtualMachine vm = VirtualMachine.attach(selected.pid());
               try {
                  vm.loadAgent(agent, agentArgs);
                  // проверка: агент выставляет свойство через System.setProperty
                  Properties props = vm.getSystemProperties();
                  String marker = props.getProperty("MCJL.loaded");
                  MCJL.this.log("PID " + selected.pid() + ": loadAgent ok, маркер MCJL.loaded=" + marker);
               } finally {
                  vm.detach();
               }
            } catch (Throwable e) {
               MCJL.this.log("PID " + selected.pid() + ": ошибка — " + e);
            }

            return null;
         }
      };
      worker.execute();
   }

   private static boolean hasAgentClass(String jarPath) {
      try (JarFile jar = new JarFile(jarPath)) {
         Manifest manifest = jar.getManifest();
         return manifest != null && manifest.getMainAttributes().getValue("Agent-Class") != null;
      } catch (IOException e) {
         return false;
      }
   }

   private static String selfJarPath() {
      try {
         return new File(MCJL.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getAbsolutePath();
      } catch (Exception e) {
         return null;
      }
   }

   private void log(String line) {
      SwingUtilities.invokeLater(() -> {this.console.append("[" + new java.util.Date() + "] " + line + "\n");});
   }

   public static void main(String[] args) {
      setLook();
      SwingUtilities.invokeLater(() -> {
         try {
            new MCJL().setVisible(true);
         } catch (Throwable t) {
            System.out.println("GUI не собрался: " + t);
            t.printStackTrace();
         }
      });
   }
}
