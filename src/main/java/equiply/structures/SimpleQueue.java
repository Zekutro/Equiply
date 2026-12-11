package equiply.structures;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A simple, student-built generic FIFO (first-in, first-out) queue.
 *
 * Internally this is a small chain of linked nodes with two pointers:
 * "front" (where dequeue removes from) and "rear" (where enqueue adds
 * to). Keeping both pointers means neither operation ever needs to walk
 * the whole chain, so both run in O(1) time.
 *
 *   enqueue(value) -> adds to the REAR of the line   -> O(1)
 *   dequeue()      -> removes from the FRONT of the line -> O(1)
 *   peek()         -> looks at the FRONT without removing -> O(1)
 *
 * Equiply uses this to hold reservation requests in the exact order
 * they were submitted, so an Administrator can process them strictly
 * first-come-first-served via "Process Next Request", in addition to
 * reviewing any specific request directly from the requests table.
 */
public class SimpleQueue<T> implements Iterable<T> {

    private static class Node<T> {
        T data;
        Node<T> next;
        Node(T data) { this.data = data; }
    }

    private Node<T> front;
    private Node<T> rear;
    private int size;

    public int size() { return size; }

    public boolean isEmpty() { return size == 0; }

    // Adds a new item to the back of the line.
    public void enqueue(T value) {
        Node<T> newNode = new Node<>(value);
        if (rear == null) { // queue was empty
            front = newNode;
            rear = newNode;
        } else {
            rear.next = newNode;
            rear = newNode;
        }
        size++;
    }

    // Removes and returns whichever item has been waiting the longest
    // (the item currently at the front of the line).
    public T dequeue() {
        if (front == null) {
            throw new NoSuchElementException("Queue is empty");
        }
        T data = front.data;
        front = front.next;
        if (front == null) { // the queue just became empty
            rear = null;
        }
        size--;
        return data;
    }

    // Looks at the item at the front without removing it, so callers can
    // safely check what would be processed next.
    public T peek() {
        if (front == null) {
            throw new NoSuchElementException("Queue is empty");
        }
        return front.data;
    }

    public void clear() {
        front = null;
        rear = null;
        size = 0;
    }

    // Removes the first node equal to the given value, wherever it sits
    // in the line (not just the front). Needed because a reservation can
    // leave its per-urgency-level queue when it is approved/rejected/
    // cancelled - which can happen to ANY waiting request, not only the
    // one currently at the front. Walks the chain once, relinking around
    // the removed node.   Time: O(n)
    public boolean removeValue(T value) {
        Node<T> current = front;
        Node<T> previous = null;
        while (current != null) {
            boolean matches = (current.data == null) ? value == null : current.data.equals(value);
            if (matches) {
                if (previous == null) {
                    front = current.next; // removing the front node
                } else {
                    previous.next = current.next;
                }
                if (current == rear) {
                    rear = previous; // removing the rear node
                }
                size--;
                return true;
            }
            previous = current;
            current = current.next;
        }
        return false;
    }

    // Non-destructive snapshot of the queue's current contents, front
    // first, used only for display (e.g. showing how many reservation
    // requests are still waiting to be processed).
    public ArrayList<T> toArrayList() {
        ArrayList<T> list = new ArrayList<>(size);
        Node<T> current = front;
        while (current != null) {
            list.add(current.data);
            current = current.next;
        }
        return list;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            private Node<T> current = front;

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
