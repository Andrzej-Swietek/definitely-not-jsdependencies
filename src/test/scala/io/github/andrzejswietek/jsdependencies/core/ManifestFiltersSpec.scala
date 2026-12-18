package io.github.andrzejswietek.jsdependencies.core

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

class ManifestFiltersSpec extends AnyWordSpec with Matchers:
  private def manifest(module: String, resourceNames: String*) =
    JSDependencyManifest(Origin(module, "compile"), resourceNames.map(name => JSDependency(ResourceName(name))).toList)

  "ManifestFilters.reinterpretResourceNames" should {
    "rename resources only in the manifests of the given modules" in {
      val filter = ManifestFilters.reinterpretResourceNames("lib-b")("jquery.js" -> "2.1.3/jquery.js")

      filter(Seq(manifest("lib-a", "2.1.4/jquery.js", "jquery.js"), manifest("lib-b", "jquery.js", "foo.js"))) shouldBe
        Seq(manifest("lib-a", "2.1.4/jquery.js", "jquery.js"), manifest("lib-b", "2.1.3/jquery.js", "foo.js"))
    }

    "rename every resource name of an entry, including its dependencies and minified file" in {
      val filter = ManifestFilters.reinterpretResourceNames(origin => name => s"${origin.moduleName}/$name")
      val entry = JSDependency(
        ResourceName("a.js"),
        dependencies = List(ResourceName("b.js")),
        minifiedResourceName = Some(ResourceName("a.min.js")),
      )

      filter(Seq(JSDependencyManifest(Origin("lib", "compile"), List(entry)))) shouldBe Seq(
        JSDependencyManifest(
          Origin("lib", "compile"),
          List(
            JSDependency(
              ResourceName("lib/a.js"),
              dependencies = List(ResourceName("lib/b.js")),
              minifiedResourceName = Some(ResourceName("lib/a.min.js")),
            )
          ),
        )
      )
    }
  }
