package equiply.test;

import equiply.structures.DynamicArray;
import equiply.structures.SimpleQueue;
import equiply.structures.SimpleStack;
import equiply.structures.SinglyLinkedList;

/**
 * Simple, runnable demonstration/test class for the four custom data
 * structures in equiply.structures. No JUnit is configured for this
 * project (see README), so this class uses plain println-based checks:
 * run it directly (it has a main method) and read PASS/FAIL in the
 * console output.
 *
 * This directly covers Part 13 (edge cases) and Part 21 (demonstration)
 * of the course requirements.
 */
public class DataStructureDemoTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    public static void run() {
        System.out.println("==== DynamicArray ====");
        testDynamicArrayAddAndResize();
        testDynamicArrayRemove();
        testDynamicArrayInvalidIndex();

        System.out.println("\n==== SinglyLinkedList ====");
        testLinkedListInsertions();
        testLinkedListRemovals();
        testLinkedListEmptyAndInvalidIndex();

        System.out.println("\n==== SimpleQueue ====");
        testQueueFifoOrder();
        testQueueEmptyBehavior();

        System.out.println("\n==== SimpleStack ====");
        testStackLifoOrder();
        testStackEmptyBehavior();
    }

    // ---------------------- DynamicArray ----------------------

    private static void testDynamicArrayAddAndResize() {
        // Start with a tiny capacity so we can actually observe a resize happening.
        DynamicArray<String> array = new DynamicArray<>(2);
        check("starts empty", array.isEmpty());
        check("starts with capacity 2", array.capacity() == 2);

        array.add("A");
        array.add("B");
        check("size is 2 after two adds", array.size() == 2);
        check("capacity is still 2 (not full yet triggers resize on NEXT add)", array.capacity() == 2);

        array.add("C"); // this add should trigger a resize (2 -> 4)
        check("capacity doubled to 4 after the 3rd add", array.capacity() == 4);
        check("size is 3 after resize", array.size() == 3);
        check("element 0 is still A after resize (copy preserved order)", array.get(0).equals("A"));
        check("element 2 is C", array.get(2).equals("C"));
    }

    private static void testDynamicArrayRemove() {
        DynamicArray<Integer> array = new DynamicArray<>();
        array.add(10);
        array.add(20);
        array.add(30);

        array.remove(1); // remove the middle element (20)
        check("size shrinks to 2 after removing middle element", array.size() == 2);
        check("remaining elements shifted left correctly", array.get(0) == 10 && array.get(1) == 30);

        array.remove(0); // remove the first element
        check("removing first element leaves only the last", array.size() == 1 && array.get(0) == 30);

        array.remove(0); // remove the last remaining element
        check("array is empty after removing the last element", array.isEmpty());
    }

    private static void testDynamicArrayInvalidIndex() {
        DynamicArray<String> array = new DynamicArray<>();
        array.add("only-item");
        boolean threw = false;
        try {
            array.get(5);
        } catch (IndexOutOfBoundsException ex) {
            threw = true;
        }
        check("get() with an invalid index throws IndexOutOfBoundsException", threw);
    }

    // ---------------------- SinglyLinkedList ----------------------

    private static void testLinkedListInsertions() {
        SinglyLinkedList<String> list = new SinglyLinkedList<>();
        check("new list is empty", list.isEmpty());

        list.addLast("B");
        list.addFirst("A");
        list.addLast("D");
        list.add(2, "C"); // insert C in the middle: A, B, C, D

        check("size is 4 after four inserts", list.size() == 4);
        check("order is A,B,C,D", list.get(0).equals("A") && list.get(1).equals("B")
                && list.get(2).equals("C") && list.get(3).equals("D"));
    }

    private static void testLinkedListRemovals() {
        SinglyLinkedList<String> list = new SinglyLinkedList<>();
        list.addLast("A");
        list.addLast("B");
        list.addLast("C");

        String removedMiddle = list.remove(1); // remove "B"
        check("removeValue returned B", removedMiddle.equals("B"));
        check("A -> C remains after removing the middle element", list.toString().equals("[A -> C]"));

        list.removeFirst();
        check("only C remains after removeFirst", list.size() == 1 && list.get(0).equals("C"));

        list.removeLast();
        check("list is empty after removing the last remaining node", list.isEmpty());
    }

    private static void testLinkedListEmptyAndInvalidIndex() {
        SinglyLinkedList<String> list = new SinglyLinkedList<>();
        boolean threwOnEmptyRemove = false;
        try {
            list.removeFirst();
        } catch (Exception ex) {
            threwOnEmptyRemove = true;
        }
        check("removeFirst() on an empty list throws", threwOnEmptyRemove);

        list.addLast("only");
        boolean threwOnBadIndex = false;
        try {
            list.get(9);
        } catch (IndexOutOfBoundsException ex) {
            threwOnBadIndex = true;
        }
        check("get() with an invalid index throws IndexOutOfBoundsException", threwOnBadIndex);
    }

    // ---------------------- SimpleQueue ----------------------

    private static void testQueueFifoOrder() {
        SimpleQueue<String> queue = new SimpleQueue<>();
        queue.enqueue("A");
        queue.enqueue("B");
        queue.enqueue("C");
        check("queue size is 3 after three enqueues", queue.size() == 3);
        check("peek shows A (the first item enqueued)", queue.peek().equals("A"));

        String first = queue.dequeue();
        check("dequeue returns A first (FIFO order)", first.equals("A"));
        check("size is 2 after one dequeue", queue.size() == 2);

        check("dequeue returns B next", queue.dequeue().equals("B"));
        check("dequeue returns C last", queue.dequeue().equals("C"));
        check("queue is empty after dequeuing everything", queue.isEmpty());
    }

    private static void testQueueEmptyBehavior() {
        SimpleQueue<String> queue = new SimpleQueue<>();
        boolean threwOnDequeue = false;
        try {
            queue.dequeue();
        } catch (Exception ex) {
            threwOnDequeue = true;
        }
        check("dequeue() on an empty queue throws", threwOnDequeue);

        boolean threwOnPeek = false;
        try {
            queue.peek();
        } catch (Exception ex) {
            threwOnPeek = true;
        }
        check("peek() on an empty queue throws", threwOnPeek);
    }

    // ---------------------- SimpleStack ----------------------

    private static void testStackLifoOrder() {
        SimpleStack<String> stack = new SimpleStack<>();
        stack.push("A");
        stack.push("B");
        stack.push("C");
        check("stack size is 3 after three pushes", stack.size() == 3);
        check("peek shows C (the most recently pushed item)", stack.peek().equals("C"));

        check("pop returns C first (LIFO order)", stack.pop().equals("C"));
        check("pop returns B next", stack.pop().equals("B"));
        check("pop returns A last", stack.pop().equals("A"));
        check("stack is empty after popping everything", stack.isEmpty());
    }

    private static void testStackEmptyBehavior() {
        SimpleStack<String> stack = new SimpleStack<>();
        boolean threw = false;
        try {
            stack.pop();
        } catch (Exception ex) {
            threw = true;
        }
        check("pop() on an empty stack throws", threw);
    }

    // ---------------------- tiny assertion helper ----------------------

    private static void check(String description, boolean condition) {
        TestSupport.check(description, condition);
    }
}
