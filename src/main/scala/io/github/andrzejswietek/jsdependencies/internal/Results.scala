package io.github.andrzejswietek.jsdependencies.internal

import sbt.internal.util.MessageOnlyException

private[jsdependencies] object Results:
  extension [E, A](results: Seq[Either[E, A]])
    def sequence: Either[E, List[A]] =
      results.foldRight[Either[E, List[A]]](Right(Nil))((result, rest) => result.flatMap(value => rest.map(value :: _)))

  extension [E, A](result: Option[Either[E, A]])
    def sequence: Either[E, Option[A]] = result match
      case Some(value) => value.map(Some(_))
      case None        => Right(None)

  /** Fails the sbt task with just the message, without a stack trace. */
  extension [A](result: Either[String, A]) def orFail: A = result.left.map(MessageOnlyException(_)).toTry.get
