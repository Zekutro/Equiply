package equiply.structures;

import java.util.NoSuchElementException;

/**
 * A simple, student-built generic LIFO (last-in, first-out) stack.
 *
 * Implemented as a small chain of linked nodes where push/pop only ever
 * touch the top node, so both operations run in O(1) time.
 *
 *   push(value) -> places a new item on top   -> O(1)
 *   pop()       -> removes and returns the top item -> O(1)
 *   peek()      -> looks at the top item without removing it -> O(1)
 *
 * Equiply uses this stack to support a small "Undo Last Decision"
 * feature for Administrators: every time an admin approves or rejects a
 * reservation request, the previous status is pushed onto this stack;
 * clicking "Undo" pops the most recent entry and restores it.
 */
public class SimpleStack<T> {

    private static class Node<T> {
        T data;
        Node<T> next;
        Node(T data) { this.data = data; }
    }

    private Node<T> top;
    private int size;

    public int size() { return size; }

    public boolean isEmpty() { return size == 0; }

    // Places a new item on top of the stack, above whatever was there before.
    public void push(T value) {
        Node<T> newNode = new Node<>(value);
        newNode.next = top;
        top = newNode;
        size++;
    }

    // Removes and returns the item that was most recently pushed.
    public T pop() {
        if (top == null) {
            throw new NoSuchElementException("Stack is empty");
        }
        T data = top.data;
        top = top.next;
        size--;
        return data;
    }

    public T peek() {
        if (top == null) {
            throw new NoSuchElementException("Stack is empty");
        }
        return top.data;
    }

    public void clear() {
        top = null;
        size = 0;
    }
}
