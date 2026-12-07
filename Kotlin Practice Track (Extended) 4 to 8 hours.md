# Kotlin Practice Track (Extended): 4 to 8 hours

## How to use this track

You build **ledger**, a command-line expense tracker, in 4 blocks. Each block has a **core hour**, which is required and identical to the 4-hour track. It also has an optional **extension hour** that deepens the same feature. Whichever path you take, the project is complete and every test passes at the end of each hour. So you can do 4 hours (core only), 8 hours (everything), or anything in between, such as extending only blocks 3 and 4.

```
$ ledger add 12.50 EUR food "Lunch" --date 2026-12-04
$ ledger list --category food --month 2026-12
$ ledger report --month 2026-12 --in EUR
$ ledger remove 3
```

| Block | Core hour (required) | Extension hour (optional) |
| --- | --- | --- |
| 1 | Domain model + in-memory service | Richer filters, generic helpers, more tests |
| 2 | Validation + JSON storage | Full validation, atomic writes, one test suite for both repositories |
| 3 | The `ledger` command + basic report | Report with % share, month-over-month change, trends |
| 4 | Concurrent rate fetch + ktlint | Retries, real HTTP, `Flow`, detekt, MockK, CI |

**Rules**

1. Write the code by hand, with no `!!`.
2. Finish the core hour before starting its extension, and run `./gradlew test` before moving on.
3. Commit after each hour (`git commit -m "block 2 core"`). If an extension runs long, you can go back to that commit and still have a working project.

**Setup (10 minutes, counted in block 1):** in IntelliJ, choose New Project → Kotlin → Gradle (Kotlin DSL) → JDK 21, and name the project `ledger`. Then use this `build.gradle.kts`:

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

## Block 1: Domain and service

### Core hour

**Build** (packages `ledger.domain` and `ledger.service`):

1. `enum class Currency(val decimals: Int)` with `EUR(2)`, `USD(2)` and `JPY(0)`.
2. `data class Money(val minor: Long, val currency: Currency)`. Store cents as a `Long`, never `Double`. Give it an `operator fun plus` that uses `require` to reject mixed currencies, plus `fun format()` → `"12.50 EUR"`, and `companion object { fun parse(text: String, currency: Currency): Money? }` that returns `null` for bad input (hint: `toBigDecimalOrNull()`).
3. `@JvmInline value class ExpenseId(val value: Long)` and `enum class Category { FOOD, TRANSPORT, HOUSING, FUN, OTHER }` with a case-insensitive `from(text): Category?` (hint: `entries.firstOrNull { }`).
4. `data class Expense(val id: ExpenseId, val amount: Money, val category: Category, val description: String, val date: LocalDate)`. Add an `init { require(description.isNotBlank()) }`.
5. `class ExpenseService(private val clock: Clock = Clock.systemDefaultZone())`, backed by a `private val` mutable map, with:
   - `fun add(amount: Money, category: Category, description: String, date: LocalDate = LocalDate.now(clock)): Expense`
   - `fun list(category: Category? = null, month: YearMonth? = null): List<Expense>`, newest first
   - `fun totalsByCategory(month: YearMonth, currency: Currency): Map<Category, Money>`
6. `operator fun YearMonth.contains(date: LocalDate) = YearMonth.from(date) == this`, so you can write `date in month`.

**Done when** tests pass for: `Money.parse("12.50", EUR)` equals `Money(1250, EUR)`; `parse("abc", EUR)` is `null`; adding EUR to USD throws; `list(category = FOOD)` filters; and `add` without a date uses a `Clock.fixed(...)`.

**Check yourself:** every property is `val`, the map is never handed out, and `totalsByCategory` is a chain (`filter` → `groupBy` → `mapValues`) with no loops.

### Extension hour (optional)

**Goal:** a stricter domain and a filter that can grow without changing the method signature. **Adds:** `compareTo` operators, data classes as parameter objects, generic extension functions, `fold`, `maxByOrNull`.

1. `Money`: add `operator fun compareTo(other: Money): Int`, so `a > b` works, also same-currency only. Make `parse` reject too many decimals (`"1.234"` for EUR, `"5.5"` for JPY) using `scale()` and `currency.decimals`. `format()` should use `decimals` too, with no special-case `if` for JPY.
2. Replace the `list` parameters with a parameter object: `data class ExpenseFilter(val category: Category? = null, val month: YearMonth? = null, val minAmount: Money? = null)`, plus `fun ExpenseFilter.matches(e: Expense): Boolean` and `fun list(filter: ExpenseFilter = ExpenseFilter())`. Call sites become `list(ExpenseFilter(category = FOOD))`.
3. Add `fun Iterable<Money>.sum(currency: Currency): Money` with `fold`, which returns zero for an empty list, and use it in `totalsByCategory`.
4. Add `fun ExpenseService.largest(month: YearMonth): Expense?` with `maxByOrNull`.
5. Validate in `Expense.init`: the amount must be greater than zero and the description at most 200 characters.

**Done when** the new tests pass for `minAmount` filtering, the decimal rules (JPY included), an empty-list `sum`, and `largest` on an empty month returning `null`. The core tests still pass after updating `list` call sites.

**Check yourself:** `matches` uses `(x == null || ...)` checks with no `!!`, and a new filter field means changing only `ExpenseFilter` and `matches`.

## Block 2: Validation and storage

### Core hour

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

2. `fun ExpenseService.addRaw(amount: String, currency: String, category: String, description: String): AddResult`. Check **all** fields and collect every error rather than stopping at the first. Hint: `buildList { if (...) add(...) }`.
3. `fun remove(id: ExpenseId): RemoveResult`, where `RemoveResult` is `Removed(expense)` or `NotFound(id)`.
4. `fun ValidationError.message(): String` as a `when` with **no `else`** branch.
5. Pull the map out into `interface ExpenseRepository { fun all(): List<Expense>; fun save(e: Expense); fun delete(id: ExpenseId): Expense?; fun nextId(): ExpenseId }`, with `InMemoryExpenseRepository` and `JsonFileExpenseRepository(path: Path)`.
6. Add a separate `@Serializable data class ExpenseDto(val id: Long, val amountMinor: Long, val currency: String, val category: String, val description: String, val date: String)`, plus `toDto()` and `toDomain()` extension functions. Load with `by lazy`, treat a missing file as an empty list, and save with `Json.encodeToString(...)` and `path.writeText(...)`.

**Done when** a bad amount plus an unknown category returns `Invalid` with 2 errors; a missing id returns `NotFound`; and a round-trip test passes: save 2 expenses, create a **new** repository on the same file (`@TempDir`), and read the same 2 back.

**Check yourself:** no `try/catch` for user input, and `@Serializable` appears only on the DTO.

### Extension hour (optional)

**Goal:** validation that covers dates, and storage that can't corrupt your data. **Adds:** `runCatching`, `check`, atomic file moves, environment config, abstract test classes.

1. More validation: add `InvalidDate(text)`, `FutureDate(date)` (compared with the injected clock) and `DescriptionTooLong(length)`. `addRaw` gains a `date: String?` parameter. Parse it with `runCatching { LocalDate.parse(it) }.getOrNull()`. Adding the new subtypes should make the compiler point at `message()`.
2. Invariants: in `save`, `check(...)` that the id isn't already used for a different expense. That would be a bug, so it throws rather than returning a result.
3. Atomic writes: write to `path.resolveSibling("${path.fileName}.tmp")`, then `Files.move(tmp, path, ATOMIC_MOVE, REPLACE_EXISTING)`. A crash can then never leave a half-written file.
4. A corrupt file (`"{not json"`) throws an exception whose message includes the file path.
5. The file location comes from the `LEDGER_FILE` environment variable, falling back to `~/.ledger/expenses.json`: `System.getenv("LEDGER_FILE")?.let(Path::of) ?: default`.
6. One shared test suite: `abstract class ExpenseRepositoryContract { abstract fun createRepo(): ExpenseRepository; @Test fun ... }`, with one subclass per implementation. Every test then runs against both.

**Done when** a future date returns `FutureDate`; the corrupt-file test passes; and the contract suite is green for both repositories.

**Check yourself:** `runCatching` wraps only the third-party parse call; `require` covers arguments, `check` covers state, and sealed results cover user errors.

## Block 3: Command and reports

### Core hour

**Build** (package `ledger.cli`, plus `Main.kt`):

1. The commands as a sealed hierarchy: `Add(amount, currency, category, description)`, `ListExpenses(category: Category?)`, `Report(month: YearMonth)`, `Remove(id: ExpenseId)` and `data object Help`. If you did the block 1 extension, `ListExpenses` holds an `ExpenseFilter` instead.
2. `fun parseArgs(args: List<String>): Result<Command>`. Split `--flag value` pairs from positional arguments with a helper that returns a `Pair`, then destructure it: `val (positional, flags) = args.splitFlags()`. Branch with `when (positional.firstOrNull())`.
3. `class CommandRunner(private val service: ExpenseService)` with `fun run(cmd: Command): Output`, where `data class Output(val text: String, val exitCode: Int)`. It returns text and does not print.
4. A monthly report: total, then one line per category sorted by amount, highest first, built with `buildString { appendLine(...) }`, with a text bar `"█".repeat(n)`. An empty month prints `"No expenses in December 2026"`.
5. `Main.kt` is the only place that prints or exits. ledgerPath() returns \~/.ledger.json, or the LEDGER\_FILE path if you did the block 2 extension:

```kotlin
fun main(args: Array<String>) {
    val service = ExpenseService(JsonFileExpenseRepository(ledgerPath()))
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

**Check yourself:** `println` appears only in `Main.kt`, and the `when` over `Command` has no `else`.

### Extension hour (optional)

**Goal:** a report you'd actually use, and a list that's pleasant to read. **Adds:** generic higher-order functions, `sortedWith(compareByDescending { }.thenBy { })`, `zipWithNext`, data versus rendering separation, snapshot tests.

1. A reusable generic helper, your first function that takes a function:

```kotlin
fun <K> Iterable<Expense>.totalsBy(currency: Currency, key: (Expense) -> K): Map<K, Money>
```

Use it twice: `totalsBy(EUR) { it.category }` and `totalsBy(EUR) { it.date }`.

2. Split computing from rendering: `data class MonthlyReport(...)` holds the total, count, daily average, previous month's total (`Money?`), category lines with their % share (sorted by amount, then name), the largest expense (`Expense?`) and the biggest day (`Pair<LocalDate, Money>?`). Then `fun MonthlyReport.render(): String` turns it into text.
3. Show the change against last month (`+12.3% vs Nov`) only when the previous total exists and isn't zero.
4. `ledger report --trend 6` prints the last 6 months' totals and each month-to-month change (`zipWithNext { a, b -> ... }`).
5. `list` prints aligned columns (`padEnd`, `padStart`), and exit codes are 0 for success, 1 for invalid input or not found, and 2 for a usage error.

**Done when** `totalsBy` is tested with two key functions; a snapshot test compares `render()` on fixed data to a `trimIndent()` string; and percentages have exactly one decimal.

**Check yourself:** money math stays in `Long` minor units, with floating point used only for displayed percentages, and every nullable value in the report is handled with `?.let` or `?:`.

## Block 4: Coroutines and tooling

### Core hour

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

4. `private suspend fun fetch(...)`: wrap the call in `withTimeout(2.seconds)` and store each successful rate in the cache. On `TimeoutCancellationException`, return the cached rate, or throw an exception naming the currency if there isn't one. Never catch `CancellationException` in general.
5. `fun Money.convert(to: Currency, rate: BigDecimal): Money` with `RoundingMode.HALF_EVEN`.
6. In `main`, wrap only the report path in `runBlocking { ... }`.
7. Last 10 minutes: add the ktlint Gradle plugin (`org.jlleitschuh.gradle.ktlint`), run `./gradlew ktlintFormat` and read what it changed.

**Done when** these pass with `runTest` (virtual time, so instant):

- 3 currencies with 1 second of fake latency each finish at `currentTime == 1000`, not 3000.
- A provider that never answers (`awaitCancellation()`) times out and returns the cached rate.

**Check yourself:** no `GlobalScope`, no `Thread.sleep`, and `runBlocking` appears only in `main`.

### Extension hour (optional)

**Goal:** resilient real-world fetching, and a project that looks ready to merge. **Adds:** retries with backoff, `java.net.http` with `await()`, `Flow`, detekt, MockK, CI.

1. **Retries:** before falling back to the cache, retry up to 3 times with `delay(200.milliseconds * attempt)`.
2. **Real HTTP (if you have network):** `class HttpRateProvider` using `HttpClient.sendAsync(...).await()` (`kotlinx.coroutines.future.await`) against a free API such as [Frankfurter](https://frankfurter.dev). Parse the response with kotlinx.serialization, and pick the provider in `main` with an env var. The fake stays the default in tests.
3. **Flow:** `fun RateService.watch(target: Currency, every: Duration): Flow<Map<Currency, BigDecimal>> = flow { while (true) { emit(...); delay(every) } }`, plus `ledger rates --watch`, which prints updates until Ctrl+C.
4. **MockK:** add `io.mockk:mockk` and write one test with `coEvery { provider.rate(USD, EUR) } returns ...` and `coVerify(exactly = 1) { ... }`.
5. **Static analysis and CI:** add detekt (`io.gitlab.arturbosch.detekt`) and fix its findings, then add a GitHub Actions workflow that runs `./gradlew ktlintCheck detekt test` on JDK 21.

**Done when** a provider that fails twice and then succeeds returns the rate after 2 retries (assert on `currentTime`); when one currency keeps failing with no cache, `ratesTo` fails and the other `async` children are cancelled; and CI is green.

**Check yourself:** the retry loop rethrows `CancellationException`, and fakes cover behaviour while mocks only verify interactions.

## Final checklist

Tick these off on whichever version you built:

- [ ] No `!!`, and nullable values are handled with `?.`, `?:` or smart casts
- [ ] Every `when` over a sealed type has no `else`
- [ ] Expected failures are sealed results, and `require` or `check` are used only for bugs
- [ ] I/O (console, file, HTTP) happens only in `Main.kt`, repositories and providers
- [ ] Time comes from an injected `Clock`
- [ ] No `GlobalScope`, and `CancellationException` is never swallowed
- [ ] `./gradlew test ktlintCheck` is green (plus `detekt` and CI if you did the block 4 extension)

**What to learn next:** the same service as a REST API in Ktor or Spring Boot (with `plugin.spring` and `jackson-module-kotlin`). Your `domain`, `service`, `storage` and `fx` packages shouldn't need to change for it.

**Getting reviewed:** after each hour, paste your main file into the chat and say which block and hour it is. I'll review it against that hour's **Check yourself** line.
