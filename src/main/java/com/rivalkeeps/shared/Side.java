package com.rivalkeeps.shared;

/** Which lord a unit, tower or player belongs to. A is blue (left), B is red (right). */
public enum Side {
    A, B;

    public Side opponent() {
        return this == A ? B : A;
    }
}
