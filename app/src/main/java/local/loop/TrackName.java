package local.loop;

final class TrackName {
    static String display(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length()-1 ? name.substring(0,dot) : name;
    }
}
