package io.github.andrzejswietek.jsdependencies.core

import java.nio.file.Path

/** Where a `.js` file on the classpath is stored. */
enum LibraryLocation:
  case InJar(jar: Path, entry: String)
  case InDirectory(file: Path)

/** A `.js` file on the classpath that `jsDependencies` can refer to. */
final case class NativeLibrary(relPath: RelativePath, location: LibraryLocation)

/** A JS file to load, with the minified variant that `packageMinifiedJSDependencies` uses when one was declared. */
final case class ResolvedJSDependency(lib: Path, minifiedLib: Option[Path], info: ResolutionInfo)
