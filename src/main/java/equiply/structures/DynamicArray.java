package equiply.structures;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A simple, student-built generic dynamic array (a from-scratch version
 * of what java.util.ArrayList does internally).
 *
 * Elements are stored inside a plain Java array (Object[]). When that
 * internal array becomes full, a brand-new, larger array is allocated
 * and every existing element is copied into it before the new element
 * is added. Implementing this ourselves (instead of just using
 * ArrayList) lets us explain exactly how resizing works during defense.
 *
 * Complexity summary (n = number of elements currently stored):
 *   add(value)          -> O(1) amortized, O(n) worst case when resizing
 *   resize (internal)   -> O(n)  every existing element must be copied
 *   get(index)/set(...) -> O(1)  direct array indexing
 *   remove(index)       -> O(n)  elements after index must shift left
 *   indexOf/contains    -> O(n)  linear search through the array
 */
public class DynamicArray<T> implements Iterable<T> {

    private static final int DEFAULT_CAPACITY = 4;

    private Object[] elements;
    private int size;

    public DynamicArray() {
        this(DEFAULT_CAPACITY);
    }

    public DynamicArray(int initialCapacity) {
        if (initialCapacity <= 0) {
            initialCapacity = DEFAULT_CAPACITY;
        }
        elements = new Object[initialCapacity];
        size = 0;
    }

    public int size() { return size; }

    public int capacity() { return elements.length; }

    public boolean isEmpty() { return size == 0; }

    // Adds a new element to the end of the array. If there is no more
    // room in the internal array, it is resized first.
    public void add(T value) {
        ensureCapacity();
        elements[size] = value;
        size++;
    }

    // When the array reaches capacity, allocate a new array with double
    // the capacity and copy the existing elements across before letting
    // go of the old array. This is what allows the structure to keep
    // growing dynamically. Because doubling happens less and less often
    // relative to the number of elements added, the *average* cost of
    // add() across many calls works out to O(1) even though any single
    // resizing call costs O(n) - this is called "amortized O(1)".
    private void ensureCapacity() {
        if (size == elements.length) {
            int newCapacity = elements.length * 2;
            Object[] newArray = new Object[newCapacity];
            for (int i = 0; i < size; i++) {
                newArray[i] = elements[i];
            }
            elements = newArray;
        }
    }

    @SuppressWarnings("unchecked")
    public T get(int index) {
        checkIndex(index);
        return (T) elements[index];
    }

    public void set(int index, T value) {
        checkIndex(index);
        elements[index] = value;
    }

    // Removes the element at the given index, then shifts every element
    // after it one position to the left so no gap is left behind.
    @SuppressWarnings("unchecked")
    public T remove(int index) {
        checkIndex(index);
        T removed = (T) elements[index];
        for (int i = index; i < size - 1; i++) {
            elements[i] = elements[i + 1];
        }
        elements[size - 1] = null; // avoid holding on to a stale reference
        size--;
        return removed;
    }

    // Finds the first occurrence of the given value using a linear
    // search, then removes it. Returns true if something was removed.
    public boolean removeValue(T value) {
        int index = indexOf(value);
        if (index == -1) {
            return false;
        }
        remove(index);
        return true;
    }

    // Linear search: walks the array from the front looking for a match.
    public int indexOf(T value) {
        for (int i = 0; i < size; i++) {
            if (elements[i] == null ? value == null : elements[i].equals(value)) {
                return i;
            }
        }
        return -1;
    }

    public boolean contains(T value) {
        return indexOf(value) != -1;
    }

    public void clear() {
        elements = new Object[DEFAULT_CAPACITY];
        size = 0;
    }

    // Converts the current contents into a plain ArrayList. JavaFX
    // controls such as TableView need an ObservableList/List to display
    // data, so this conversion is used purely for the GUI - the
    // DynamicArray itself remains the "real" storage used by DataStore.
    public ArrayList<T> toArrayList() {
        ArrayList<T> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(get(i));
        }
        return list;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index " + index + " out of bounds for size " + size);
        }
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            private int cursor = 0;

            @Override
            public boolean hasNext() {
                return cursor < size;
            }

            @Override
            @SuppressWarnings("unchecked")
            public T next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                return (T) elements[cursor++];
            }
        };
    }
}
