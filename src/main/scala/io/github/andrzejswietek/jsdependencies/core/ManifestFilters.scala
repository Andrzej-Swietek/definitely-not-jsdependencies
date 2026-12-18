package io.github.andrzejswietek.jsdependencies.core

object ManifestFilters:
  /** Rewrites or drops the manifests found on the classpath before their resource names are resolved. */
  type ManifestFilter = Seq[JSDependencyManifest] => Seq[JSDependencyManifest]

  /**
   * Renames resources in the manifests of the given modules, for example to point a `jquery.js` that is ambiguous on
   * the classpath at `1.10.2/jquery.js`.
   */
  def reinterpretResourceNames(moduleNames: String*)(nameMappings: (String, String)*): ManifestFilter =
    val modules = moduleNames.toSet
    val renamed = nameMappings.toMap
    reinterpretResourceNames(origin =>
      name => if modules(origin.moduleName) then renamed.getOrElse(name, name) else name
    )

  /** Renames resources in every manifest with the mapping chosen for its origin. */
  def reinterpretResourceNames(mapping: Origin => String => String): ManifestFilter =
    _.map { manifest =>
      val rename = (name: ResourceName) => ResourceName(mapping(manifest.origin)(name.value))
      manifest.copy(libDeps =
        manifest.libDeps.map(dependency =>
          dependency.copy(
            resourceName = rename(dependency.resourceName),
            dependencies = dependency.dependencies.map(rename),
            minifiedResourceName = dependency.minifiedResourceName.map(rename),
          )
        )
      )
    }
