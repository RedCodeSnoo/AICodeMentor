package fr.uge.aicodementor.service;

import javax.tools.*;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.URI;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Gère uniquement la compilation en mémoire.
 * Cache toute la complexité des FileManagers et FileObjects.
 */
public class JavaDynamicCompiler {

  // Ajout du paramètre lineOffset pour corriger les erreurs de ligne
  public static Class<?> compile(String className, String sourceCode, long lineOffset) throws CompilationException {
    Objects.requireNonNull(className);
    Objects.requireNonNull(sourceCode);
    var compiler = ToolProvider.getSystemJavaCompiler();
    var diagnostics = new DiagnosticCollector<JavaFileObject>();

    // Options classpath
    var options = new ArrayList<String>();
    options.add("-classpath");
    options.add(System.getProperty("java.class.path"));

    var fileManager = new InMemoryFileManager(compiler.getStandardFileManager(null, null, null));
    var sourceFiles = Collections.singletonList(new InMemorySourceFile(className, sourceCode));

    var task = compiler.getTask(null, fileManager, diagnostics, options, null, sourceFiles);

    var success = task.call();

    if (!success) {
      var errorMsg = diagnostics.getDiagnostics().stream()
        .map(d -> {
          // Calcul de la vraie ligne pour l'étudiant
          var realLine = d.getLineNumber() - lineOffset;
          var lineStr = (realLine > 0) ? String.valueOf(realLine) : "System";
          return "Line " + lineStr + ": " + d.getMessage(Locale.ENGLISH);
        })
        .collect(Collectors.joining("\n"));
      throw new CompilationException(errorMsg);
    }

    try {
      return fileManager.getClassLoader(null).loadClass("fr.uge.aicodementor.dynamic." + className);
    } catch (ClassNotFoundException e) {
      throw new CompilationException("Classe compilée introuvable: " + e.getMessage());
    }
  }

  // --- EXCEPTIONS ---

  public static class CompilationException extends Exception {
    public CompilationException(String msg) {
      Objects.requireNonNull(msg);
      super(msg);
    }
  }

  // --- CLASSES INTERNES ---

  /**
   * Représente un "Fichier Source Virtuel".
   * Le compilateur s'attend à recevoir des fichiers, nous lui donnons cet objet
   * qui contient le code sous forme de String.
   */
  private static class InMemorySourceFile extends SimpleJavaFileObject {
    final String code;

    /**
     * @param name Le nom de la classe (ex: "Exercise_12345")
     * @param code Le contenu du code source
     */
    InMemorySourceFile(String name, String code) {
      // On crée une fausse URI (ex: string:///fr/uge/Exercise.java)
      // C'est nécessaire pour que le compilateur puisse identifier l'objet.
      super(URI.create("string:///fr/uge/aicodementor/dynamic/" + name + Kind.SOURCE.extension), Kind.SOURCE);
      this.code = code;
    }

    /**
     * C'est ici que le compilateur vient "lire" le fichier.
     * Au lieu de lire sur le disque, on lui renvoie directement la String.
     */
    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return code;
    }
  }

  /**
   * Représente un "Fichier Binaire Virtuel" (.class).
   * Sert à capturer le résultat de la compilation (le bytecode) en mémoire.
   */
  private static class ByteArrayOutputStreamJavaFileObject extends SimpleJavaFileObject {
    // Ce flux va servir de tampon pour stocker les octets générés par le compilateur
    private final ByteArrayOutputStream bos = new ByteArrayOutputStream();

    ByteArrayOutputStreamJavaFileObject(String name, Kind kind) {
      // On crée une fausse URI pour le fichier de sortie (ex: .../Exercise.class)
      super(URI.create("string:///" + name.replace('.', '/') + kind.extension), kind);
    }

    /**
     * Le compilateur appelle cette méthode pour obtenir un canal où écrire le bytecode.
     * On lui donne notre ByteArrayOutputStream.
     */
    @Override public OutputStream openOutputStream() { return bos; }
    public byte[] getBytes() {
      /**
       * Méthode utilitaire pour nous : permet de récupérer le résultat final
       * sous forme de tableau d'octets (byte[]) une fois la compilation finie.
       */
      return bos.toByteArray();
    }
  }

  /**
   * Un gestionnaire de fichiers personnalisé qui remplace le système de fichiers standard.
   * Il redirige les entrées/sorties vers la mémoire RAM.
   */
  private static class InMemoryFileManager extends ForwardingJavaFileManager<StandardJavaFileManager> {

    // C'est notre "Disque Dur Virtuel".
    // Map<NomDeLaClasse, FichierBinaireVirtuel>
    private final Map<String, ByteArrayOutputStreamJavaFileObject> outputFiles = new HashMap<>();

    private InMemoryFileManager(StandardJavaFileManager fileManager) {
      super(fileManager);
    }
    /**
     * INTERCEPTION DE L'ÉCRITURE :
     * Quand le compilateur veut créer un fichier .class, cette méthode est appelée.
     * Au lieu de créer un fichier sur le disque, on crée notre objet en mémoire et on le stocke dans la Map.
     */
    @Override
    public JavaFileObject getJavaFileForOutput(Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
      var file = new ByteArrayOutputStreamJavaFileObject(className, kind);
      outputFiles.put(className, file);
      return file;
    }

    /**
     * INTERCEPTION DU CHARGEMENT :
     * Une fois compilé, Java doit charger la classe pour l'exécuter.
     * Le ClassLoader par défaut cherche sur le disque. Le nôtre cherche dans la Map 'outputFiles'.
     */
    @Override
    public ClassLoader getClassLoader(Location location) {
      return new ClassLoader() {
        @Override
        public Class<?> findClass(String name) throws ClassNotFoundException {
          // On cherche si on a compilé cette classe nous-mêmes
          var file = outputFiles.get(name);
          if (file != null) {
            // On récupère les octets et on définit la classe dynamiquement
            var bytes = file.getBytes();
            return defineClass(name, bytes, 0, bytes.length);
          }

          // c'est peut-être une classe système (ex: java.lang.String), on laisse faire le parent.
          return super.findClass(name);
        }
      };
    }
  }


}