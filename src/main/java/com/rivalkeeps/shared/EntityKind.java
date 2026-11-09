package com.rivalkeeps.shared;

/**
 * Whether a snapshot entity is a unit or a building. The wire letters are T and W (spec 7.4);
 * SnapshotCodec does the mapping, so this enum stays readable in code.
 */
public enum EntityKind {
    TROOP, BUILDING
}
