package io.github.andrzejswietek.jsdependencies.core

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

class DependencyResolverSpec extends AnyWordSpec with Matchers:
  private val jquery = RelativePath("META-INF/resources/webjars/jquery/1.10.2/jquery.js")
  private val plugin = RelativePath("js/jquery-plugin.js")
  private val history = RelativePath("META-INF/resources/webjars/historyjs/1.8.0/scripts/uncompressed/history.js")
  private val compressedHistory =
    RelativePath("META-INF/resources/webjars/historyjs/1.8.0/scripts/compressed/history.js")
  private val mustache = RelativePath("META-INF/resources/webjars/mustachejs/0.8.2/mustache.js")
  private val immutable = RelativePath("META-INF/resources/webjars/immutable/3.4.0/immutable.js")
  private val immutableMin = RelativePath("META-INF/resources/webjars/immutable/3.4.0/immutable.min.js")
  private val classpath = Seq(jquery, plugin, history, compressedHistory, mustache, immutable, immutableMin)

  private def manifest(module: String, dependencies: JSDependency*) =
    JSDependencyManifest(Origin(module, "compile"), dependencies.toList)

  private def library(name: String, dependsOn: String*) =
    JSDependency(ResourceName(name), dependsOn.map(ResourceName(_)).toList)

  private def resolve(manifests: JSDependencyManifest*) =
    DependencyResolver.resolve(manifests, classpath, identity)

  private def order(manifests: JSDependencyManifest*) = resolve(manifests*).map(_.map(_.relPath))

  "DependencyResolver" should {
    "keep the declared order and load the dependencies of a file right before it" in {
      order(
        manifest(
          "app",
          library("uncompressed/history.js"),
          library("jquery-plugin.js", "jquery.js"),
          library("mustache.js"),
        ),
        manifest("facade", library("jquery.js")),
      ) shouldBe Right(List(history, jquery, plugin, mustache))
    }

    "keep a file without declared dependencies after the files declared before it" in {
      order(manifest(
        "app",
        library("jquery.js", "mustache.js"),
        library("immutable.js"),
        library("mustache.js"),
      )) shouldBe
        Right(List(mustache, jquery, immutable))
    }

    "match resource names against whole path segments from the end" in {
      order(manifest("app", library("1.10.2/jquery.js"), library("uncompressed/history.js"))) shouldBe
        Right(List(jquery, history))
      resolve(manifest("app", library("query.js"))) shouldBe Left(
        ResolutionError.UnresolvedNames(List(UnresolvedName(
          ResourceName("query.js"),
          Nil,
          List(Origin("app", "compile")),
        )))
      )
    }

    "report every missing and ambiguous name with the manifests that use it" in {
      val error = resolve(
        manifest("app", library("history.js"), library("missing.js")),
        manifest("other", library("history.js")),
      ).left.map(_.message)

      error shouldBe Left(
        """Some references to JS libraries could not be resolved:
          |- Ambiguous reference to a JS library: history.js
          |  Possible paths found on the classpath:
          |  - META-INF/resources/webjars/historyjs/1.8.0/scripts/uncompressed/history.js
          |  - META-INF/resources/webjars/historyjs/1.8.0/scripts/compressed/history.js
          |  originating from: app:compile, other:compile
          |- Missing JS library: missing.js
          |  originating from: app:compile
          |""".stripMargin
      )
    }

    "merge the entries of different manifests that refer to the same file" in {
      val resolved = resolve(
        manifest("app", library("jquery-plugin.js", "jquery.js"), library("jquery.js")),
        manifest("facade", library("1.10.2/jquery.js").copy(minifiedResourceName = Some(ResourceName("jquery.js")))),
      ).map(_.find(_.relPath == jquery))

      resolved shouldBe Right(
        Some(
          ResolutionInfo(
            relPath = jquery,
            dependencies = Set.empty,
            origins = List(Origin("app", "compile"), Origin("facade", "compile")),
            commonJSName = None,
            relPathMinified = Some(jquery),
          )
        )
      )
    }

    "keep the minified variant of a file" in {
      resolve(manifest(
        "app",
        library("immutable.js").copy(minifiedResourceName = Some(ResourceName("immutable.min.js"))),
      ))
        .map(_.map(_.relPathMinified)) shouldBe Right(List(Some(immutableMin)))
    }

    "reject files that depend on each other" in {
      resolve(manifest("app", library("jquery.js", "jquery-plugin.js"), library("jquery-plugin.js", "jquery.js")))
        .left
        .map(_.message) shouldBe Left(
        """There is a loop in the following JS dependencies:
          |  META-INF/resources/webjars/jquery/1.10.2/jquery.js from: app:compile which depends on
          |    - js/jquery-plugin.js from: app:compile
          |  js/jquery-plugin.js from: app:compile which depends on
          |    - META-INF/resources/webjars/jquery/1.10.2/jquery.js from: app:compile
          |""".stripMargin
      )
    }

    "reject a dependency on a file that no manifest includes" in {
      resolve(manifest("app", library("jquery-plugin.js", "jquery.js"))).left.map(_.message) shouldBe Left(
        "The JS dependency js/jquery-plugin.js declared from app:compile " +
          "has an unmet transitive dependency META-INF/resources/webjars/jquery/1.10.2/jquery.js\n"
      )
    }

    "reject one commonJSName for two files and two commonJSNames for one file" in {
      def named(name: String, commonJSName: String) =
        library(name).copy(commonJSName = Some(CommonJSName(commonJSName)))

      resolve(manifest("app", named("jquery.js", "$"), named("mustache.js", "$"))) should matchPattern {
        case Left(ResolutionError.ConflictingCommonJSNames(List(_, _))) =>
      }
      resolve(manifest("app", named("mustache.js", "Mustache")), manifest("lib", named("mustache.js", "M"))) should
        matchPattern { case Left(ResolutionError.ConflictingCommonJSNames(List(_, _))) => }
      resolve(
        manifest("app", named("mustache.js", "Mustache")),
        manifest("lib", named("0.8.2/mustache.js", "Mustache")),
      )
        .map(_.map(_.commonJSName)) shouldBe Right(List(Some(CommonJSName("Mustache"))))
    }

    "reject two minified variants of one file" in {
      resolve(
        manifest("app", library("immutable.js").copy(minifiedResourceName = Some(ResourceName("immutable.min.js")))),
        manifest("lib", library("immutable.js").copy(minifiedResourceName = Some(ResourceName("jquery.js")))),
      ) should matchPattern { case Left(ResolutionError.ConflictingMinifiedFiles(List(_, _))) => }
    }

    "apply the dependency filter before ordering" in {
      DependencyResolver
        .resolve(
          Seq(manifest("app", library("jquery.js"), library("mustache.js"))),
          classpath,
          _.filterNot(_.relPath == mustache),
        )
        .map(_.map(_.relPath)) shouldBe Right(List(jquery))
    }
  }
