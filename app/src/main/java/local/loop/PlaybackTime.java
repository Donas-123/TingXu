package local.loop;

final class PlaybackTime {
    static String format(int ms){
        int seconds=Math.max(0,ms)/1000;
        int hours=seconds/3600;
        return (hours>0?hours+":":"")+two(seconds/60%60)+":"+two(seconds%60);
    }
    private static String two(int n){return n<10?"0"+n:String.valueOf(n);}
}
