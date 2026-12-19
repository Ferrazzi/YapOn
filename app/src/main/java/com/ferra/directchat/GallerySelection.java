package com.ferra.directchat;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
/** Ordered, bounded in-memory selection; no transfer is performed by toggling. */
final class GallerySelection<T> {
    private final LinkedHashSet<T> items=new LinkedHashSet<>();
    private final int limit;
    GallerySelection(int limit){if(limit<1)throw new IllegalArgumentException();this.limit=limit;}
    boolean toggle(T value){if(value==null)return false;if(items.remove(value))return true;if(items.size()>=limit)return false;return items.add(value);}
    boolean contains(T value){return items.contains(value);}
    int size(){return items.size();}
    boolean isEmpty(){return items.isEmpty();}
    int ordinal(T value){int i=0;for(T item:items){i++;if(item.equals(value))return i;}return 0;}
    List<T> snapshot(){return new ArrayList<>(items);}
    void clear(){items.clear();}
}
