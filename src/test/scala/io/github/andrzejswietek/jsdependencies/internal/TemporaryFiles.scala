package io.github.andrzejswietek.jsdependencies.internal

import sbt.io.IO

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}
import java.util.zip.{ZipEntry, ZipOutputStream}
import scala.util.Using

object TemporaryFiles:
  def withDirectory[A](test: Path => A): A = IO.withTemporaryDirectory(directory => test(directory.toPath))

  def jar(path: Path, entries: (String, String)*): Path =
    Using.resource(ZipOutputStream(Files.newOutputStream(path))) { zip =>
      entries.foreach { (name, content) =>
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.getBytes(UTF_8))
        zip.closeEntry()
      }
    }
    path

  def file(path: Path, content: String): Path =
    Files.createDirectories(path.getParent)
    Files.writeString(path, content)
