package com.example.engine

enum class CodeLanguage(
    val displayName: String,
    val shortBadge: String,
    val fileName: String
) {
    PYTHON("Python", "PY", "main.py"),
    CPP("C++", "C++", "main.cpp"),
    JAVA("Java", "JAVA", "Main.java")
}

data class CodeSample(
    val id: String,
    val language: CodeLanguage,
    val title: String,
    val subtitle: String,
    val category: String,
    val code: String
)

object SampleLibrary {
    val allSamples: List<CodeSample> = listOf(
        // ==================== PYTHON ====================
        CodeSample(
            id = "py_aliasing_mutability",
            language = CodeLanguage.PYTHON,
            title = "Mutable vs Immutable Objects",
            subtitle = "See Python name bindings, shared lists, dicts & rebinding",
            category = "Object Model",
            code = """
a = [10, 20]
b = a
b.append(30)

x = 5
y = x
x = x + 10

profile = {"name": "Maya", "score": 92}
profile["score"] = 98
print("a:", a, "b:", b)
print("x:", x, "y:", y)
print("profile:", profile)
            """.trimIndent()
        ),
        CodeSample(
            id = "py_bubble_sort",
            language = CodeLanguage.PYTHON,
            title = "Bubble Sort Theatre",
            subtitle = "Watch list cells compare and swap in Python Object Space",
            category = "Algorithms",
            code = """
def bubble_sort(nums):
    n = len(nums)
    for i in range(n):
        for j in range(0, n - i - 1):
            if nums[j] > nums[j + 1]:
                nums[j], nums[j + 1] = nums[j + 1], nums[j]
    return nums

data = [14, 5, 9, 2, 11]
print("Before:", data)
sorted_data = bubble_sort(data)
print("After:", sorted_data)
            """.trimIndent()
        ),
        CodeSample(
            id = "py_factorial",
            language = CodeLanguage.PYTHON,
            title = "Recursive Factorial",
            subtitle = "Explore call stack frames pushing & unwinding",
            category = "Recursion",
            code = """
def factorial(n):
    if n <= 1:
        return 1
    sub = factorial(n - 1)
    result = n * sub
    return result

num = 4
answer = factorial(num)
print("Factorial of", num, "is", answer)
            """.trimIndent()
        ),
        CodeSample(
            id = "py_interactive",
            language = CodeLanguage.PYTHON,
            title = "Interactive Score Grader",
            subtitle = "Type live input in the console while stepping",
            category = "Interactive I/O",
            code = """
name = input("Enter student name: ")
score = int(input("Enter test score (0-100): "))

if score >= 90:
    grade = "A+"
elif score >= 80:
    grade = "B"
elif score >= 70:
    grade = "C"
else:
    grade = "Review"

print(f"Student {name} earned grade: {grade}")
            """.trimIndent()
        ),
        CodeSample(
            id = "py_heap_objects",
            language = CodeLanguage.PYTHON,
            title = "Inheritance & Objects",
            subtitle = "Inspect class instances, inheritance & attributes",
            category = "OOP & Heap",
            code = """
class Account:
    def __init__(self, owner, balance):
        self.owner = owner
        self.balance = balance

    def deposit(self, amount):
        self.balance += amount
        return self.balance

class SavingsAccount(Account):
    def add_bonus(self):
        self.balance += 25

acct = SavingsAccount("Maya", 120)
acct.deposit(45)
acct.add_bonus()
print("Owner:", acct.owner, "Balance:", acct.balance)
            """.trimIndent()
        ),

        // ==================== C++ ====================
        CodeSample(
            id = "cpp_pointers_refs",
            language = CodeLanguage.CPP,
            title = "Pointers & Pass-by-Reference",
            subtitle = "Watch pointer arrows (*p), aliases (&ref), and heap new/delete",
            category = "Memory & Pointers",
            code = """
#include <iostream>
using namespace std;

void swapRefs(int& a, int& b) {
    int temp = a;
    a = b;
    b = temp;
}

int main() {
    int x = 10, y = 25;
    int* ptr = &x;
    *ptr = 42;
    swapRefs(x, y);
    int* heapVal = new int(99);
    cout << "x=" << x << ", y=" << y << ", *heap=" << *heapVal << endl;
    delete heapVal;
    return 0;
}
            """.trimIndent()
        ),
        CodeSample(
            id = "cpp_selection_sort",
            language = CodeLanguage.CPP,
            title = "Selection Sort Array",
            subtitle = "Trace index pointers and swaps on a C++ array",
            category = "Algorithms",
            code = """
#include <iostream>
using namespace std;

int main() {
    int arr[] = {18, 7, 24, 3, 12};
    int n = 5;
    for (int i = 0; i < n - 1; i++) {
        int minIdx = i;
        for (int j = i + 1; j < n; j++) {
            if (arr[j] < arr[minIdx]) {
                minIdx = j;
            }
        }
        int tmp = arr[i];
        arr[i] = arr[minIdx];
        arr[minIdx] = tmp;
    }
    cout << "Smallest: " << arr[0] << ", Largest: " << arr[n - 1] << endl;
    return 0;
}
            """.trimIndent()
        ),
        CodeSample(
            id = "cpp_fibonacci",
            language = CodeLanguage.CPP,
            title = "Recursive Fibonacci",
            subtitle = "Visualize branching recursion on the call stack",
            category = "Recursion",
            code = """
#include <iostream>
using namespace std;

int fib(int n) {
    if (n <= 1) {
        return n;
    }
    int a = fib(n - 1);
    int b = fib(n - 2);
    return a + b;
}

int main() {
    int target = 4;
    int result = fib(target);
    cout << "fib(" << target << ") = " << result << endl;
    return 0;
}
            """.trimIndent()
        ),
        CodeSample(
            id = "cpp_interactive",
            language = CodeLanguage.CPP,
            title = "Interactive Tip Splitter",
            subtitle = "Read live numbers with cin and compute totals",
            category = "Interactive I/O",
            code = """
#include <iostream>
using namespace std;

int main() {
    double bill = 0.0;
    int people = 1;
    cout << "Enter total bill amount:" << endl;
    cin >> bill;
    cout << "Split between how many people?" << endl;
    cin >> people;
    double total = bill * 1.15;
    double each = total / people;
    cout << "Total with 15% tip: $" << total << endl;
    cout << "Each person pays: $" << each << endl;
    return 0;
}
            """.trimIndent()
        ),
        CodeSample(
            id = "cpp_struct_vector",
            language = CodeLanguage.CPP,
            title = "Struct, Vector & Switch",
            subtitle = "Track stack structs, dynamic vectors, and switch/case",
            category = "OOP & Heap",
            code = """
#include <iostream>
#include <vector>
using namespace std;

struct Hero {
    string name;
    int hp;
};

int main() {
    Hero p1("Nova", 100);
    vector<int> dmg = {15, 22, 10};
    dmg.push_back(18);
    for (int i = 0; i < dmg.size(); i++) {
        p1.hp -= dmg[i];
    }
    cout << p1.name << " remaining HP: " << p1.hp << endl;
    return 0;
}
            """.trimIndent()
        ),

        // ==================== JAVA ====================
        CodeSample(
            id = "java_oop_polymorphism",
            language = CodeLanguage.JAVA,
            title = "Polymorphism & Static Fields",
            subtitle = "See Stack refs, Heap objects, Class Static Area & overriding",
            category = "OOP & JVM",
            code = """
class Animal {
    static int count = 0;
    String name;

    Animal(String name) {
        this.name = name;
        Animal.count += 1;
    }

    String speak() {
        return "...";
    }
}

class Dog extends Animal {
    Dog(String name) {
        super(name);
    }

    String speak() {
        return "Woof!";
    }
}

public class Main {
    public static void main(String[] args) {
        Animal pet = new Dog("Rex");
        Animal buddy = pet;
        String sound = buddy.speak();
        System.out.println(pet.name + " says " + sound + " (total=" + Animal.count + ")");
    }
}
            """.trimIndent()
        ),
        CodeSample(
            id = "java_binary_search",
            language = CodeLanguage.JAVA,
            title = "Binary Search Visualizer",
            subtitle = "Follow low, mid, and high bounds narrowing in",
            category = "Algorithms",
            code = """
public class Main {
    static int binarySearch(int[] nums, int target) {
        int low = 0;
        int high = nums.length - 1;
        while (low <= high) {
            int mid = (low + high) / 2;
            if (nums[mid] == target) {
                return mid;
            } else if (nums[mid] < target) {
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return -1;
    }

    public static void main(String[] args) {
        int[] sorted = {4, 11, 19, 27, 35, 48, 62};
        int goal = 35;
        int idx = binarySearch(sorted, goal);
        System.out.println("Found " + goal + " at index " + idx);
    }
}
            """.trimIndent()
        ),
        CodeSample(
            id = "java_power_recursion",
            language = CodeLanguage.JAVA,
            title = "Recursive Power Stack",
            subtitle = "Watch Java stack frames multiply on return",
            category = "Recursion",
            code = """
public class Main {
    static int power(int base, int exp) {
        if (exp == 0) {
            return 1;
        }
        int half = power(base, exp - 1);
        return base * half;
    }

    public static void main(String[] args) {
        int ans = power(3, 4);
        System.out.println("3^4 = " + ans);
    }
}
            """.trimIndent()
        ),
        CodeSample(
            id = "java_interactive",
            language = CodeLanguage.JAVA,
            title = "Interactive Scanner Loop",
            subtitle = "Use Scanner to sum numbers from the console",
            category = "Interactive I/O",
            code = """
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        System.out.println("Enter your name:");
        String user = sc.nextLine();
        System.out.println("Enter a positive integer N:");
        int n = sc.nextInt();
        int sum = 0;
        for (int i = 1; i <= n; i++) {
            sum += i;
        }
        System.out.println("Hi " + user + "! Sum 1.." + n + " = " + sum);
    }
}
            """.trimIndent()
        ),
        CodeSample(
            id = "java_oop_counter",
            language = CodeLanguage.JAVA,
            title = "OOP Objects on Heap",
            subtitle = "Create Java objects and trace field mutations",
            category = "OOP & Heap",
            code = """
class Robot {
    String id;
    int battery;

    Robot(String id, int battery) {
        this.id = id;
        this.battery = battery;
    }

    void step(int cost) {
        this.battery -= cost;
    }
}

public class Main {
    public static void main(String[] args) {
        Robot bot = new Robot("RX-9", 100);
        bot.step(15);
        bot.step(25);
        System.out.println(bot.id + " battery: " + bot.battery + "%");
    }
}
            """.trimIndent()
        )
    )

    fun forLanguage(language: CodeLanguage): List<CodeSample> =
        allSamples.filter { it.language == language }

    fun defaultFor(language: CodeLanguage): CodeSample =
        forLanguage(language).first()
}
