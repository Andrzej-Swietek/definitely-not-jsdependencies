val minimumSbtVersion = "2.0.0"
val minimumSbtScalaVersion = "3.8.4"
val minimumScalaJSVersion = "1.22.0"

inThisBuild(
  Seq(
    organization := "io.github.andrzej-swietek",
    version := "0.1.0-SNAPSHOT",
    scalaVersion := minimumSbtScalaVersion,
    homepage := Some(uri("https://github.com/Andrzej-Swietek/definitely-not-jsdependencies")),
    scmInfo := Some(
      ScmInfo(
        uri("https://github.com/Andrzej-Swietek/definitely-not-jsdependencies"),
        "scm:git:https://github.com/Andrzej-Swietek/definitely-not-jsdependencies.git",
      )
    ),
    licenses := Seq(
      "BSD-3-Clause" -> uri("https://github.com/Andrzej-Swietek/definitely-not-jsdependencies/blob/main/LICENSE")
    ),
    developers := List(
      Developer("Andrzej-Swietek", "Andrzej Świętek", "mr.andi321@gmail.com", uri("https://github.com/Andrzej-Swietek"))
    ),
    versionScheme := Some("early-semver"),
    publishTo := localStaging.value,
    pomIncludeRepository := (_ => false),
    usePgpKeyHex("AB4F0FED2DBA948A"),
  )
)

lazy val root = (project in file("."))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "definitely-not-jsdependencies",
    description := "jsDependencies for Scala.js projects on sbt 2: JavaScript libraries from webjars, loaded in order",
    pluginCrossBuild / sbtVersion := minimumSbtVersion,
    addSbtPlugin("org.scala-js" % "sbt-scalajs" % minimumScalaJSVersion),
    libraryDependencies += "org.scalatest" %% "scalatest" % "3.2.20" % Test,
    scalacOptions ++= Seq(
      "-encoding",
      "utf-8",
      "-deprecation",
      "-feature",
      "-unchecked",
      "-Wunused:all",
      "-Werror",
    ),
    scriptedLaunchOpts ++= Seq("-Xmx1024M", s"-Dplugin.version=${version.value}"),
    scriptedBufferLog := false,
  )
