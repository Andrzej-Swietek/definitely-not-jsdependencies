ThisBuild / scalaVersion := "3.7.3"

lazy val root = (project in file("."))
  .enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)
  .settings(
    jsDependencies += ProvidedJS / "js/a.js",
    Compile / packageJSDependencies / artifactPath :=
      fileConverter.value.toVirtualFile((baseDirectory.value / "out" / "deps.js").toPath),
  )
