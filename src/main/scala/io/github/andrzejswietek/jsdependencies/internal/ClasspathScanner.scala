package io.github.andrzejswietek.jsdependencies.internal

import io.github.andrzejswietek.jsdependencies.core.{JSDependencyManifest, LibraryLocation, NativeLibrary, RelativePath}

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}
import java.util.zip.ZipFile
import scala.jdk.CollectionConverters.*
import scala.util.{Failure, Success, Try, Using}

/** The `.js` files and the `JS_DEPENDENCIES` manifests of a classpath, in classpath order. */
private[jsdependencies] final case class ClasspathContents(
    libraries: Seq[NativeLibrary],
    manifests: Seq[JSDependencyManifest],
):
  def ++(other: ClasspathContents): ClasspathContents =
    ClasspathContents(libraries ++ other.libraries, manifests ++ other.manifests)

private[jsdependencies] object ClasspathScanner:
  /** Lists the `.js` files and reads the root `JS_DEPENDENCIES` manifest of every jar and directory that exists. */
  def scan(classpath: Seq[Path]): Either[String, ClasspathContents] =
    val (problems, contents) = classpath
      .filter(Files.exists(_))
      .map(entry => scanEntry(entry).toEither.left.map(error => s"Cannot read JS files from $entry: $error"))
      .partitionMap(identity)
    Either.cond(problems.isEmpty, contents.foldLeft(ClasspathContents(Nil, Nil))(_ ++ _), problems.mkString("\n"))

  private def scanEntry(entry: Path): Try[ClasspathContents] = entry match
    case directory if Files.isDirectory(directory)        => scanDirectory(directory)
    case jar if jar.getFileName.toString.endsWith(".jar") => scanJar(jar)
    case _ => Failure(IllegalArgumentException("it is neither a directory nor a jar"))

  private def scanJar(jar: Path): Try[ClasspathContents] =
    Using(ZipFile(jar.toFile)) { zip =>
      val libraries = zip.entries.asScala
        .map(_.getName)
        .filter(isJavaScript)
        .map(name => NativeLibrary(RelativePath(name), LibraryLocation.InJar(jar, name)))
        .toList
      val manifestJson = Option(zip.getEntry(JSDependencyManifest.FileName))
        .map(entry => Using.resource(zip.getInputStream(entry))(stream => String(stream.readAllBytes, UTF_8)))
      libraries -> manifestJson
    }.flatMap((libraries, manifestJson) => withManifest(libraries, manifestJson))

  private def scanDirectory(directory: Path): Try[ClasspathContents] =
    Using(Files.walk(directory)) { paths =>
      val libraries = paths.iterator.asScala
        .filter(path => isJavaScript(path.getFileName.toString) && Files.isRegularFile(path))
        .map(file =>
          NativeLibrary(
            RelativePath(directory.relativize(file).iterator.asScala.mkString("/")),
            LibraryLocation.InDirectory(file),
          )
        )
        .toList
      val manifestFile = directory.resolve(JSDependencyManifest.FileName)
      libraries -> Option.when(Files.isRegularFile(manifestFile))(Files.readString(manifestFile))
    }.flatMap((libraries, manifestJson) => withManifest(libraries, manifestJson))

  private def withManifest(libraries: Seq[NativeLibrary], manifestJson: Option[String]): Try[ClasspathContents] =
    manifestJson match
      case Some(json) =>
        JSDependencyManifest.fromJson(json).map(manifest => ClasspathContents(libraries, List(manifest)))
      case None => Success(ClasspathContents(libraries, Nil))

  private def isJavaScript(name: String): Boolean = name.endsWith(".js")
