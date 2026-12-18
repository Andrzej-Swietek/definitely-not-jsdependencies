package io.github.andrzejswietek.jsdependencies.internal

import io.github.andrzejswietek.jsdependencies.core.*
import io.github.andrzejswietek.jsdependencies.internal.TemporaryFiles.*
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.EitherValues

class ClasspathScannerSpec extends AnyWordSpec with Matchers with EitherValues:
  private val webjarManifest =
    """{"origin":{"moduleName":"facade","configuration":"compile"},"libDeps":[{"resourceName":"lib.js"}]}"""
  private val classesManifest = """{"origin":{"moduleName":"app","configuration":"compile"}}"""

  "ClasspathScanner" should {
    "list the .js files and read the root manifests of jars and directories in classpath order" in withDirectory {
      root =>
        val webjar = jar(
          root.resolve("facade.jar"),
          "META-INF/resources/webjars/lib/1.0/lib.js" -> "lib",
          "META-INF/resources/webjars/lib/1.0/lib.json" -> "{}",
          "nested/JS_DEPENDENCIES" -> "not a manifest",
          "JS_DEPENDENCIES" -> webjarManifest,
        )
        val classes = root.resolve("classes")
        val foo = file(classes.resolve("js/foo.js"), "foo")
        file(classes.resolve("JS_DEPENDENCIES"), classesManifest)

        val contents = ClasspathScanner.scan(Seq(classes, root.resolve("missing.jar"), webjar)).value

        contents.libraries shouldBe Seq(
          NativeLibrary(RelativePath("js/foo.js"), LibraryLocation.InDirectory(foo)),
          NativeLibrary(
            RelativePath("META-INF/resources/webjars/lib/1.0/lib.js"),
            LibraryLocation.InJar(webjar, "META-INF/resources/webjars/lib/1.0/lib.js"),
          ),
        )
        contents.manifests.map(_.origin) shouldBe Seq(Origin("app", "compile"), Origin("facade", "compile"))
    }

    "report every classpath entry it cannot read" in withDirectory { root =>
      val broken = jar(root.resolve("broken.jar"), "JS_DEPENDENCIES" -> "{")
      val notes = file(root.resolve("notes.txt"), "")

      val error = ClasspathScanner.scan(Seq(broken, notes)).left.value

      error should include(s"Cannot read JS files from $broken")
      error should include(s"Cannot read JS files from $notes: java.lang.IllegalArgumentException")
    }
  }
