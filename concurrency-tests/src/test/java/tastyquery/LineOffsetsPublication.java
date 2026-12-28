package tastyquery;

import static org.openjdk.jcstress.annotations.Expect.ACCEPTABLE;
import static org.openjdk.jcstress.annotations.Expect.FORBIDDEN;

import org.openjdk.jcstress.annotations.*;
import org.openjdk.jcstress.infra.results.I_Result;

/** Packages that share a source file are loaded under different locks, so nothing else orders these two threads. */
@JCStressTest
@Outcome(id = "-1", expect = ACCEPTABLE, desc = "No line information yet")
@Outcome(id = "3", expect = ACCEPTABLE, desc = "Right line")
@Outcome(expect = FORBIDDEN, desc = "Offsets visible before their contents")
@State
public class LineOffsetsPublication {
  private final SourceFile source = new SourceFile("A.scala");
  private final int[] lineSizes = {9, 9, 9, 9, 9, 9, 9};

  @Actor
  public void load() {
    source.setLineSizes(lineSizes);
  }

  @Actor
  public void query(I_Result r) {
    r.r1 = source.hasLineColumnInformation() ? source.offsetToLine(35) : -1;
  }
}
