# definitely-not-jsdependencies

`jsDependencies` for Scala.js projects on sbt 2: JavaScript libraries from webjars and project resources, loaded in
dependency order and packaged into one file. A Scala 3 rewrite of
[scala-js/jsdependencies](https://github.com/scala-js/jsdependencies), which has no sbt 2 release. It is not an
official Scala.js project.

Like the original, it follows the "script style" of JavaScript dependencies: libraries are concatenated, not bundled.
Each file is followed by a line holding a single `;`, so a minified file without a final semicolon cannot turn the
next file into a function call.
New projects are usually better served by npm and a bundler.

## Setup

`project/plugins.sbt`:

```scala
addSbtPlugin("org.scala-js" % "sbt-scalajs" % "1.23.0")
addSbtPlugin("io.github.andrzej-swietek" % "definitely-not-jsdependencies" % "<version>")
```

`build.sbt`:

```scala
lazy val app = project
  .enablePlugins(ScalaJSPlugin, JSDependenciesPlugin)
  .settings(
    jsDependencies ++= Seq(
      "org.webjars" % "jquery" % "1.10.2" / "jquery.js",
      "org.webjars" % "immutable" % "3.4.0" / "immutable.js" minified "immutable.min.js",
      "org.webjars" % "mustachejs" % "0.8.2" / "mustache.js" commonJSName "Mustache",
      ProvidedJS / "js/plugin.js" dependsOn "jquery.js",
      ProvidedJS / "js/test-helpers.js" % Test,
    )
  )
```

It requires sbt 2.0.0 and sbt-scalajs 1.22.0 or later.

## Declaring libraries

- `module / "path.js"` takes a file from a jar, usually a webjar, and adds the module to `libraryDependencies`.
- `ProvidedJS / "path.js"` takes a file from the project's classpath, usually from `src/main/resources`.
- A path names the file by any suffix of its full path that starts after a `/`. It must match exactly one `.js` file
  on the classpath.
- `dependsOn` loads the file after the given files, `minified` names the file that
  `packageMinifiedJSDependencies` uses instead, and `commonJSName` assigns the library to a global when the project runs
  on Node.js.
- `% Test` limits a library to one configuration.

The `jsDependencies` of a project are packaged with it as `JS_DEPENDENCIES`, so projects that depend on it, or on
its published jar, load the same libraries. The manifest format is the one of sbt-jsdependencies 1.0, both ways.

## Loading order

Files keep the order in which they are declared: the project's own `jsDependencies` first, then those of its
dependencies in classpath order. A file that depends on files not loaded yet is preceded by them. The original
plugin ordered files that do not depend on each other arbitrarily, so declare every dependency that matters.

## Tasks and settings

| Key                             | What it does                                                                   |
|---------------------------------|--------------------------------------------------------------------------------|
| `packageJSDependencies`         | Writes `<module>-jsdeps.js`; `fastOptJS` and `fullOptJS` run it               |
| `packageMinifiedJSDependencies` | Writes `<module>-jsdeps.min.js` with minified files; `fullOptJS` runs it      |
| `resolvedJSDependencies`        | The files in loading order, as files on disk                                   |
| `jsManifestFilter`              | Rewrites the manifests before resolution, for example with `ManifestFilters`   |
| `jsDependencyFilter`            | Rewrites the resolved dependencies before ordering                             |

Both package tasks write their file only when its content changes, and honour `skip`. In sbt 2 `artifactPath` is a
`VirtualFileRef`:

```scala
Compile / packageJSDependencies / artifactPath :=
  fileConverter.value.toVirtualFile((crossTarget.value / "deps.js").toPath)
```

To pick one of several `jquery.js` files for the manifests of one module:

```scala
jsManifestFilter := ManifestFilters.reinterpretResourceNames("facade")("jquery.js" -> "1.10.2/jquery.js")
```

## Migrating from sbt-jsdependencies

| sbt-jsdependencies 1.0                                    | definitely-not-jsdependencies                                    |
|-----------------------------------------------------------|------------------------------------------------------------------|
| `"org.scala-js" % "sbt-jsdependencies"`                   | `"io.github.andrzej-swietek" % "definitely-not-jsdependencies"`  |
| `org.scalajs.jsdependencies.sbtplugin.JSDependenciesPlugin` | `io.github.andrzejswietek.jsdependencies.JSDependenciesPlugin` |
| `AbstractJSDep`, `JSModuleID`                             | `JSModuleID`                                                     |
| `JarJSModuleID`, `ProvidedJSModuleID`                     | `JSModuleID.InJar`, `JSModuleID.Provided`                        |
| `org.scalajs.jsdependencies.core.ManifestFilters`         | `ManifestFilters`, imported automatically                        |
| `resolvedJSDependencies.value.data`                       | `resolvedJSDependencies.value`                                   |
| filters over `Iterable`                                   | filters over `Seq`                                               |
| `artifactPath := file`                                    | `artifactPath := fileConverter.value.toVirtualFile(file.toPath)` |

`.sbt` files import `sbt.*`, which contains a package named `io`. Import the plugin's classes there as
`_root_.io.github.andrzejswietek.jsdependencies`, or place the import before `import sbt.*` in `.scala` files.

## Development

```
sbt test scripted
```

The scripted tests download webjars and need Node.js. Sources are formatted with scalafmt:
`sbt scalafmtAll scalafmtSbt`.

## License

BSD 3-Clause, like the original. See [LICENSE](LICENSE).
