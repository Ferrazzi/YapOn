package com.ferra.directchat;
import java.util.*;
/** Sort by actual capture time when available, otherwise import/modified time.
 * MediaStore/OEM order is not trusted. Keeps only the newest N rows in RAM. */
final class GalleryRecent {
    static final class Item {final long id,date;Item(long id,long date){this.id=id;this.date=date;}}
    private static final Comparator<Item> ORDER=Comparator.comparingLong((Item i)->i.date).thenComparingLong(i->i.id);
    private final PriorityQueue<Item> queue=new PriorityQueue<>(ORDER);private final int limit;private final long latest;
    GalleryRecent(int limit,long now){this.limit=Math.max(1,limit);latest=now+86400000;}
    private long validMillis(long v){return v>0&&v<=latest?v:0;}
    private long seconds(long v){return v>0&&v<=latest/1000?v*1000:0;}
    void add(long id,long taken,long added,long modified){
        if(id<=0)return;long date=validMillis(taken);if(date==0)date=Math.max(seconds(added),seconds(modified));
        Item item=new Item(id,date);if(queue.size()<limit)queue.add(item);else if(ORDER.compare(item,queue.peek())>0){queue.poll();queue.add(item);}
    }
    List<Long> ids(){ArrayList<Item> list=new ArrayList<>(queue);list.sort(ORDER.reversed());ArrayList<Long> ids=new ArrayList<>();for(Item i:list)ids.add(i.id);return ids;}
}
