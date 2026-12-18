package io.github.andrzejswietek.jsdependencies.core

/** A manifest entry whose resource names were resolved to files on the classpath. */
final case class FlatJSDependency(
    origin: Origin,
    relPath: RelativePath,
    dependencies: List[RelativePath],
    commonJSName: Option[CommonJSName],
    relPathMinified: Option[RelativePath],
)

/** A JS file to load, merged from every manifest entry that refers to it. */
final case class ResolutionInfo(
    relPath: RelativePath,
    dependencies: Set[RelativePath],
    origins: List[Origin],
    commonJSName: Option[CommonJSName],
    relPathMinified: Option[RelativePath],
)

/** A resource name that matches no file on the classpath, or more than one. */
final case class UnresolvedName(name: ResourceName, candidates: List[RelativePath], origins: List[Origin])

/** A file that `library` must be loaded after, but which no manifest includes. */
final case class MissingDependency(library: FlatJSDependency, dependency: RelativePath)

/** Why the JS dependencies of a project cannot be put in a loading order. */
enum ResolutionError:
  case UnresolvedNames(names: List[UnresolvedName])
  case MissingDependencies(missing: List[MissingDependency])
  case ConflictingCommonJSNames(libraries: List[FlatJSDependency])
  case ConflictingMinifiedFiles(libraries: List[FlatJSDependency])
  case Cycle(libraries: List[ResolutionInfo])

  def message: String = this match
    case UnresolvedNames(names) =>
      names.map(describe).mkString("Some references to JS libraries could not be resolved:\n", "", "")
    case MissingDependencies(missing) =>
      missing
        .map(problem =>
          s"The JS dependency ${problem.library.relPath.value} declared from ${problem.library.origin} " +
            s"has an unmet transitive dependency ${problem.dependency.value}\n"
        )
        .mkString
    case ConflictingCommonJSNames(libraries) => libraries.map(describe).mkString("CommonJSName conflicts in:\n", "", "")
    case ConflictingMinifiedFiles(libraries) => libraries.map(describe).mkString("Minified JS conflicts in:\n", "", "")
    case Cycle(libraries)                    =>
      libraries
        .map(library =>
          libraries
            .filter(other => library.dependencies(other.relPath))
            .map(dependency => s"    - ${describe(dependency)}\n")
            .mkString(s"  ${describe(library)} which depends on\n", "", "")
        )
        .mkString("There is a loop in the following JS dependencies:\n", "", "")

  private def describe(name: UnresolvedName): String =
    val problem =
      if name.candidates.isEmpty then s"- Missing JS library: ${name.name.value}\n"
      else
        name.candidates
          .map(candidate => s"  - ${candidate.value}\n")
          .mkString(
            s"- Ambiguous reference to a JS library: ${name.name.value}\n  Possible paths found on the classpath:\n",
            "",
            "",
          )
    s"$problem  originating from: ${name.origins.mkString(", ")}\n"

  private def describe(library: FlatJSDependency): String =
    val details = library.commonJSName.map(name => s" as ${name.value}") ++
      library.relPathMinified.map(minified => s" minified as ${minified.value}")
    s"  ${library.relPath.value}${details.mkString} from ${library.origin}\n"

  private def describe(library: ResolutionInfo): String =
    s"${library.relPath.value} from: ${library.origins.mkString(", ")}"

object DependencyResolver:
  /** Rewrites or drops resolved dependencies before they are put in loading order. */
  type DependencyFilter = Seq[FlatJSDependency] => Seq[FlatJSDependency]

  /**
   * Puts the files that `manifests` need in loading order: files keep the order in which the manifests declare them,
   * except that the dependencies of a file not loaded yet are loaded right before it.
   */
  def resolve(
      manifests: Seq[JSDependencyManifest],
      availableFiles: Seq[RelativePath],
      dependencyFilter: DependencyFilter,
  ): Either[ResolutionError, List[ResolutionInfo]] =
    for
      pathsByName <- resolveNames(manifests, availableFiles)
      libraries = dependencyFilter(flatten(manifests, pathsByName))
      _ <- failOnAny(commonJSNameConflicts(libraries))(ResolutionError.ConflictingCommonJSNames(_))
      _ <- failOnAny(minifiedFileConflicts(libraries))(ResolutionError.ConflictingMinifiedFiles(_))
      _ <- failOnAny(missingDependencies(libraries))(ResolutionError.MissingDependencies(_))
      ordered <- inLoadingOrder(merge(libraries))
    yield ordered

  private def resolveNames(
      manifests: Seq[JSDependencyManifest],
      availableFiles: Seq[RelativePath],
  ): Either[ResolutionError, Map[ResourceName, RelativePath]] =
    val filesByName = availableFiles.distinct.groupBy(_.fileName)
    val originsByName = manifests.toList
      .flatMap(manifest => manifest.libDeps.flatMap(_.resourceNames).map(_ -> manifest.origin))
      .groupMap(_._1)(_._2)
    val (unresolved, resolved) = originsByName.toList.partitionMap { (name, origins) =>
      filesByName.getOrElse(name.fileName, Nil).filter(name.refersTo).toList match
        case List(path) => Right(name -> path)
        case candidates => Left(UnresolvedName(name, candidates, origins.distinct))
    }
    Either.cond(unresolved.isEmpty, resolved.toMap, ResolutionError.UnresolvedNames(unresolved.sortBy(_.name.value)))

  private def flatten(
      manifests: Seq[JSDependencyManifest],
      pathsByName: Map[ResourceName, RelativePath],
  ): Seq[FlatJSDependency] =
    for
      manifest <- manifests
      dependency <- manifest.libDeps
    yield FlatJSDependency(
      origin = manifest.origin,
      relPath = pathsByName(dependency.resourceName),
      dependencies = dependency.dependencies.map(pathsByName),
      commonJSName = dependency.commonJSName,
      relPathMinified = dependency.minifiedResourceName.map(pathsByName),
    )

  private def failOnAny[A](problems: List[A])(error: List[A] => ResolutionError): Either[ResolutionError, Unit] =
    Either.cond(problems.isEmpty, (), error(problems))

  private def commonJSNameConflicts(libraries: Seq[FlatJSDependency]): List[FlatJSDependency] =
    conflicting(libraries) { (first, second) =>
      first.commonJSName.isDefined && second.commonJSName.isDefined &&
      (first.relPath == second.relPath) != (first.commonJSName == second.commonJSName)
    }

  private def minifiedFileConflicts(libraries: Seq[FlatJSDependency]): List[FlatJSDependency] =
    conflicting(libraries) { (first, second) =>
      first.relPath == second.relPath && first.relPathMinified.isDefined && second.relPathMinified.isDefined &&
      first.relPathMinified != second.relPathMinified
    }

  private def conflicting(libraries: Seq[FlatJSDependency])(
      conflict: (FlatJSDependency, FlatJSDependency) => Boolean
  ): List[FlatJSDependency] =
    libraries.filter(library => libraries.exists(conflict(library, _))).toList

  private def missingDependencies(libraries: Seq[FlatJSDependency]): List[MissingDependency] =
    val included = libraries.map(_.relPath).toSet
    for
      library <- libraries.toList
      dependency <- library.dependencies
      if !included(dependency)
    yield MissingDependency(library, dependency)

  private def merge(libraries: Seq[FlatJSDependency]): List[ResolutionInfo] =
    val byPath = libraries.groupBy(_.relPath)
    libraries.map(_.relPath).distinct.toList.map { path =>
      val sameFile = byPath(path)
      ResolutionInfo(
        relPath = path,
        dependencies = sameFile.flatMap(_.dependencies).toSet,
        origins = sameFile.map(_.origin).distinct.toList,
        commonJSName = sameFile.flatMap(_.commonJSName).headOption,
        relPathMinified = sameFile.flatMap(_.relPathMinified).headOption,
      )
    }

  private final case class Loaded(libraries: Vector[ResolutionInfo], paths: Set[RelativePath]):
    def +(library: ResolutionInfo): Loaded = Loaded(libraries :+ library, paths + library.relPath)

  private def inLoadingOrder(libraries: List[ResolutionInfo]): Either[ResolutionError, List[ResolutionInfo]] =
    val byPath = libraries.map(library => library.relPath -> library).toMap
    val position = libraries.map(_.relPath).zipWithIndex.toMap

    def load(
        library: ResolutionInfo,
        loaded: Loaded,
        dependents: List[ResolutionInfo],
    ): Either[ResolutionError, Loaded] =
      if loaded.paths(library.relPath) then Right(loaded)
      else if dependents.exists(_.relPath == library.relPath) then
        Left(ResolutionError.Cycle(library :: dependents.takeWhile(_.relPath != library.relPath).reverse))
      else
        loadAll(library.dependencies.toList.sortBy(position).map(byPath), loaded, library :: dependents)
          .map(_ + library)

    def loadAll(
        libraries: List[ResolutionInfo],
        loaded: Loaded,
        dependents: List[ResolutionInfo],
    ): Either[ResolutionError, Loaded] =
      libraries.foldLeft[Either[ResolutionError, Loaded]](Right(loaded))((current, library) =>
        current.flatMap(load(library, _, dependents))
      )

    loadAll(libraries, Loaded(Vector.empty, Set.empty), Nil).map(_.libraries.toList)
