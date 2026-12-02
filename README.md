# Kotlin for Java Developers: A Fast Track to Production

A crash course for people who know Java (through 21) and have never written Kotlin.

Kotlin compiles to the same JVM bytecode, works with the same libraries and runs on the same runtime. What changes is how the code is written and a few defaults. The fast route: map what you already know, learn the handful of ideas that are actually new, then learn the mistakes that cause trouble in production.

## Contents

0. [Setup](#0-setup-15-minutes)
1. [The direct translations](#1-the-direct-translations-what-you-already-know)
2. [The six ideas that are actually new](#2-the-six-ideas-that-are-actually-new)
3. [Production pitfalls](#3-production-pitfalls-what-code-reviewers-flag)
4. [A two-week plan](#4-a-two-week-plan-about-an-hour-a-day)
5. [First exercise](#5-first-exercise)

---

## 0. Setup (15 minutes)

- **IntelliJ IDEA**, since Kotlin comes from JetBrains. Two features will speed up your learning:
    - **Paste Java into a `.kt` file.** IntelliJ offers to convert it. Convert your own Java this way, then make it more idiomatic by hand.
    - **Tools → Kotlin → Show Kotlin Bytecode → Decompile** shows the Java equivalent of any Kotlin code. When you're unsure what something does, this answers it.
- Use Gradle with the Kotlin DSL (`build.gradle.kts`):

```kotlin
plugins {
    kotlin("jvm") version "2.x.x"   // use the current 2.x release
    application
}
kotlin { jvmToolchain(21) }
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:<version>")
    testImplementation(kotlin("test"))   // JUnit 5 underneath
}
tasks.test { useJUnitPlatform() }
application { mainClass.set("MainKt") }  // top-level main in Main.kt
```

---

## 1. The direct translations (what you already know)

| Java | Kotlin |
|---|---|
| `final String s = "a";` | `val s = "a"` (type inferred) |
| `int n = 0; n++;` | `var n = 0; n++` |
| `public static void main(String[] a)` | `fun main() { }` (top-level, no class needed) |
| `String greet(String name) { return "Hi " + name; }` | `fun greet(name: String) = "Hi $name"` |
| `record Point(int x, int y)` | `data class Point(val x: Int, val y: Int)` |
| `sealed interface Shape permits ...` | `sealed interface Shape` (subtypes in the same package/module) |
| `switch` pattern matching | `when` |
| `obj instanceof Foo f` | `if (obj is Foo) obj.fooMethod()` (smart cast) |
| `List.of(1,2)` | `listOf(1, 2)` |
| `new ArrayList<>()` | `mutableListOf()` |
| `static` members | `companion object { }` or top-level functions |
| Singleton | `object Config { }` |
| `x -> x * 2` | `{ x -> x * 2 }` or `{ it * 2 }` |
| `stream().filter().map().toList()` | `.filter { }.map { }` (straight on collections) |
| `try-with-resources` | `resource.use { }` |
| `var` (Java 10) | Same idea, but `val` is the default you should reach for |
| `Optional<T>` | `T?` (nullable type) |

**Defaults that are reversed from Java:**

- Classes and methods are **`final` by default**. Write `open` to allow subclassing.
- Visibility is **`public` by default**. There's also `internal`, which means visible within the module.
- **There are no checked exceptions.** You can throw anything without declaring it.
- `==` calls `equals()`. Use `===` for reference identity.

---

## 2. The six ideas that are actually new

### 2.1 Null safety is part of the type system

```kotlin
val a: String = "x"      // can never be null
val b: String? = null    // can be null

b.length                 // compile error
b?.length                // Int? : null if b is null
b?.length ?: 0           // Elvis: default value
b!!.length               // "trust me": throws NPE if null (a code smell in production)

fun findUser(id: Long): User? = repo.find(id)
val user = findUser(1) ?: throw NotFoundException("user 1")
// after this line, `user` is non-null (smart cast)
```

> **Production rule:** treat `!!` as a bug unless you can explain why it's safe. In most codebases, `?:`, `?.let { }` or early returns cover nearly every case.

**Platform types:** values coming from Java show up as `String!`, meaning "unknown nullability." Kotlin trusts you here, so this is where NPEs get back in. Add an explicit type at the boundary: `val name: String? = javaObj.getName()`.

### 2.2 Almost everything is an expression

```kotlin
val label = if (score > 90) "A" else "B"

val price = when (customer) {
    is Vip -> base * 0.8
    is Regular -> base
    null -> error("no customer")
}

val n = try { s.toInt() } catch (e: NumberFormatException) { 0 }
```

### 2.3 Sealed types + `when` = exhaustive domain modeling

This is how most domain code and error handling looks in idiomatic Kotlin:

```kotlin
sealed interface PaymentResult {
    data class Success(val txId: String) : PaymentResult
    data class Declined(val reason: String) : PaymentResult
    data object Timeout : PaymentResult
}

fun handle(r: PaymentResult): String = when (r) {
    is PaymentResult.Success -> "ok ${r.txId}"
    is PaymentResult.Declined -> "declined: ${r.reason}"
    PaymentResult.Timeout -> "retry"
}   // no `else`: add a new subtype and this stops compiling
```

### 2.4 Classes without the boilerplate

```kotlin
class OrderService(
    private val repo: OrderRepository,            // constructor + field in one line
    private val clock: Clock = Clock.systemUTC(), // default argument
) {
    fun create(items: List<Item>, note: String? = null): Order { ... }
}

service.create(items = cart, note = "gift")    // named arguments: no builders needed
val updated = order.copy(status = Status.PAID) // data class copy: immutable updates
```

Default parameters and named arguments replace most of the builder pattern and telescoping constructors.

### 2.5 Extension functions and scope functions

```kotlin
fun String.toSlug() = lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
"Hello World!".toSlug()   // "hello-world"
```

Under the hood, these are static utility methods with nicer call syntax. They're resolved statically, so they aren't polymorphic.

Scope functions show up everywhere. You need to recognize them, but don't overuse them:

- `x?.let { ... }`: "if not null, do this with it"
- `Foo().apply { a = 1; b = 2 }`: configure an object, returns the object
- `x.also { log.info("got $it") }`: side effect, returns `x`
- `run` / `with`: less common, avoid while you're learning

### 2.6 Coroutines (the biggest real difference)

```kotlin
suspend fun loadDashboard(userId: Long): Dashboard = coroutineScope {
    val profile = async { profileClient.get(userId) }   // runs concurrently
    val orders  = async { orderClient.list(userId) }
    Dashboard(profile.await(), orders.await())
}   // if one fails, the other is cancelled automatically: structured concurrency
```

- `suspend` means "this function can pause without blocking a thread."
- **Coming from Java 21:** virtual threads also make blocking cheap. Coroutines add **structured concurrency, cancellation and `Flow`** (async streams). They're the standard in Ktor, Android and Spring WebFlux. With Spring MVC on virtual threads, plain blocking Kotlin code is fine, so you don't *have* to use coroutines.
- Never use `GlobalScope`, and don't call `runBlocking` inside request handlers.

---

## 3. Production pitfalls (what code reviewers flag)

1. **Spring + Kotlin:** add the `kotlin("plugin.spring")` plugin. Spring proxies need non-final classes, and this plugin opens them automatically. For JPA, add `kotlin("plugin.jpa")` too, which generates no-arg constructors.
2. **Don't use `data class` for JPA entities.** The generated `equals`/`hashCode` and lazy loading cause bugs. Use a plain `class`.
3. **Jackson:** add `jackson-module-kotlin`, or deserialization breaks on default and non-null parameters. Outside Spring, `kotlinx.serialization` is the Kotlin-native choice.
4. **`lateinit var`** is for framework-injected fields and test setup. Elsewhere, use constructor injection with `val`.
5. **Read-only isn't immutable:** a `List<T>` you receive might be a `MutableList` under the hood. Make defensive copies at API boundaries if it matters.
6. **Java interop:** use `@JvmStatic`, `@JvmOverloads` and `@JvmField` when Java code calls your Kotlin code.
7. **Tooling:** **ktlint** for formatting and **detekt** for static analysis. Add both from day one.
8. **Testing:** JUnit 5 works as-is. Most teams add **MockK** instead of Mockito, because Mockito struggles with final classes and `suspend` functions. Kotest is optional.
9. **Logging:** `private val log = LoggerFactory.getLogger(javaClass)` works, or use the `kotlin-logging` wrapper.

---

## 4. A two-week plan (about an hour a day)

| Days | Focus | Build |
|---|---|---|
| 1–2 | Syntax, null safety, `when`, collections | Do 15–20 [Kotlin Koans](https://play.kotlinlang.org/koans) (in-browser exercises) |
| 3–4 | Classes, data/sealed, extensions | Convert a small Java project of yours, then rewrite it to be idiomatic |
| 5–6 | Collections API in depth: `groupBy`, `associateBy`, `fold`, `partition`, sequences | A CSV report generator |
| 7–9 | Coroutines + `Flow` | A concurrent HTTP fetcher with timeouts and cancellation |
| 10–13 | A real service: **Spring Boot (Kotlin)** or **Ktor** | REST API + DB + tests (MockK) + ktlint/detekt + Dockerfile |
| 14 | Review | Go through the pitfalls list above against your own code |

**References:**

- [Kotlin docs](https://kotlinlang.org/docs/home.html), especially "Kotlin for Java developers" and the coroutines guide
- [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html)

---

## 5. First exercise

Turn this Java into idiomatic Kotlin. Don't use the IDE converter on the first attempt.

```java
public class Inventory {
    private final Map<String, Integer> stock = new HashMap<>();

    public void add(String sku, int qty) {
        if (qty <= 0) throw new IllegalArgumentException("qty must be positive");
        stock.merge(sku, qty, Integer::sum);
    }

    public Optional<Integer> get(String sku) {
        return Optional.ofNullable(stock.get(sku));
    }

    public List<String> lowStock(int threshold) {
        return stock.entrySet().stream()
            .filter(e -> e.getValue() < threshold)
            .map(Map.Entry::getKey)
            .sorted()
            .collect(Collectors.toList());
    }
}
```

**Hints:** `require(...)`, `Int?` instead of `Optional`, `getOrDefault`/`+`, and `filterValues`.
