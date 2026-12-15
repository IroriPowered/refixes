package cc.irori.refixes.early.duck;

import cc.irori.refixes.early.util.EntityUpdateReuse;

public interface EntityUpdateRecycler {
    EntityUpdateReuse.Handoff refixes$handoff();

    void refixes$recycleUpdates();
}
