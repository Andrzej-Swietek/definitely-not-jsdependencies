package io.github.andrzejswietek.jsdependencies

import io.github.andrzejswietek.jsdependencies.core.*
import io.github.andrzejswietek.jsdependencies.core.DependencyResolver.DependencyFilter
import io.github.andrzejswietek.jsdependencies.core.ManifestFilters.ManifestFilter
import io.github.andrzejswietek.jsdependencies.internal.{ClasspathContents, ClasspathScanner, LibraryFiles}
import io.github.andrzejswietek.jsdependencies.internal.Results.*
import org.scalajs.jsenv.{Input, JSUtils}
import org.scalajs.jsenv.nodejs.NodeJSEnv
import org.scalajs.sbtplugin.ScalaJSPlugin
import org.scalajs.sbtplugin.ScalaJSPlugin.autoImport.*
import sbt.{given, *}
import sbt.Keys.*
import xsbti.VirtualFileRef

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Path

object JSDependenciesPlugin extends AutoPlugin:
  override def requires: Plugins = ScalaJSPlugin

  object autoImport:
    val jsDependencies = settingKey[Seq[JSModuleID]]("JavaScript libraries this project depends on.")
      .withRank(KeyRanks.APlusSetting)
    val jsDependencyFilter = settingKey[DependencyFilter]("Rewrites the resolved JS dependencies before ordering them.")
      .withRank(KeyRanks.CSetting)
    val jsManifestFilter = settingKey[ManifestFilter]("Rewrites the JS_DEPENDENCIES manifests before resolution.")
      .withRank(KeyRanks.CSetting)
    val jsDependencyManifest = taskKey[File]("Writes the JS_DEPENDENCIES manifest of this configuration.")
      .withRank(KeyRanks.DTask)
    val jsDependencyManifests = taskKey[Seq[JSDependencyManifest]]("The JS_DEPENDENCIES manifests on the classpath.")
      .withRank(KeyRanks.DTask)
    val scalaJSNativeLibraries = taskKey[Seq[NativeLibrary]]("All the .js files on the classpath.")
      .withRank(KeyRanks.CTask)
    val resolvedJSDependencies = taskKey[Seq[ResolvedJSDependency]]("The JS dependencies in loading order.")
      .withRank(KeyRanks.DTask)
    val packageJSDependencies = taskKey[File]("Concatenates the JS dependencies into one file.")
      .withRank(KeyRanks.AMinusTask)
    val packageMinifiedJSDependencies =
      taskKey[File]("Concatenates the JS dependencies into one file, using their minified versions where declared.")
        .withRank(KeyRanks.AMinusTask)

    val ManifestFilters: core.ManifestFilters.type = core.ManifestFilters

    object ProvidedJS:
      def /(resourceName: String): JSModuleID = JSModuleID.provided(resourceName)

    extension (module: ModuleID) def /(resourceName: String): JSModuleID = JSModuleID.inJar(module, resourceName)

  import autoImport.*

  private val jsDependenciesClasspath =
    taskKey[ClasspathContents]("The .js files and manifests on the classpath.").withRank(KeyRanks.Invisible)

  /** The settings of one configuration, applied to `Compile` and `Test`. */
  lazy val configSettings: Seq[Setting[?]] = Seq(
    packageJSDependencies / moduleName := suffixed(moduleName.value, configuration.value),
    packageMinifiedJSDependencies / moduleName := suffixed(moduleName.value, configuration.value),
    packageJSDependencies / artifactPath := outputFile(packageJSDependencies, "-jsdeps.js").value,
    packageMinifiedJSDependencies / artifactPath := outputFile(packageMinifiedJSDependencies, "-jsdeps.min.js").value,
    packageJSDependencies := Def.uncached(packageTask(packageJSDependencies, _.lib).value),
    packageMinifiedJSDependencies := Def.uncached(
      packageTask(packageMinifiedJSDependencies, dependency => dependency.minifiedLib.getOrElse(dependency.lib)).value
    ),
    fastOptJS := Def.uncached(fastOptJS.dependsOn(packageJSDependencies).value),
    fullOptJS := Def.uncached(fullOptJS.dependsOn(packageJSDependencies, packageMinifiedJSDependencies).value),
    jsDependencyManifest := Def.uncached {
      val configurationName = configuration.value.name
      val manifest = JSDependencyManifest(
        Origin(thisProject.value.id, configurationName),
        jsDependencies.value.filter(_.configurations.forall(_ == configurationName)).map(_.dependency).toList,
      )
      val file = (resourceManaged.value / JSDependencyManifest.FileName).toPath
      LibraryFiles.writeIfChanged(file, manifest.toJson.getBytes(UTF_8)).orFail.toFile
    },
    resourceGenerators += Def.task(Seq(jsDependencyManifest.value)).taskValue,
    jsDependenciesClasspath := Def.uncached {
      val converter = fileConverter.value
      ClasspathScanner.scan(fullClasspath.value.map(entry => converter.toPath(entry.data))).orFail
    },
    jsDependencyManifests := Def.uncached(jsManifestFilter.value(jsDependenciesClasspath.value.manifests)),
    scalaJSNativeLibraries := Def.uncached(jsDependenciesClasspath.value.libraries),
    resolvedJSDependencies := Def.uncached(
      resolve(
        jsDependencyManifests.value,
        scalaJSNativeLibraries.value,
        jsDependencyFilter.value,
        (crossTarget.value / "jsdeps").toPath,
      ).orFail
    ),
    jsEnvInput := Def.uncached {
      val dependencies = resolvedJSDependencies.value
      val scripts = jsEnv.value match
        case _: NodeJSEnv => requireScripts(dependencies, streams.value.cacheDirectory.toPath).orFail
        case _            => dependencies.map(_.lib)
      scripts.map(Input.Script(_)) ++ jsEnvInput.value
    },
  )

  override def projectSettings: Seq[Setting[?]] = Def.settings(
    inConfig(Compile)(configSettings),
    inConfig(Test)(configSettings),
    libraryDependencies ++= jsDependencies.value.collect { case JSModuleID.InJar(module, _) => module },
    jsDependencies := Seq.empty,
    jsDependencyFilter := identity,
    jsManifestFilter := identity,
  )

  private def suffixed(name: String, configuration: Configuration): String =
    if configuration == Compile then name else s"$name-${configuration.name}"

  private def outputFile(key: TaskKey[File], suffix: String): Def.Initialize[VirtualFileRef] = Def.setting {
    val file = (key / crossTarget).value / s"${(key / moduleName).value}$suffix"
    fileConverter.value.toVirtualFile(file.toPath)
  }

  private def packageTask(key: TaskKey[File], fileOf: ResolvedJSDependency => Path): Def.Initialize[Task[File]] =
    Def.taskDyn {
      val output = fileConverter.value.toPath((key / artifactPath).value)
      if (key / skip).value then Def.task(output.toFile)
      else
        Def.task {
          val content = LibraryFiles.concatenated(resolvedJSDependencies.value.map(fileOf))
          LibraryFiles.writeIfChanged(output, content).orFail.toFile
        }
    }

  private def resolve(
      manifests: Seq[JSDependencyManifest],
      libraries: Seq[NativeLibrary],
      dependencyFilter: DependencyFilter,
      extractionDirectory: Path,
  ): Either[String, Seq[ResolvedJSDependency]] =
    val libraryByPath = libraries.distinctBy(_.relPath).map(library => library.relPath -> library).toMap
    val fileOf = (path: RelativePath) => LibraryFiles.materialize(libraryByPath(path), extractionDirectory)
    for
      ordered <- DependencyResolver
        .resolve(manifests, libraries.map(_.relPath).distinct, dependencyFilter)
        .left
        .map(_.message)
      resolved <- ordered
        .map(info =>
          for
            lib <- fileOf(info.relPath)
            minifiedLib <- info.relPathMinified.map(fileOf).sequence
          yield ResolvedJSDependency(lib, minifiedLib, info)
        )
        .sequence
    yield resolved

  private def requireScripts(dependencies: Seq[ResolvedJSDependency], directory: Path): Either[String, Seq[Path]] =
    dependencies.zipWithIndex
      .map((dependency, position) =>
        dependency.info.commonJSName match
          case Some(name) =>
            val script = s"""${name.value} = require("${JSUtils.escapeJS(dependency.lib.toAbsolutePath.toString)}");"""
            LibraryFiles.writeIfChanged(
              directory.resolve(s"require-$position-${name.value}.js"),
              script.getBytes(UTF_8),
            )
          case None => Right(dependency.lib)
      )
      .sequence
