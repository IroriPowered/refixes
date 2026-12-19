package cc.irori.refixes.early.util;

import static local.hyinit.verify.RegressionRunner.require;

public final class AdaptivePacingRegression {
    public static void main(String[] args) {
        for (int[] values : new int[][] {
            {0, 360, 2400, 80, 25}, {120, 80, 2400, 80, 25}, {120, 360, 300, 80, 25},
            {120, 360, 2400, 0, 25}, {120, 360, 2400, Integer.MAX_VALUE, 25}, {120, 360, 2400, 80, 0}
        }) {
            require(!AdaptivePacing.Bounds.valid(values[0], values[1], values[2], values[3], values[4]),
                    "invalid bounds accepted: " + java.util.Arrays.toString(values));
        }
        var bounds = new AdaptivePacing.Bounds(120, 360, 2400, 80, 25);
        var world = new AdaptivePacing.WorldLimit(bounds);
        require(world.update(24_999_999) == 2400 && world.update(25_000_000) == 360
                        && world.update(36_000_000) == 180 && world.update(36_000_000) == 120,
                "busy ticks must clamp all the way to the minimum starting at the threshold");
        for (int i = 1; i <= 5; i++) require(world.update(0) == 120, "premature world recovery");
        require(world.update(0) == 180, "world recovery after six quiet ticks");
        var custom = new AdaptivePacing.WorldLimit(new AdaptivePacing.Bounds(90, 240, 960, 48, 18));
        require(custom.update(17_999_999) == 960 && custom.update(18_000_000) == 240,
                "the operator's busy threshold and initial rate must apply together");

        var rate = new AdaptivePacing(bounds);
        rate.reset(0, 0, 0);
        for (int i = 1; i <= 6; i++) rate.update(i * 30_000_000L, i * 20, i * 40_000L, true, 2400, false);
        require(rate.networkLimit() == 540, "a clear link must grow while sending sections");
        for (int i = 7; i <= 15; i++) {
            require(rate.update(i * 30_000_000L, 120, 240_000, false, 2400, false) == 270,
                    "one uninterrupted stall must cut the rate only once");
        }
        require(rate.update(500_000_000L, 120, 240_000, true, 2400, false) == 360, "first recovery");
        require(rate.update(700_000_000L, 248, 496_000, false, 2400, false) == 180, "new stall");
        require(rate.update(1_000_000_000L, 248, 496_000, true, 2400, false) == 320, "measured target");
        require(rate.estimatedBytesPerSecond() == 512_000L, "estimate bytes per second between recoveries");
        require(rate.update(1_200_000_000L, 376, 1_008_000, false, 120, false) == 120, "world ceiling");
        require(rate.update(1_500_000_000L, 376, 1_008_000, true, 2400, false) == 384, "changed section cost");
        require(rate.estimatedBytesPerSecond() == 768_000L, "second recovery smoothing");
        require(rate.update(1_600_000_000L, 376, 1_008_000, true, 2400, true) == 360 && rate.networkLimit() == 384,
                "client pressure must not erase the network estimate");
        require(rate.update(1_700_000_000L, 376, 1_008_000, true, 2400, false) == 384, "clear client pressure");
        require(rate.update(2_600_000_000L, 376, 1_008_000, true, 2400, false) == 360
                        && rate.estimatedBytesPerSecond() == 0, "idle reset");
        for (int i = 0; i < 32; i++) {
            require(rate.update(2_700_000_000L + i, 376, 1_008_000, true, 2400, false) == 360, "no idle ramp");
        }
        for (int i = 0; i < 36; i++) {
            rate.update(3_000_000_000L + i * 30_000_000L, 400 + i, 1_100_000 + i * 2000, true, 2400, false);
        }
        require(rate.networkLimit() == 2400, "clear link upper bound");
        require(rate.update(4_080_000_000L, 0, 0, true, 2400, false) == 360 && rate.estimatedBytesPerSecond() == 0,
                "recorder restart must discard previous traffic");
    }
}
