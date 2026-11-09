package com.rivalkeeps.client.render;

import java.util.Map;

import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.Snapshot;

/**
 * What the painters draw for one screen update: the newest snapshot, plus each troop's x after
 * interpolation. Positions are doubles so troops glide between server ticks. Buildings never move, so
 * they use the snapshot's own x.
 */
public record Frame(Snapshot snapshot, Map<Long, Double> troopX) {

    public double x(EntityView entity) {
        return troopX.getOrDefault(entity.id(), (double) entity.x());
    }
}
