package equiply.structures;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A simple, student-built generic singly linked list.
 *
 * Unlike DynamicArray, elements here are NOT stored contiguously in
 * memory. Each element lives inside its own Node, and every Node holds
 * a reference to the Node that comes after it ("next"). To reach the
 * 5th element you must walk through the first four nodes one at a time
 * - there is no direct indexing like array[4].
 *
 * Complexity summary (n = number of elements currently stored):
 *   addFirst()           -> O(1)
 *   addLast()             -> O(1) (a tail reference is kept up to date)
 *   get(index)/remove(i)  -> O(n) (must traverse from the head)
 *   removeFirst()         -> O(1)
 *   removeLast()          -> O(n) (must walk to the node before the tail)
 */
public class SinglyLinkedList<T> implements Iterable<T> {

    // A single link in the chain: one piece of data plus a reference to
    // the next link (or null if it is the last one in the list).
    private static class Node<T> {
        T data;
        Node<T> next;
        Node(T data) { this.data = data; }
    }

    private Node<T> head;
    private Node<T> tail;
    private int size;

    public int size() { return size; }

    public boolean isEmpty() { return size == 0; }

    // Inserts a new node at the very front of the list.
    public void addFirst(T value) {
        Node<T> newNode = new Node<>(value);
        newNode.next = head;
        head = newNode;
        if (tail == null) { // the list was empty before this insert
            tail = newNode;
        }
        size++;
    }

    // Inserts a new node after the current tail and moves the tail
    // reference to point to it. Keeping a tail pointer is what makes
    // addLast() O(1) instead of requiring a full traversal every time.
    public void addLast(T value) {
        Node<T> newNode = new Node<>(value);
        if (head == null) {
            head = newNode;
            tail = newNode;
        } else {
            tail.next = newNode;
            tail = newNode;
        }
        size++;
    }

    // Inserts a value at an arbitrary index by walking node-by-node from
    // the head until reaching the node just before the target position.
    public void add(int index, T value) {
        if (index < 0 || index > size) {
            throw new IndexOutOfBoundsException("Index: " + index);
        }
        if (index == 0) {
            addFirst(value);
            return;
        }
        if (index == size) {
            addLast(value);
            return;
        }
        Node<T> previous = head;
        for (int i = 0; i < index - 1; i++) {
            previous = previous.next;
        }
        Node<T> newNode = new Node<>(value);
        newNode.next = previous.next;
        previous.next = newNode;
        size++;
    }

    public T removeFirst() {
        if (head == null) {
            throw new NoSuchElementException("List is empty");
        }
        T data = head.data;
        head = head.next;
        if (head == null) { // the list just became empty
            tail = null;
        }
        size--;
        return data;
    }

    // To remove the last node of a SINGLY linked list we must first find
    // the node just before it, because there is no "previous" reference
    // to follow backwards from the tail. That traversal is what makes
    // removeLast() cost O(n), unlike addLast() which is O(1).
    public T removeLast() {
        if (head == null) {
            throw new NoSuchElementException("List is empty");
        }
        if (head == tail) {
            T data = head.data;
            head = null;
            tail = null;
            size--;
            return data;
        }
        Node<T> current = head;
        while (current.next != tail) {
            current = current.next;
        }
        T data = tail.data;
        current.next = null;
        tail = current;
        size--;
        return data;
    }

    public T remove(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index: " + index);
        }
        if (index == 0) {
            return removeFirst();
        }
        if (index == size - 1) {
            return removeLast();
        }
        Node<T> previous = head;
        for (int i = 0; i < index - 1; i++) {
            previous = previous.next;
        }
        Node<T> target = previous.next;
        previous.next = target.next;
        size--;
        return target.data;
    }

    // Removes the first node whose data equals the given value, found by
    // traversing the list one node at a time from the head.
    public boolean removeValue(T value) {
        if (head == null) {
            return false;
        }
        if (head.data == null ? value == null : head.data.equals(value)) {
            removeFirst();
            return true;
        }
        Node<T> previous = head;
        Node<T> current = head.next;
        while (current != null) {
            if (current.data == null ? value == null : current.data.equals(value)) {
                previous.next = current.next;
                if (current == tail) {
                    tail = previous;
                }
                size--;
                return true;
            }
            previous = current;
            current = current.next;
        }
        return false;
    }

    // Walks the list node-by-node, following "next" references, until it
    // reaches the requested index.
    public T get(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index: " + index);
        }
        Node<T> current = head;
        for (int i = 0; i < index; i++) {
            current = current.next;
        }
        return current.data;
    }

    public void clear() {
        head = null;
        tail = null;
        size = 0;
    }

    // Traverses every node from head to tail and copies the data into a
    // plain ArrayList, purely so JavaFX's TableView can display it.
    public ArrayList<T> toArrayList() {
        ArrayList<T> list = new ArrayList<>(size);
        Node<T> current = head;
        while (current != null) {
            list.add(current.data);
            current = current.next;
        }
        return list;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("[");
        Node<T> current = head;
        while (current != null) {
            sb.append(current.data);
            if (current.next != null) {
                sb.append(" -> ");
            }
            current = current.next;
        }
        return sb.append("]").toString();
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            private Node<T> current = head;

            @Override
            public boolean hasNext() {
                return current != null;
            }

            @Override
            public T next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                T data = current.data;
                current = current.next;
                return data;
            }
        };
    }
}
