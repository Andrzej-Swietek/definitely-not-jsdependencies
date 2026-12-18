package io.github.andrzejswietek.jsdependencies.core

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.TryValues

class JSDependencyManifestSpec extends AnyWordSpec with Matchers with TryValues:
  private val complete = JSDependencyManifest(
    Origin("app", "compile"),
    List(
      JSDependency(
        resourceName = ResourceName("mustache.js"),
        dependencies = List(ResourceName("jquery.js"), ResourceName("1.8.0/history.js")),
        commonJSName = Some(CommonJSName("Mustache")),
        minifiedResourceName = Some(ResourceName("mustache.min.js")),
      ),
      JSDependency(ResourceName("jquery.js")),
    ),
  )

  "JSDependencyManifest" should {
    "write its fields in a fixed order and leave out empty ones" in {
      complete.toJson shouldBe
        """{"origin":{"moduleName":"app","configuration":"compile"},"libDeps":[""" +
        """{"resourceName":"mustache.js","dependencies":["jquery.js","1.8.0/history.js"],""" +
        """"commonJSName":"Mustache","minifiedResourceName":"mustache.min.js"},{"resourceName":"jquery.js"}]}"""
      JSDependencyManifest(Origin("facade", "test"), Nil).toJson shouldBe
        """{"origin":{"moduleName":"facade","configuration":"test"}}"""
    }

    "read back what it writes" in {
      JSDependencyManifest.fromJson(complete.toJson).success.value shouldBe complete
    }

    "read the manifests that sbt-jsdependencies 1.0 publishes" in {
      val published =
        """{"origin":{"configuration":"compile","moduleName":"facade-js"},"libDeps":[""" +
          """{"minifiedResourceName":"2.31.0\/min\/moment.min.js","resourceName":"2.31.0\/moment.js"}]}"""

      JSDependencyManifest.fromJson(published).success.value shouldBe JSDependencyManifest(
        Origin("facade-js", "compile"),
        List(
          JSDependency(
            ResourceName("2.31.0/moment.js"),
            minifiedResourceName = Some(ResourceName("2.31.0/min/moment.min.js")),
          )
        ),
      )
      JSDependencyManifest.fromJson(
        """{"origin":{"configuration":"compile","moduleName":"i18n-js"}}"""
      ).success.value shouldBe
        JSDependencyManifest(Origin("i18n-js", "compile"), Nil)
    }

    "reject a commonJSName that is not a JavaScript identifier" in {
      val json = """{"origin":{"moduleName":"app","configuration":"compile"},""" +
        """"libDeps":[{"resourceName":"a.js","commonJSName":"not-an-identifier"}]}"""

      JSDependencyManifest.fromJson(json).failure.exception.getMessage should include("not-an-identifier")
    }

    "reject malformed JSON" in {
      JSDependencyManifest.fromJson("""{"origin":""").isFailure shouldBe true
    }
  }

  "CommonJSName" should {
    "accept JavaScript identifiers" in {
      Seq("Mustache", "$", "_private", "jQuery2", "żółw").map(CommonJSName.from(_).map(_.value)) shouldBe
        Seq("Mustache", "$", "_private", "jQuery2", "żółw").map(Right(_))
    }

    "reject empty names, names that are not identifiers and reserved words" in {
      Seq("", "2fast", "with-dash", "class", "null").map(CommonJSName.from(_).isLeft) shouldBe Seq.fill(5)(true)
      an[IllegalArgumentException] should be thrownBy CommonJSName("with-dash")
    }
  }
