package io.github.andrzejswietek.jsdependencies

import io.github.andrzejswietek.jsdependencies.core.{CommonJSName, JSDependency, ResourceName}
import sbt.librarymanagement.{Configuration, ModuleID}

/** A JavaScript library in `jsDependencies`: a file from a jar, usually a webjar, or one the project provides. */
enum JSModuleID:
  /** A file inside `module`, which is added to `libraryDependencies`. */
  case InJar(module: ModuleID, dependency: JSDependency)

  /** A file that the project or its classpath provides, usually from `src/main/resources`. */
  case Provided(dependency: JSDependency, configuration: Option[String])

  def dependency: JSDependency

  def configurations: Option[String] = this match
    case InJar(module, _)           => module.configurations
    case Provided(_, configuration) => configuration

  /** Loads this file after the files with the given resource names. */
  infix def dependsOn(resourceNames: String*): JSModuleID =
    withDependency(declared =>
      declared.copy(dependencies = declared.dependencies ++ resourceNames.map(ResourceName(_)))
    )

  /** Assigns this file to a global with `require` when the project runs on Node.js. */
  infix def commonJSName(name: String): JSModuleID =
    withDependency(_.copy(commonJSName = Some(CommonJSName(name))))

  /** Uses the given file instead of this one in `packageMinifiedJSDependencies`. */
  infix def minified(resourceName: String): JSModuleID =
    withDependency(_.copy(minifiedResourceName = Some(ResourceName(resourceName))))

  def %(configuration: Configuration): JSModuleID = this % configuration.name

  def %(configuration: String): JSModuleID =
    require(configurations.isEmpty, s"Configurations already specified for $this")
    require(configuration.trim.nonEmpty, "Configurations cannot be empty")
    this match
      case InJar(module, declared) => InJar(module.withConfigurations(Some(configuration)), declared)
      case Provided(declared, _)   => Provided(declared, Some(configuration))

  private def withDependency(update: JSDependency => JSDependency): JSModuleID = this match
    case InJar(module, declared)           => InJar(module, update(declared))
    case Provided(declared, configuration) => Provided(update(declared), configuration)

object JSModuleID:
  def inJar(module: ModuleID, resourceName: String): JSModuleID =
    InJar(module, JSDependency(ResourceName(resourceName)))

  def provided(resourceName: String): JSModuleID = Provided(JSDependency(ResourceName(resourceName)), None)
