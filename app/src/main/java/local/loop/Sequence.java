package local.loop;
final class Sequence {
    final int[] counts;
    final boolean[] skipped;
    int index, round = 1;
    final int playlist;
    int visibleIndex(int browsing){
        return browsing==playlist ? index : -1;
    }
    Sequence(int... counts) { this(0,counts); }
    Sequence(int playlist,int[] counts) {
        this.playlist=playlist;
        this.counts = counts;
        skipped = new boolean[counts.length];
    }
    static int nextPlayable(boolean[] skipped,int start) {
        while(start<skipped.length && skipped[start]) start++;
        return start;
    }
    int neighbor(int direction){
        if(direction!=1 && direction!=-1)throw new IllegalArgumentException();
        for(int n=index+direction;n>=0 && n<counts.length;n+=direction)
            if(!skipped[n])return n;
        return -1;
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
