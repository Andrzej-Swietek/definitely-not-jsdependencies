ThisBuild / scalaVersion := "3.7.3"

lazy val jsDependenciesRunTest = (project in file("."))
  .enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)
  .settings(
    scalaJSUseMainModuleInitializer := true,
    jsDependencies += "org.webjars" % "mustachejs" % "0.8.2" / "mustache.js" commonJSName "Mustache",
  )
