package tastyquery

import java.util.concurrent.atomic.{AtomicInteger, AtomicReference}

import org.jetbrains.lincheck.{Lincheck, LincheckSettings}
import org.jetbrains.lincheck.datastructures.ManagedStrategyGuaranteeKt.forClasses

import tastyquery.Classpaths.*
import tastyquery.Contexts.*
import tastyquery.Names.*
import tastyquery.Symbols.*

/** Explores the interleavings of two threads that load from the same `Context`.
  *
  * Lincheck cannot instrument `Definitions`, `Symbol` and `ClassSymbol`, and warns about them. The readers are
  * skipped on purpose, to spend the invocations on the code that coordinates loading.
  */
class LincheckSuite extends munit.FunSuite:
  override def munitTimeout = scala.concurrent.duration.Duration.Inf

  private val Invocations = 1000

  private def classData(binaryName: String): InMemory.ClassData =
    def read(ext: String): Option[IArray[Byte]] =
      Option(getClass().getResourceAsStream(s"/$binaryName.$ext")).map { stream =>
        try IArray.from(stream.readAllBytes())
        finally stream.close()
      }
    InMemory.ClassData(binaryName, binaryName.split('/').last, read("tasty"), read("class"))
  end classData

  private val classpath: Classpath =
    val packages = List("empty_class" -> "EmptyClass", "simple_trees" -> "SharedPackageReference$package").map {
      (pkg, cls) => InMemory.PackageData(pkg, pkg, List(classData(s"$pkg/$cls")))
    }
    List(InMemory.ClasspathEntry("concurrency-tests", packages))

  private def explore(
    name: String
  )(threads: (Context => Any)*)(check: List[Any] => Boolean)(using munit.Location): Unit =
    test(name) {
      // Created in advance, so that Lincheck does not explore the initialization. It replays some invocations.
      val contexts = Array.fill(Invocations + 500)(Context.initialize(classpath))
      val nextContext = new AtomicInteger()

      val scenario: Runnable = () =>
        val ctx = contexts(nextContext.getAndIncrement())
        val results = threads.toList.map(_ => new AtomicReference[Any]())
        val running = threads.toList.zip(results).map((body, result) => new Thread(() => result.set(body(ctx))))
        running.foreach(_.start())
        running.foreach(_.join())
        val values = results.map(_.get())
        Predef.assert(check(values), s"wrong results: $values")

      val isReader: kotlin.jvm.functions.Function1[String, java.lang.Boolean] =
        className => className.startsWith("tastyquery.reader.") || className.startsWith("tastyquery.Names")
      val modelChecking = new LincheckSettings.TestingStrategy.ModelChecking()
      modelChecking.addGuarantee(forClasses(isReader).allMethods().ignore())
      Lincheck.runConcurrentTest(Invocations, new LincheckSettings().strategy(modelChecking), scenario)
    }
  end explore

  private val EmptyClass = typeName("EmptyClass")
  private val PackageObject = moduleClassName("SharedPackageReference$package")

  private def getDecl(pkg: String, name: Name)(ctx: Context): Boolean =
    ctx.findPackage(pkg).getDecl(name)(using ctx).isDefined

  private def declares(pkg: String, name: Name)(ctx: Context): Boolean =
    ctx.findPackage(pkg).declarations(using ctx).exists(_.name == name)

  explore("getDecl-getDecl")(getDecl("empty_class", EmptyClass), getDecl("empty_class", EmptyClass)) {
    _.forall(_ == true)
  }

  explore("declarations-getDecl")(declares("empty_class", EmptyClass), getDecl("empty_class", EmptyClass)) {
    _.forall(_ == true)
  }

  explore("declarations-declarations")(declares("empty_class", EmptyClass), declares("empty_class", EmptyClass)) {
    _.forall(_ == true)
  }

  explore("allPackageObjectDecls-getDecl")(
    ctx => ctx.findPackage("simple_trees").allPackageObjectDecls()(using ctx).sizeIs == 1,
    getDecl("simple_trees", PackageObject)
  ) {
    _.forall(_ == true)
  }

  explore("getSourceFile-getSourceFile")(_.getSourceFile("A.scala"), _.getSourceFile("A.scala")) { results =>
    results(0).asInstanceOf[AnyRef] eq results(1).asInstanceOf[AnyRef]
  }
end LincheckSuite
