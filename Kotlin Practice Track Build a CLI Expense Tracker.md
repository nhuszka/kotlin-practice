# Kotlin Practice Track: Build a CLI Expense Tracker

## How to use this track

In **4 hours** you build **ledger**, a small command-line expense tracker, in four 1-hour blocks. Each block adds a feature on top of the last one, so you finish with one working, tested project.

```
$ ledger add 12.50 EUR food "Lunch"
Added #3: 12.50 EUR · food · Lunch
$ ledger list --category food
$ ledger report --month 2026-12
```

| Hour | You build | Kotlin you practise |
| --- | --- | --- |
| 1 | Domain model + in-memory service | data/value/enum classes, null safety, collection operations, extension functions |
| 2 | Validation + JSON file storage | sealed result types, exhaustive `when`, kotlinx.serialization |
| 3 | The `ledger` command + monthly report | sealed commands, destructuring, `buildString`, keeping I/O at the edges |
| 4 | Concurrent exchange-rate fetch + formatting | coroutines, `async`, `withTimeout`, `runTest`, ktlint |

**Rules:** write the code by hand, use no `!!`, and stop at the hour mark even if it isn't polished. Each block's **Done when** line is the minimum to move on.

**Setup (10 minutes, counted in hour 1):** in IntelliJ, choose New Project → Kotlin → Gradle (Kotlin DSL) → JDK 21, and name the project `ledger`. Then use this `build.gradle.kts`:

```kotlin
plugins {
    kotlin("jvm") version "2.x.x"                    // current 2.x release
    kotlin("plugin.serialization") version "2.x.x"   // same version
    application
}
repositories { mavenCentral() }
kotlin { jvmToolchain(21) }
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:<version>")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:<version>")
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:<version>")
}
tasks.test { useJUnitPlatform() }
application { mainClass.set("ledger.MainKt") }
```

## Hour 1: Domain model and service

**Build** (packages `ledger.domain` and `ledger.service`):

1. `enum class Currency(val decimals: Int)` with `EUR(2)`, `USD(2)` and `JPY(0)`.
2. `data class Money(val minor: Long, val currency: Currency)`. Store cents as a `Long`, never `Double`. Give it an `operator fun plus` that uses `require` to reject mixed currencies, plus `fun format()` → `"12.50 EUR"`, and `companion object { fun parse(text: String, currency: Currency): Money? }` that returns `null` for bad input (hint: `toBigDecimalOrNull()`).
3. `@JvmInline value class ExpenseId(val value: Long)` and `enum class Category { FOOD, TRANSPORT, HOUSING, FUN, OTHER }` with a case-insensitive `from(text): Category?` (hint: `entries.firstOrNull { }`).
4. `data class Expense(val id: ExpenseId, val amount: Money, val category: Category, val description: String, val date: LocalDate)`. Add an `init { require(description.isNotBlank()) }`.
5. `class ExpenseService(private val clock: Clock = Clock.systemDefaultZone())`, backed by a `private val` mutable map, with:
   - `fun add(amount: Money, category: Category, description: String, date: LocalDate = LocalDate.now(clock)): Expense`
   - `fun list(category: Category? = null, month: YearMonth? = null): List<Expense>`, newest first, where `null` means "don't filter"
   - `fun totalsByCategory(month: YearMonth, currency: Currency): Map<Category, Money>`
6. One extension function: `operator fun YearMonth.contains(date: LocalDate) = YearMonth.from(date) == this`, so you can write `date in month`.

**Done when** tests pass for: `Money.parse("12.50", EUR)` equals `Money(1250, EUR)`; `parse("abc", EUR)` is `null`; adding EUR to USD throws; `list(category = FOOD)` filters correctly; and `add` without a date uses a `Clock.fixed(...)`.

**Check yourself:** every property is `val`; `list` never hands out your internal map; `totalsByCategory` is a chain (`filter` → `groupBy` → `mapValues`) with no loops.

## Hour 2: Validation and JSON storage

**Build:**

1. Validation errors and results as sealed types:

```kotlin
sealed interface ValidationError {
    data class InvalidAmount(val text: String) : ValidationError
    data class UnknownCategory(val text: String) : ValidationError
    data object BlankDescription : ValidationError
}

sealed interface AddResult {
    data class Added(val expense: Expense) : AddResult
    data class Invalid(val errors: List<ValidationError>) : AddResult
}
```

2. `fun ExpenseService.addRaw(amount: String, currency: String, category: String, description: String): AddResult`. This takes raw strings, checks **all** fields and collects every error rather than stopping at the first. Hint: `buildList { if (...) add(...) }`.
3. `fun remove(id: ExpenseId): RemoveResult`, where `RemoveResult` is `Removed(expense)` or `NotFound(id)`. Return a result instead of throwing.
4. `fun ValidationError.message(): String` as a `when` with **no `else`** branch.
5. Pull the map out of the service into `interface ExpenseRepository { fun all(): List<Expense>; fun save(e: Expense); fun delete(id: ExpenseId): Expense?; fun nextId(): ExpenseId }` with two implementations: `InMemoryExpenseRepository` (for tests) and `JsonFileExpenseRepository(path: Path)`.
6. For the JSON file, add a separate `@Serializable data class ExpenseDto(val id: Long, val amountMinor: Long, val currency: String, val category: String, val description: String, val date: String)`, plus `toDto()` and `toDomain()` extension functions. Load the file with `by lazy`, treat a missing file as an empty list, and write with `Json.encodeToString(...)` and `path.writeText(...)`.

**Done when** a bad amount plus an unknown category returns `Invalid` with 2 errors; removing a missing id returns `NotFound`; and a round-trip test passes: save 2 expenses, create a **new** `JsonFileExpenseRepository` on the same file (use `@TempDir`), and read the same 2 back.

**Check yourself:** no `try/catch` for user input; `@Serializable` appears only on the DTO, never on domain classes. Then add `DescriptionTooLong` to `ValidationError` and watch the compiler point at `message()`.

## Hour 3: The command and a monthly report

**Build** (package `ledger.cli`, plus `Main.kt`):

1. The commands as a sealed hierarchy: `Add(amount, currency, category, description)`, `ListExpenses(category: Category?)`, `Report(month: YearMonth)`, `Remove(id: ExpenseId)` and `data object Help`.
2. `fun parseArgs(args: List<String>): Result<Command>`. Split `--flag value` pairs from positional arguments with a helper that returns a `Pair`, then destructure it: `val (positional, flags) = args.splitFlags()`. Branch with `when (positional.firstOrNull())`.
3. `class CommandRunner(private val service: ExpenseService)` with `fun run(cmd: Command): Output`, where `data class Output(val text: String, val exitCode: Int)`. It returns text and **does not print**, so you can test it.
4. A monthly report: total, then one line per category sorted by amount, highest first, built with `buildString { appendLine(...) }`. Include a text bar `"█".repeat(n)`. An empty month prints `"No expenses in December 2026"`.
5. `Main.kt` is the only place that prints or exits:

```kotlin
fun main(args: Array<String>) {
    val service = ExpenseService(JsonFileExpenseRepository(Path.of(System.getProperty("user.home"), ".ledger.json")))
    val output = parseArgs(args.toList()).fold(
        onSuccess = { CommandRunner(service).run(it) },
        onFailure = { Output("${it.message}\n$USAGE", exitCode = 2) },
    )
    if (output.exitCode == 0) println(output.text) else System.err.println(output.text)
    exitProcess(output.exitCode)
}
```

**Try it:** run `./gradlew installDist`, then `build/install/ledger/bin/ledger add 12.50 EUR food "Lunch"`.

**Done when** parser tests cover each command and one bad input; one `CommandRunner` test uses `InMemoryExpenseRepository` and asserts on `Output.text`; and add → list → remove works across separate runs.

**Check yourself:** `println` appears only in `Main.kt`, and the `when` over `Command` in `CommandRunner` has no `else`.

## Hour 4: Coroutines and formatting

**Goal:** `ledger report --month 2026-12 --in EUR` converts USD and JPY expenses using exchange rates fetched **concurrently**, with a timeout and a cached fallback.

**Build** (package `ledger.fx`):

1. `fun interface RateProvider { suspend fun rate(from: Currency, to: Currency): BigDecimal }`
2. `class FakeRateProvider(private val latency: Duration, private val rates: Map<Currency, BigDecimal>)`. It calls `delay(latency)` and then returns the rate, so no network is needed.
3. `class RateService(private val provider: RateProvider)` that fetches every rate at the same time:

```kotlin
private val cache = mutableMapOf<Currency, BigDecimal>()

suspend fun ratesTo(target: Currency, from: Set<Currency>): Map<Currency, BigDecimal> =
    coroutineScope {
        from.filter { it != target }
            .map { c -> async { c to fetch(c, target) } }
            .awaitAll()
            .toMap() + (target to BigDecimal.ONE)
    }
```

4. `private suspend fun fetch(...)`: wrap the call in `withTimeout(2.seconds)`. On `TimeoutCancellationException`, return the cached rate, or throw an exception naming the currency if there isn't one. Store every successful rate in the cache. Never catch `CancellationException` in general.
5. `fun Money.convert(to: Currency, rate: BigDecimal): Money` with `RoundingMode.HALF_EVEN`.
6. In `main`, wrap only the report path in `runBlocking { ... }`.
7. Last 10 minutes: add the ktlint Gradle plugin (`org.jlleitschuh.gradle.ktlint`), run `./gradlew ktlintFormat` and read what it changed.

**Done when** these pass with `runTest`, which uses virtual time so the tests run instantly:

- 3 currencies with 1 second of fake latency each finish at `currentTime == 1000`, not 3000. That proves they ran concurrently.
- A provider that never answers (`awaitCancellation()`) times out and returns the cached rate.

**Check yourself:** no `GlobalScope`, no `Thread.sleep`, and `runBlocking` appears only in `main`.

## After the 4 hours

**Final check** on the whole project:

- [ ] No `!!`, and nullable values are handled with `?.`, `?:` or smart casts
- [ ] Every `when` over a sealed type has no `else`
- [ ] Expected failures are sealed results, and `require` or `check` are used only for bugs
- [ ] I/O (console, file) happens only in `Main.kt` and the JSON repository
- [ ] `./gradlew test ktlintCheck` is green

**What to learn next**, in order of how often it comes up at work: MockK for mocks, detekt for static analysis, and then the same service as a REST API in Ktor or Spring Boot (with `plugin.spring` and `jackson-module-kotlin`).

**Getting reviewed:** after each hour, paste your main file into the chat and I'll review it against that hour's **Check yourself** line.
