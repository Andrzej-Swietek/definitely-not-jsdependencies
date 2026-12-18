package io.github.andrzejswietek.jsdependencies.internal

import io.github.andrzejswietek.jsdependencies.core.{LibraryLocation, NativeLibrary, RelativePath}
import io.github.andrzejswietek.jsdependencies.internal.TemporaryFiles.*
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.EitherValues

import java.nio.file.attribute.FileTime
import java.nio.file.Files

class LibraryFilesSpec extends AnyWordSpec with Matchers with EitherValues:
  private val entry = "META-INF/resources/webjars/lib/1.0/lib.js"
  private val longAgo = FileTime.fromMillis(0)

  "LibraryFiles.materialize" should {
    "use a file from a directory in place" in withDirectory { root =>
      val library = file(root.resolve("classes/js/foo.js"), "foo")

      LibraryFiles.materialize(
        NativeLibrary(RelativePath("js/foo.js"), LibraryLocation.InDirectory(library)),
        root.resolve("extracted"),
      ) shouldBe Right(library)
    }

    "copy a jar entry once and again only after it changes" in withDirectory { root =>
      val webjar = jar(root.resolve("lib.jar"), entry -> "version 1")
      val library = NativeLibrary(RelativePath(entry), LibraryLocation.InJar(webjar, entry))
      val extracted = LibraryFiles.materialize(library, root.resolve("extracted")).value
      Files.setLastModifiedTime(extracted, longAgo)

      LibraryFiles.materialize(library, root.resolve("extracted")) shouldBe Right(extracted)
      Files.getLastModifiedTime(extracted) shouldBe longAgo

      jar(webjar, entry -> "version 2")
      LibraryFiles.materialize(library, root.resolve("extracted")) shouldBe Right(extracted)
      Files.readString(extracted) shouldBe "version 2"
    }

    "report an entry that disappeared from its jar" in withDirectory { root =>
      val webjar = jar(root.resolve("lib.jar"), "other.js" -> "")

      LibraryFiles
        .materialize(NativeLibrary(RelativePath(entry), LibraryLocation.InJar(webjar, entry)), root)
        .left
        .value should include(s"$entry is no longer in $webjar")
    }
  }

  "LibraryFiles" should {
    "end every concatenated file with a newline" in withDirectory { root =>
      val files = Seq(file(root.resolve("a.js"), "a"), file(root.resolve("b.js"), "b\n"))

      String(LibraryFiles.concatenated(files)) shouldBe "a\nb\n\n"
    }

    "leave a file with the same content untouched" in withDirectory { root =>
      val output = file(root.resolve("out/app-jsdeps.js"), "same")
      Files.setLastModifiedTime(output, longAgo)

      LibraryFiles.writeIfChanged(output, "same".getBytes) shouldBe Right(output)
      Files.getLastModifiedTime(output) shouldBe longAgo

      LibraryFiles.writeIfChanged(output, "changed".getBytes) shouldBe Right(output)
      Files.readString(output) shouldBe "changed"
    }
  }
