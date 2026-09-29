

package linkedList;

public class CoolLinkedList {

	private static class Node {
		String payload;
		Node next;
		
		Node(String payload) {
			this.payload = payload;
			this.next = null;
		}
	}

	private Node head;
	private int size;
	
	public int size( ) {
		return size;
	}
	
	public void addToFront(String value) {
		Node newNode = new Node(value);
		newNode.next = head;
		head = newNode;
		size++;
	}
	
	public void addToEnd(String value) {
		
		Node newNode = new Node(value);
		if (head == null) {
			head = newNode;
		} else {
			Node current = head;
			
			while (current.next != null) {
				current = current.next;
			}
			current.next = newNode;
		}
		size++;
	}
	
	public String getIndex(int index) {
		if (index < 0 || index >= size) {
			return null;
		}
		Node current =head;
		
		for (int i=0; i <index; i++) {
			current = current.next;
		}
		return current.payload;
	}
	
	@Override
	public String toString() {
		String result = "";
		Node current = head;
		
		while(current!=null) {
			result = result + current.payload;
			current = current.next;
			
		}
		return result;
	}
}








