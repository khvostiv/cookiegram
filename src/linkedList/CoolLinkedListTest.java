package linkedList;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CoolLinkedListTest {
	
	public static void main(String[] args) {

    CoolLinkedList list = new CoolLinkedList();

    System.out.println("=== TEST 1: EMPTY LIST ===");

    System.out.println("Expected size: 0");
    System.out.println("Actual size:   " + list.size());


    System.out.println("\n=== TEST 2: ADD C TO FRONT ===");

    list.addToFront("C");

    System.out.println("Expected list: C");
    System.out.println("Actual list:   " + list);

    System.out.println("Expected size: 1");
    System.out.println("Actual size:   " + list.size());
//

    System.out.println("\n=== TEST 3: ADD A TO END ===");

    list.addToEnd("A");

    System.out.println("Expected list: CA");
    System.out.println("Actual list:   " + list);


    System.out.println("\n=== TEST 4: ADD B TO FRONT ===");

    list.addToFront("B");

    System.out.println("Expected list: BCA");
    System.out.println("Actual list:   " + list);


    System.out.println("\n=== TEST 5: ADD D TO END ===");

    list.addToEnd("D");

    System.out.println("Expected list: BCAD");
    System.out.println("Actual list:   " + list);


    System.out.println("\n=== TEST 6: SIZE ===");

    System.out.println("Expected size: 4");
    System.out.println("Actual size:   " + list.size());


    System.out.println("\n=== TEST 7: VALID INDEXES ===");

    System.out.println(
            "Index 0 expected B: " + list.getIndex(0));

    System.out.println(
            "Index 1 expected C: " + list.getIndex(1));

    System.out.println(
            "Index 2 expected A: " + list.getIndex(2));

    System.out.println(
            "Index 3 expected D: " + list.getIndex(3));


    System.out.println("\n=== TEST 8: INVALID INDEXES ===");

    System.out.println(
            "Index -1 expected null: "
            + list.getIndex(-1));

    System.out.println(
            "Index 4 expected null: "
            + list.getIndex(4));


    System.out.println("\n=== FINAL RESULT ===");

    System.out.println("Expected: BCAD");
    System.out.println("Actual:   " + list);
}
}
