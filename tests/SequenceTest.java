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
    public static void main(String[] args) throws Exception {
        byte[] bytes=new byte[131077];
        new java.util.Random(42).nextBytes(bytes);
        byte[] different=bytes.clone();different[65536]++;
        for(byte[] candidate:new byte[][]{bytes,different,java.util.Arrays.copyOf(bytes,131076),java.util.Arrays.copyOf(bytes,131078),new byte[0]}){
            java.io.InputStream source=new java.io.ByteArrayInputStream(candidate){
                public int read(byte[] b,int off,int len){return super.read(b,off,Math.min(13,len));}
            };
            if(LegacyCheck.identical(new java.io.ByteArrayInputStream(bytes),source)!=(candidate==bytes))
                throw new AssertionError("legacy check");
        }
        System.out.println("Legacy comparison tests passed");
        java.util.List<String> folder=new java.util.ArrayList<>(java.util.Arrays.asList("10.wav","2.wav","1.wav","3.a.wav","3.b.wav"));
        folder.sort(FolderPlan::compare);
        if(!folder.toString().equals("[1.wav, 2.wav, 3.a.wav, 3.b.wav, 10.wav]"))throw new AssertionError(folder);
        java.util.Map<String,String> subs=FolderPlan.captions(folder,new java.util.HashSet<>(java.util.Arrays.asList(
            "1.wav.vtt","1.srt","2.lrc","03_字幕.srt","10.srt","10.vtt","资料.txt")));
        if(subs.size()!=3 || !"1.wav.vtt".equals(subs.get("1.wav")) || !"2.lrc".equals(subs.get("2.wav"))
            || !"10.vtt".equals(subs.get("10.wav")))throw new AssertionError(subs);
        System.out.println("Folder ordering and caption matching passed");
        String maxName=String.join("",java.util.Collections.nCopies(254,"曲"))+"🎵";
        if(PlaylistName.valid("  ") || !PlaylistName.valid("曲") || !PlaylistName.valid(maxName)
            || PlaylistName.valid(maxName+"曲") || PlaylistName.length(maxName)!=255)
            throw new AssertionError("playlist length");
        System.out.println("Playlist name boundary tests passed");
        Subtitles gap=new Subtitles("00:00:01,000 --> 00:00:02,000\nA\n\n00:00:08,000 --> 00:00:09,000\nB");
        Subtitles lyrics=new Subtitles("[00:01]A\n[00:02]\n[00:08]B");
        for(Subtitles test:new Subtitles[]{gap,lyrics}){
            if(!test.at(7999).equals("A") || !test.at(8000).equals("B") ||
               !test.at(60000).equals("B") || !test.at(4000).equals("A") ||
               !test.at(0).isEmpty())throw new AssertionError("cue hold");
        }
        System.out.println("Subtitle gaps, last cue, seek and restart passed");
        Sequence nav=new Sequence(3,2,1,5);
        nav.skipped[1]=true;nav.skipped[2]=true;
        nav.advance();
        if(nav.neighbor(-1)!=-1 || nav.neighbor(1)!=3 || nav.round!=2)throw new AssertionError();
        nav.jump(nav.neighbor(1));
        if(nav.round!=1 || nav.neighbor(1)!=-1 || nav.neighbor(-1)!=0)throw new AssertionError();
        nav.jump(1);
        if(nav.neighbor(-1)!=0 || nav.neighbor(1)!=3)throw new AssertionError();
        nav.skipped[0]=nav.skipped[3]=true;
        if(nav.neighbor(-1)!=-1 || nav.neighbor(1)!=-1)throw new AssertionError();
        System.out.println("Previous/next, skipped tracks and boundaries passed");
        String vtt="\ufeffWEBVTT\r\nKind: captions\r\n\r\nNOTE test\r\n00:00.000 --> 00:05.000\r\nignore\r\n\r\n"+
            "STYLE\r\n::cue {color:lime}\r\n\r\ncue-01\r\n00:01.000 --> 00:02.500 align:start position:30%\r\n"+
            "<v Alice><c.blue>日本語</c>\r\n中文 &amp; &lt;A&gt;\r\n\r\n00:01:02.020 --> 00:01:03.000\r\nEnd";
        Subtitles web=new Subtitles(Subtitles.read(new java.io.ByteArrayInputStream(vtt.getBytes("UTF-8"))));
        if(!web.at(0).isEmpty() || !web.at(1000).equals("日本語\n中文 & <A>") ||
           !web.at(2500).equals(web.at(1000)) || !web.at(62019).equals(web.at(1000)) || !web.at(62020).equals("End") ||
           Subtitles.preference("x.VTT","x.mp3")<=Subtitles.preference("x.srt","x.mp3") ||
           Subtitles.preference("2.vtt","2.a.wav")>=Subtitles.preference("2.a.srt","2.a.wav"))
            throw new AssertionError("WebVTT");
        System.out.println("WebVTT parsing and priority passed");
        Subtitles s=new Subtitles("1\n00:00:01,000 --> 00:00:02,400\n日本語\n中文\n\n2\n00:00:02,000 --> 00:00:03,000\n末尾");
        if(!s.at(999).isEmpty() || !s.at(1000).equals("日本語\n中文") ||
           !s.at(2200).equals("日本語\n中文\n末尾") || !s.at(2400).equals("末尾") ||
           !s.at(3000).equals("末尾") || !s.at(1100).equals("日本語\n中文"))throw new AssertionError();
        if(!new Subtitles("[00:01.23][00:03.45]A\n[00:02]B").at(3450).equals("A"))throw new AssertionError();
        if(!new Subtitles("WEBVTT\n\n00:01.200 --> 00:02.000\n<b>A</b>").at(1500).equals("A"))throw new AssertionError();
        java.util.List<String> tracks=java.util.Arrays.asList("2.x.wav","3.y.wav","3.z.wav");
        if(Subtitles.match("02_字幕.srt",tracks)!=0 || Subtitles.match("03_字幕.srt",tracks)>=0 ||
           Subtitles.match("3.z.srt",tracks)!=2)throw new AssertionError();
        java.util.List<String> same=java.util.Arrays.asList("01.a.mp3","01.a.wav","01.b.wav","无编号.flac");
        if(Subtitles.match("01.a.WAV.vtt",same)!=1 || Subtitles.match("无编号.flac.vtt",same)!=3 ||
           Subtitles.match("01.a.vtt",same)!=-2 || Subtitles.preference("01.a.wav.vtt","01.a.wav")<=Subtitles.preference("01.a.vtt","01.a.wav"))
            throw new AssertionError("double extension");
        String wav="01.第一课　早上好-wav-示范录音.wav";
        java.util.Set<String> dir=new java.util.HashSet<>(java.util.Arrays.asList(wav,"01.其他.wav.vtt",wav+".VTT",wav+".vtt"));
        if(!(wav+".vtt").equals(Subtitles.sidecar(wav,dir)))throw new AssertionError();
        dir.remove(wav+".vtt");
        if(!(wav+".VTT").equals(Subtitles.sidecar(wav,dir)))throw new AssertionError();
        dir.remove(wav+".VTT");
        if(Subtitles.sidecar(wav,dir)!=null)throw new AssertionError();
        System.out.println("Same-directory VTT tests passed");
        for(String path:args){
            Subtitles real=new Subtitles(Subtitles.read(new java.io.FileInputStream(path)));
            if(real.lines.isEmpty())throw new AssertionError();
            System.out.println("Subtitle timing boundaries: "+real.lines.size());
        }
        System.out.println("Subtitle tests passed");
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
        Sequence original=new Sequence(2,new int[]{2,1,1});
        original.skipped[1]=true;
        if(original.visibleIndex(2)!=0 || original.visibleIndex(1)!=-1 ||
           !original.advance() || original.round!=2 || original.visibleIndex(1)!=-1 ||
           !original.advance() || original.visibleIndex(2)!=2 || original.visibleIndex(1)!=-1 ||
           original.neighbor(-1)!=0 || original.advance())throw new AssertionError();
        Sequence other=new Sequence(1,new int[]{1});
        other.jump(0);
        if(other.visibleIndex(1)!=0 || other.visibleIndex(2)!=-1 || other.neighbor(1)!=-1)
            throw new AssertionError();
        System.out.println("Independent browsing and playback positions passed");
        check("");
        check("0.1 ",1);
        check("0.1 1.1 1.2 1.3 ",1,3);
        check("0.1 0.2 1.1 2.1 2.2 ",2,1,2);
        System.out.println("4 tests passed");
    }
}
