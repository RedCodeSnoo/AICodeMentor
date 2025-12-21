package fr.uge.aicodementor.service;

import javax.tools.*;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.URI;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gère uniquement la compilation en mémoire.
 */
public class JavaDynamicCompiler {
  private static final Logger logger = LoggerFactory.getLogger(JavaDynamicCompiler.class);

  public static Class<?> compile(String className, String sourceCode, long lineOffset) throws CompilationException {
    logger.info("Compilation en mémoire de : {}", className);
    Objects.requireNonNull(className);
    Objects.requireNonNull(sourceCode);

    var compiler = ToolProvider.getSystemJavaCompiler();
    var diagnostics = new DiagnosticCollector<JavaFileObject>();
    var fileManager = new InMemoryFileManager(compiler.getStandardFileManager(null, null, null));

    if (!executeCompilation(compiler, fileManager, diagnostics, className, sourceCode)) {
      throw new CompilationException(buildErrorMessage(diagnostics, lineOffset));
    }
    return loadCompiledClass(fileManager, className);
  }

  private static boolean executeCompilation(JavaCompiler compiler, JavaFileManager fm,
                                            DiagnosticCollector<JavaFileObject> diags,
                                            String name, String code) {
    var options = List.of("-classpath", System.getProperty("java.class.path"));
    var files = List.of(new InMemorySourceFile(name, code));
    logger.debug("Lancement du JavaCompilerTask pour {}", name);
    return compiler.getTask(null, fm, diags, options, null, files).call();
  }

  private static String buildErrorMessage(DiagnosticCollector<JavaFileObject> diagnostics, long lineOffset) {
    logger.warn("Échec de compilation pour la classe dynamique.");
    return diagnostics.getDiagnostics().stream()
      .map(d -> {
        var realLine = d.getLineNumber() - lineOffset;
        var lineStr = (realLine > 0) ? String.valueOf(realLine) : "System";
        return "Line " + lineStr + ": " + d.getMessage(Locale.ENGLISH);
      })
      .collect(Collectors.joining("\n"));
  }

  private static Class<?> loadCompiledClass(InMemoryFileManager fm, String className) throws CompilationException {
    try {
      logger.info("Classe {} chargée avec succès en mémoire.", className);
      return fm.getClassLoader(null).loadClass("fr.uge.aicodementor.dynamic." + className);
    } catch (ClassNotFoundException e) {
      logger.error("Erreur de chargement post-compilation : {}", e.getMessage());
      throw new CompilationException("Classe compilée introuvable: " + e.getMessage());
    }
  }

  public static class CompilationException extends Exception {
    public CompilationException(String msg) {
      super(Objects.requireNonNull(msg));
    }
  }

  private static class InMemorySourceFile extends SimpleJavaFileObject {
    final String code;

    InMemorySourceFile(String name, String code) {
      super(URI.create("string:///fr/uge/aicodementor/dynamic/" + name + Kind.SOURCE.extension), Kind.SOURCE);
      this.code = code;
    }

    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return code;
    }
  }

  private static class ByteArrayOutputStreamJavaFileObject extends SimpleJavaFileObject {
    private final ByteArrayOutputStream bos = new ByteArrayOutputStream();

    ByteArrayOutputStreamJavaFileObject(String name, Kind kind) {
      super(URI.create("string:///" + name.replace('.', '/') + kind.extension), kind);
    }

    @Override public OutputStream openOutputStream() { return bos; }

    public byte[] getBytes() { return bos.toByteArray(); }
  }

  private static class InMemoryFileManager extends ForwardingJavaFileManager<StandardJavaFileManager> {
    private final Map<String, ByteArrayOutputStreamJavaFileObject> outputFiles = new HashMap<>();

    private InMemoryFileManager(StandardJavaFileManager fileManager) {
      super(fileManager);
    }

    @Override
    public JavaFileObject getJavaFileForOutput(Location l, String n, JavaFileObject.Kind k, FileObject s) {
      var file = new ByteArrayOutputStreamJavaFileObject(n, k);
      outputFiles.put(n, file);
      return file;
    }

    @Override
    public ClassLoader getClassLoader(Location location) {
      return new ClassLoader() {
        @Override
        public Class<?> findClass(String name) throws ClassNotFoundException {
          var file = outputFiles.get(name);
          if (file != null) {
            var bytes = file.getBytes();
            return defineClass(name, bytes, 0, bytes.length);
          }
          return super.findClass(name);
        }
      };
    }
  }
}