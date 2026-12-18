package io.github.andrzejswietek.jsdependencies.core

/**
 * How `jsDependencies` refer to a JS file: by its path on the classpath or by any suffix of that path that starts after
 * a `/`, such as `jquery.js` or `1.10.2/jquery.js`.
 */
opaque type ResourceName = String

object ResourceName:
  def apply(name: String): ResourceName = name

  extension (name: ResourceName)
    def value: String = name
    def fileName: String = fileNameOf(name)
    def refersTo(path: RelativePath): Boolean = s"/${path.value}".endsWith(s"/$name")

/** The path of a file inside a jar or a classpath directory, with `/` separators. */
opaque type RelativePath = String

object RelativePath:
  def apply(path: String): RelativePath = path

  extension (path: RelativePath)
    def value: String = path
    def fileName: String = fileNameOf(path)

/** A JavaScript identifier that Node.js runs assign a library to, as in `Mustache = require("mustache.js")`. */
opaque type CommonJSName = String

object CommonJSName:
  /** @throws IllegalArgumentException if `name` is not a valid JavaScript identifier */
  def apply(name: String): CommonJSName =
    require(isValidIdentifier(name), notAnIdentifier(name))
    name

  def from(name: String): Either[String, CommonJSName] =
    Either.cond(isValidIdentifier(name), name, notAnIdentifier(name))

  extension (name: CommonJSName) def value: String = name

  private def notAnIdentifier(name: String): String =
    s"commonJSName must be a valid JavaScript identifier, not '$name'"

  private def isValidIdentifier(name: String): Boolean =
    name.headOption.exists(first => first == '$' || first == '_' || first.isUnicodeIdentifierStart) &&
      name.tail.forall(next => next == '$' || next.isUnicodeIdentifierPart) &&
      !reservedWords(name)

  private val reservedWords: Set[String] = Set.from(
    """true false null undefined break case catch continue debugger default delete do else finally for function if in
      |instanceof new return switch this throw try typeof var void while with class const enum export extends import
      |super implements interface let package private protected public static yield""".stripMargin.split("\\s+")
  )

private def fileNameOf(path: String): String = path.substring(path.lastIndexOf('/') + 1)
