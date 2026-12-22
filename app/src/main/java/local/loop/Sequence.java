package local.loop;
final class Sequence {
    final int[] counts;
    final boolean[] skipped;
    int index, round = 1;
    Sequence(int... counts) {
        this.counts = counts;
        skipped = new boolean[counts.length];
    }
    static int nextPlayable(boolean[] skipped,int start) {
        while(start<skipped.length && skipped[start]) start++;
        return start;
    }
    void jump(int target) {
        if(target<0 || target>=counts.length) throw new IndexOutOfBoundsException();
        index=target;
        round=1;
    }
    boolean advance() {
        if (index >= counts.length) return false;
        if (round < counts[index]) {
            round++;
            return true;
        }
        round = 1;
        index=nextPlayable(skipped,index+1);
        return index < counts.length;
    }
}
