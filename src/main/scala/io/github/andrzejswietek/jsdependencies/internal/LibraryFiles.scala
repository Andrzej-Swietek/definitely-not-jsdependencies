package io.github.andrzejswietek.jsdependencies.internal

import io.github.andrzejswietek.jsdependencies.core.{LibraryLocation, NativeLibrary}

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, StandardCopyOption}
import java.util.zip.{CRC32, ZipEntry, ZipFile}
import java.util.Arrays
import scala.util.{Try, Using}

private[jsdependencies] object LibraryFiles:
  /**
   * Returns a file with the content of `library`. A file from a jar is copied into `directory` first, unless an
   * identical copy is already there.
   */
  def materialize(library: NativeLibrary, directory: Path): Either[String, Path] = library.location match
    case LibraryLocation.InDirectory(file)     => Right(file)
    case LibraryLocation.InJar(jar, entryName) =>
      val target = directory.resolve(jarDirectoryName(jar)).resolve(entryName)
      Using(ZipFile(jar.toFile)) { zip =>
        Option(zip.getEntry(entryName))
          .toRight(s"$entryName is no longer in $jar")
          .map(entry => copyUnlessIdentical(zip, entry, target))
      }.toEither.left.map(error => s"Cannot extract $entryName from $jar: $error").flatten

  /** Joins the files in order, following each with a line holding a single `;`. */
  def concatenated(files: Seq[Path]): Array[Byte] = Array.concat(files.map(Files.readAllBytes(_) ++ separator)*)

  private val separator = "\n;\n".getBytes(UTF_8)

  /** Writes `content` to `file` unless the file already has it, so that unchanged outputs keep their timestamps. */
  def writeIfChanged(file: Path, content: Array[Byte]): Either[String, Path] =
    Try {
      if !(Files.isRegularFile(file) && Arrays.equals(Files.readAllBytes(file), content)) then
        Files.createDirectories(file.getParent)
        Files.write(file, content)
      file
    }.toEither.left.map(error => s"Cannot write $file: $error")

  private def copyUnlessIdentical(zip: ZipFile, entry: ZipEntry, target: Path): Path =
    if !(Files.isRegularFile(target) && crc32(Files.readAllBytes(target)) == entry.getCrc) then
      Files.createDirectories(target.getParent)
      val partial = Files.createTempFile(target.getParent, target.getFileName.toString, ".part")
      Using.resource(zip.getInputStream(entry))(Files.copy(_, partial, StandardCopyOption.REPLACE_EXISTING))
      Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    target

  private def crc32(content: Array[Byte]): Long =
    val checksum = CRC32()
    checksum.update(content)
    checksum.getValue

  private def jarDirectoryName(jar: Path): String =
    val absolute = jar.toAbsolutePath.normalize
    s"${absolute.getFileName.toString.stripSuffix(".jar")}-${Integer.toHexString(absolute.toString.hashCode)}"
