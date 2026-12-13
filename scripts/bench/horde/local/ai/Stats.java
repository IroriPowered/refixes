package local.ai;

import java.util.Collections;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.DoubleAdder;
import java.util.concurrent.atomic.LongAdder;

public final class Stats {
    public static volatile long worldTick;
    public static final AtomicLong tickNanos = new AtomicLong();
    public static final AtomicLong maxTickNanos = new AtomicLong();
    public static final List<String> SLOW = Collections.synchronizedList(new ArrayList<>());
    public static final AtomicLong ticks = new AtomicLong();
    public static volatile long tickStart;
    public static volatile boolean aggregate;
    public static final int TT_CAP = 8192;
    public static final long[] ttStart = new long[TT_CAP];
    public static final long[] ttEnd = new long[TT_CAP];
    public static int ttN;
    public static final LongAdder aggRoleTicks = new LongAdder();
    public static final DoubleAdder aggRoleDt = new DoubleAdder();
    public static final DoubleAdder worldDt = new DoubleAdder();
}
