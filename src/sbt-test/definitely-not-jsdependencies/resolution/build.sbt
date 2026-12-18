ThisBuild / scalaVersion := "3.7.3"

val checkResolution = taskKey[Unit]("Checks which files were resolved and in which order")
val checkPackages = taskKey[Unit]("Packages the dependencies, then the minified ones, and checks both outputs")

def packageBoth(project: Project): Project = project.settings(
  checkPackages := Def.uncached {
    Def.sequential(Compile / packageJSDependencies, Compile / packageMinifiedJSDependencies).value
    val converter = fileConverter.value
    val dependencies = (Compile / resolvedJSDependencies).value
    def content(paths: Seq[java.nio.file.Path]) = paths.map(path => IO.read(path.toFile) + "\n;\n").mkString
    def output(path: xsbti.VirtualFileRef) = IO.read(converter.toPath(path).toFile)

    assert(output((Compile / packageJSDependencies / artifactPath).value) == content(dependencies.map(_.lib)))
    assert(
      output((Compile / packageMinifiedJSDependencies / artifactPath).value) ==
        content(dependencies.map(dependency => dependency.minifiedLib.getOrElse(dependency.lib)))
    )
  }
)

lazy val jsDependenciesTestDependee = project
  .enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)
  .settings(jsDependencies += "org.webjars" % "jquery" % "1.10.2" / "jquery.js")

lazy val jsDependenciesTest = packageBoth(project)
  .enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)
  .dependsOn(jsDependenciesTestDependee)
  .settings(
    jsDependencies ++= Seq(
      "org.webjars" % "historyjs" % "1.8.0" / "uncompressed/history.js",
      ProvidedJS / "some-jquery-plugin.js" dependsOn "1.10.2/jquery.js",
      ProvidedJS / "js/foo.js" dependsOn "uncompressed/history.js",
      "org.webjars" % "historyjs" % "1.8.0" / "compressed/history.js" dependsOn "foo.js",
      "org.webjars" % "mustachejs" % "0.8.2" / "mustache.js" commonJSName "Mustache",
      "org.webjars" % "mustachejs" % "0.8.2" / "0.8.2/mustache.js" commonJSName "Mustache",
      ProvidedJS / "js/customJQuery/jquery.js" dependsOn "1.10.2/jquery.js",
      "org.webjars" % "immutable" % "3.4.0" / "immutable.js" minified "immutable.min.js",
    ),
    jsManifestFilter := ManifestFilters.reinterpretResourceNames("jsDependenciesTestDependee")(
      "jquery.js" -> "1.10.2/jquery.js"
    ),
    checkResolution := Def.uncached {
      val resolved = (Compile / resolvedJSDependencies).value.map(_.info)

      assert(
        resolved.map(_.relPath.value) == Seq(
          "META-INF/resources/webjars/historyjs/1.8.0/scripts/uncompressed/history.js",
          "META-INF/resources/webjars/jquery/1.10.2/jquery.js",
          "js/some-jquery-plugin.js",
          "js/foo.js",
          "META-INF/resources/webjars/historyjs/1.8.0/scripts/compressed/history.js",
          "META-INF/resources/webjars/mustachejs/0.8.2/mustache.js",
          "js/customJQuery/jquery.js",
          "META-INF/resources/webjars/immutable/3.4.0/immutable.js",
        ),
        s"Unexpected loading order: ${resolved.map(_.relPath.value)}",
      )
      assert(
        resolved.flatMap(_.relPathMinified).map(_.value) ==
          Seq("META-INF/resources/webjars/immutable/3.4.0/immutable.min.js")
      )
      assert(resolved.flatMap(_.commonJSName).map(_.value) == Seq("Mustache"))
      assert(
        resolved.find(_.relPath.value.endsWith("jquery/1.10.2/jquery.js")).map(_.origins.map(_.toString)) ==
          Some(List("jsDependenciesTestDependee:compile"))
      )
    },
  )

lazy val jsNoDependenciesTest = packageBoth(project).enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)

lazy val jsAmbiguousTest = project
  .enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)
  .dependsOn(jsDependenciesTestDependee)
  .settings(jsDependencies += ProvidedJS / "js/jquery.js")
