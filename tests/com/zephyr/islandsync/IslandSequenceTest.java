package com.zephyr.islandsync;

public final class IslandSequenceTest {
    public static void main(String[] args) {
        IslandSequence sequence = new IslandSequence();
        String first = "a".repeat(64), second = "b".repeat(64);
        check(sequence.accept(first, 2), "initial update");
        check(!sequence.accept(first, 1), "older update");
        check(!sequence.accept(first, 2), "duplicate update");
        check(sequence.accept(second, 1), "independent island can arrive out of order");
        check(sequence.accept(first, 3), "removal tombstone");
        check(!sequence.accept(first, 2), "late update cannot resurrect removed island");
        check(sequence.accept(first, 4), "new source update can re-create island");
        check(!sequence.accept("invalid", 5), "malformed key");
        check(!sequence.accept(first, 0), "invalid sequence");
        for (int i = 1; i <= 130; i++) check(sequence.accept(String.format("%064x", i), 100 + i), "bounded history");
        check(!sequence.accept(second, 1), "eviction cannot resurrect an old packet");
        check(new IslandSequence().accept(first, 1), "new receiver nonce permits tablet process restart");
        System.out.println("RESULT=success");
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
