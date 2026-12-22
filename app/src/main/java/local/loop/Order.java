package local.loop;
import java.util.List;

final class Order {
    // slot is the insertion boundary before removing the dragged row.
    static <T> boolean move(List<T> rows,int from,int slot){
        int to=slot>from?slot-1:slot;
        if(to==from)return false;
        T row=rows.remove(from);
        rows.add(to,row);
        return true;
    }
}
