package io.github.andrzejswietek.jsdependencies.core

import sjsonnew.{deserializationError, projectFormat, Builder, JsonFormat, Unbuilder}
import sjsonnew.support.scalajson.unsafe.{CompactPrinter, Converter, Parser}
import sjsonnew.BasicJsonProtocol.*

import scala.util.Try

/** The project and configuration that declared a manifest, written as `project:configuration`. */
final case class Origin(moduleName: String, configuration: String):
  override def toString: String = s"$moduleName:$configuration"

/** A JS file that a project needs, the files it must be loaded after, and how Node.js runs expose it. */
final case class JSDependency(
    resourceName: ResourceName,
    dependencies: List[ResourceName] = Nil,
    commonJSName: Option[CommonJSName] = None,
    minifiedResourceName: Option[ResourceName] = None,
):
  def resourceNames: List[ResourceName] = resourceName :: dependencies ::: minifiedResourceName.toList

/**
 * The `jsDependencies` of one project configuration. It is packaged as `JS_DEPENDENCIES` at the root of the jar, so
 * that projects depending on that jar load the same libraries.
 */
final case class JSDependencyManifest(origin: Origin, libDeps: List[JSDependency])

object JSDependencyManifest:
  val FileName = "JS_DEPENDENCIES"

  def fromJson(json: String): Try[JSDependencyManifest] =
    Parser.parseFromString(json).flatMap(parsed => Converter.fromJson[JSDependencyManifest](parsed))

  extension (manifest: JSDependencyManifest) def toJson: String = CompactPrinter(Converter.toJsonUnsafe(manifest))

  private given JsonFormat[ResourceName] = projectFormat[ResourceName, String](_.value, ResourceName(_))

  private given JsonFormat[CommonJSName] = projectFormat[CommonJSName, String](
    _.value,
    name => CommonJSName.from(name).fold(message => deserializationError(message), identity),
  )

  private given JsonFormat[Origin] =
    objectFormat(
      [J] =>
        (origin: Origin, builder: Builder[J]) => {
          builder.addField("moduleName", origin.moduleName)
          builder.addField("configuration", origin.configuration)
        },
      [J] =>
        (unbuilder: Unbuilder[J]) =>
          Origin(unbuilder.readField[String]("moduleName"), unbuilder.readField[String]("configuration")),
    )

  private given JsonFormat[JSDependency] =
    objectFormat(
      [J] =>
        (dependency: JSDependency, builder: Builder[J]) => {
          builder.addField("resourceName", dependency.resourceName)
          if dependency.dependencies.nonEmpty then builder.addField("dependencies", dependency.dependencies)
          dependency.commonJSName.foreach(builder.addField("commonJSName", _))
          dependency.minifiedResourceName.foreach(builder.addField("minifiedResourceName", _))
        },
      [J] =>
        (unbuilder: Unbuilder[J]) =>
          JSDependency(
            resourceName = unbuilder.readField[ResourceName]("resourceName"),
            dependencies = unbuilder.readField[Option[List[ResourceName]]]("dependencies").getOrElse(Nil),
            commonJSName = unbuilder.readField[Option[CommonJSName]]("commonJSName"),
            minifiedResourceName = unbuilder.readField[Option[ResourceName]]("minifiedResourceName"),
          ),
    )

  private given JsonFormat[JSDependencyManifest] =
    objectFormat(
      [J] =>
        (manifest: JSDependencyManifest, builder: Builder[J]) => {
          builder.addField("origin", manifest.origin)
          if manifest.libDeps.nonEmpty then builder.addField("libDeps", manifest.libDeps)
        },
      [J] =>
        (unbuilder: Unbuilder[J]) =>
          JSDependencyManifest(
            origin = unbuilder.readField[Origin]("origin"),
            libDeps = unbuilder.readField[Option[List[JSDependency]]]("libDeps").getOrElse(Nil),
          ),
    )

  private def objectFormat[A](
      writeFields: [J] => (A, Builder[J]) => Unit,
      readFields: [J] => Unbuilder[J] => A,
  ): JsonFormat[A] = new JsonFormat[A]:
    def write[J](value: A, builder: Builder[J]): Unit =
      builder.beginObject()
      writeFields(value, builder)
      builder.endObject()

    def read[J](json: Option[J], unbuilder: Unbuilder[J]): A = json match
      case Some(fields) =>
        unbuilder.beginObject(fields)
        val value = readFields(unbuilder)
        unbuilder.endObject()
        value
      case None => deserializationError("Expected a JSON object")
