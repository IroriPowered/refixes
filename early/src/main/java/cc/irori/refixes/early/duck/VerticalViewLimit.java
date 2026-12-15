package cc.irori.refixes.early.duck;

public interface VerticalViewLimit {
    int NONE = Integer.MAX_VALUE;

    int LEAD_RADIUS = 5;

    void refixes$setMaxDy(int maxDy);

    int refixes$getMaxDy();
}
