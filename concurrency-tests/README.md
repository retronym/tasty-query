# Concurrency tests

These tests explore whether several threads can share a `Context`. They are not part of the normal build or CI.

- `LincheckSuite` uses [Lincheck](https://github.com/JetBrains/lincheck) to explore interleavings of threads that load from one `Context`. A failure comes with a trace of the interleaving.
- `LineOffsetsPublication` uses [jcstress](https://github.com/openjdk/jcstress) to check that a thread that sees the line offsets of a `SourceFile` also sees their contents. A failure needs a machine with a weak memory model, such as ARM.

```
sbt concurrencyTests/test
sbt "concurrencyTests/Test/runMain org.openjdk.jcstress.Main -t LineOffsetsPublication -m quick -r target/jcstress"
```

A pass is weak evidence: Lincheck explores only 1,000 invocations per test, and cannot instrument some of the classes involved.
