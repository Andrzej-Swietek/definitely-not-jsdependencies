import java.util.zip.ZipFile
import scala.util.Using

ThisBuild / scalaVersion := "3.7.3"

val checkJar = taskKey[Unit]("Checks the JS_DEPENDENCIES manifest packaged in the jar")
val checkResolution = taskKey[Unit]("Checks the files resolved in Compile and Test")

lazy val facade = project
  .enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)
  .settings(
    exportJars := true,
    jsDependencies ++= Seq(
      "org.webjars" % "jquery" % "1.10.2" / "jquery.js",
      ProvidedJS / "js/facade.js" dependsOn "jquery.js",
      ProvidedJS / "js/facade-test.js" % Test dependsOn "facade.js",
    ),
    checkJar := Def.uncached {
      val jar = fileConverter.value.toPath((Compile / packageBin).value).toFile
      val manifest = Using.resource(ZipFile(jar))(zip => IO.readStream(zip.getInputStream(zip.getEntry("JS_DEPENDENCIES"))))
      assert(
        manifest ==
          """{"origin":{"moduleName":"facade","configuration":"compile"},"libDeps":[{"resourceName":"jquery.js"},""" +
          """{"resourceName":"js/facade.js","dependencies":["jquery.js"]}]}""",
        manifest,
      )
    },
  )

lazy val app = project
  .enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)
  .dependsOn(facade % "compile->compile;test->test")
  .settings(
    exportJars := false,
    jsDependencies += ProvidedJS / "js/app.js" dependsOn "facade.js",
    checkResolution := Def.uncached {
      val compile = (Compile / resolvedJSDependencies).value.map(_.info.relPath.value)
      val test = (Test / resolvedJSDependencies).value.map(_.info.relPath.value)
      val jquery = "META-INF/resources/webjars/jquery/1.10.2/jquery.js"

      assert(compile == Seq(jquery, "js/facade.js", "js/app.js"), compile)
      assert(test == Seq(jquery, "js/facade.js", "js/app.js", "js/facade-test.js"), test)
      assert(fileConverter.value.toPath((Test / packageJSDependencies / artifactPath).value).toString.endsWith("app-test-jsdeps.js"))
    },
  )
