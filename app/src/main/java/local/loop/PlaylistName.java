package local.loop;

final class PlaylistName {
    static final int MAX=255;
    static int length(String value){
        String name=value.trim();
        return name.codePointCount(0,name.length());
    }
    static boolean valid(String value){
        int size=length(value);
        return size>=1 && size<=MAX;
    }
}
