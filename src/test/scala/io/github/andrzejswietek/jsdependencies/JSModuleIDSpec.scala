package io.github.andrzejswietek.jsdependencies

import io.github.andrzejswietek.jsdependencies.core.{CommonJSName, JSDependency, ResourceName}
import io.github.andrzejswietek.jsdependencies.JSDependenciesPlugin.autoImport.*
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import sbt.{given, *}

class JSModuleIDSpec extends AnyWordSpec with Matchers:
  private val jquery = "org.webjars" % "jquery" % "1.10.2"

  "The jsDependencies syntax" should {
    "declare a file from a jar with its dependencies, commonJSName and minified variant" in {
      val declared = jquery / "jquery.js" dependsOn ("a.js", "b.js") commonJSName "jQuery" minified "jquery.min.js"

      declared shouldBe JSModuleID.InJar(
        jquery,
        JSDependency(
          ResourceName("jquery.js"),
          List(ResourceName("a.js"), ResourceName("b.js")),
          Some(CommonJSName("jQuery")),
          Some(ResourceName("jquery.min.js")),
        ),
      )
    }

    "declare a file the project provides" in {
      ProvidedJS / "js/foo.js" shouldBe JSModuleID.Provided(JSDependency(ResourceName("js/foo.js")), None)
    }

    "scope a file to one configuration, once" in {
      (jquery / "jquery.js" % Test).configurations shouldBe Some("test")
      (ProvidedJS / "js/foo.js" % "test").configurations shouldBe Some("test")
      an[IllegalArgumentException] should be thrownBy (ProvidedJS / "js/foo.js" % Test % Compile)
    }

    "reject a commonJSName that is not a JavaScript identifier" in {
      an[IllegalArgumentException] should be thrownBy (ProvidedJS / "js/foo.js" commonJSName "not-an-identifier")
    }
  }
