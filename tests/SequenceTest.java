package local.loop;
class SequenceTest {
    static void check(String expected, int... counts) {
        Sequence s = new Sequence(counts);
        String actual = "";
        while (s.index < counts.length) {
            actual += s.index + "." + s.round + " ";
            if (!s.advance()) break;
        }
        if (!actual.equals(expected) || s.advance()) throw new AssertionError(actual);
    }
    public static void main(String[] args) {
        for(String[] pair:new String[][]{{"第一课.mp3","第一课"},{"A.02.WAV","A.02"},
            {"音乐","音乐"},{".hidden",".hidden"},{"A.","A."}})
            if(!TrackName.display(pair[0]).equals(pair[1])) throw new AssertionError(pair[0]);
        System.out.println("5 filename cases passed");
        Sequence queue=new Sequence(2,1,3,1,1,2);
        for(int i:new int[]{0,2,3,5})queue.skipped[i]=true;
        int first=Sequence.nextPlayable(queue.skipped,0);
        if(first!=1)throw new AssertionError();
        queue.jump(first);
        if(!queue.advance() || queue.index!=4 || queue.advance())throw new AssertionError();
        queue.jump(2);
        if(!queue.advance() || queue.round!=2 || !queue.advance() || queue.round!=3
            || !queue.advance() || queue.index!=4 || !queue.skipped[2])throw new AssertionError();
        java.util.Arrays.fill(queue.skipped,true);
        if(Sequence.nextPlayable(queue.skipped,0)!=6)throw new AssertionError();
        queue.jump(0);
        if(!queue.advance() || queue.round!=2 || queue.advance())throw new AssertionError();
        System.out.println("Automatic skips and manual playback passed");
        Sequence skip=new Sequence(1,3,1);
        skip.jump(1);
        if(skip.index!=1 || skip.round!=1)throw new AssertionError();
        skip.advance();
        skip.jump(1);
        if(skip.round!=1 || !skip.advance() || skip.round!=2 || !skip.advance()
            || skip.round!=3 || !skip.advance() || skip.index!=2 || skip.advance())
            throw new AssertionError();
        skip.jump(2);
        if(skip.advance())throw new AssertionError();
        skip.jump(0);
        if(!skip.advance() || skip.index!=1 || skip.round!=1)throw new AssertionError();
        System.out.println("Jump, restart, last track and backward tests passed");
        int[] times={0,59999,60000,3599999,3600000,3723000};
        String[] labels={"00:00","00:59","01:00","59:59","1:00:00","1:02:03"};
        for(int i=0;i<times.length;i++)
            if(!PlaybackTime.format(times[i]).equals(labels[i]))throw new AssertionError(times[i]);
        System.out.println("6 timestamp cases passed");
        for(int from=0;from<5;from++)for(int slot=0;slot<=5;slot++){
            java.util.List<Integer> rows=new java.util.ArrayList<>(java.util.Arrays.asList(0,1,2,3,4));
            String expected="";
            for(int i=0;i<=5;i++){
                if(i==slot)expected+=from;
                if(i<5 && i!=from)expected+=i;
            }
            Order.move(rows,from,slot);
            String actual="";
            for(int n:rows)actual+=n;
            if(!expected.equals(actual))throw new AssertionError(actual);
        }
        System.out.println("30 reorder cases passed");
        check("");
        check("0.1 ",1);
        check("0.1 1.1 1.2 1.3 ",1,3);
        check("0.1 0.2 1.1 2.1 2.2 ",2,1,2);
        System.out.println("4 tests passed");
    }
}
