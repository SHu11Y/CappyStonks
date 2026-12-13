# Architecture - Mini Market Terminal (Milestone 3)

## 1. UML class diagram

![UML class diagram](uml-class-diagram.png)

*(Also available as `uml-class-diagram.svg`. The Mermaid source below renders directly on GitHub and is kept in
`uml-class-diagram.mmd`.)*

```mermaid
classDiagram
direction TB

class Main {
  -console : ConsoleInput
  -manager : MarketDataManager
  -analyzer : MarketAnalyzer
  -watchlist : Watchlist
  -aiAnalyst : AiStockAnalyst
  +main(args)$ void
}
class ConsoleInput {
  +readLine(prompt) String
  +askDouble(prompt, default) double
  +askDateRange(stock) LocalDate array
  +parseDate(text)$ LocalDate
}

class MarketDataManager {
  -stocks : Map~String, Stock~
  -lastReport : LoadReport
  +loadData(folder) LoadReport
  +getStock(ticker) Stock
  +getTickers() List~String~
  +getAllStocks() List~Stock~
  +getLastReport() LoadReport
}
class CsvRowParser {
  +checkHeader(line) String
  +parse(line) PriceRecord
}
class LoadReport {
  +add(file, line, severity, msg)
  +summary() String
  +detailed() String
  +getStocksLoaded() int
  +getRowsRejected() int
}
class Stock {
  -ticker : String
  -records : List~PriceRecord~
  -dailyChange : double array
  +addRecord(r) void
  +finalizeData() void
  +lowerBound(date) int
  +upperBound(date) int
  +getRecordsBetween(start, end) List~PriceRecord~
  +getDailyChangePercent(index) double
  +getLatestChangePercent() double
}
class PriceRecord {
  -date : LocalDate
  -open : double
  -high : double
  -low : double
  -close : double
  -volume : long
}

class MarketAnalyzer {
  +analyze(stock, start, end) Result
}
class Result {
  +periodReturn : double
  +highestClose : double
  +lowestClose : double
  +averageClose : double
  +averageVolume : double
  +bestDay : LocalDate
  +worstDay : LocalDate
  +dailyVolatility : double
  +upDays : int
  +downDays : int
}
class StockComparator {
  +compare(stocks, start, end) void
}
class MarketScreener {
  +buildRows(manager, start, end) List~Row~
  +filter(rows, min, max, vol) List~Row~
  +sort(rows, sortBy, asc) void
}
class Watchlist {
  -tickers : Set~String~
  +add(ticker) boolean
  +remove(ticker) boolean
  +display(manager) void
}

class AiStockAnalyst {
  +analyze(result) String
}
class AnalysisPromptBuilder {
  +INSTRUCTIONS$ String
  +formatStatistics(result)$ String
  +buildInput(result) String
}
class AiClient {
  <<interface>>
  +complete(instructions, input) String
}
class OpenAiClient {
  -model : String
  +isConfigured()$ boolean
  +complete(instructions, input) String
}
class AiException

Main --> ConsoleInput : reads input
Main --> MarketDataManager
Main --> MarketAnalyzer
Main --> StockComparator
Main --> MarketScreener
Main --> Watchlist
Main --> AiStockAnalyst

MarketDataManager "1" *-- "0..*" Stock
MarketDataManager ..> CsvRowParser : validates rows
MarketDataManager ..> LoadReport : produces
CsvRowParser ..> PriceRecord : creates
Stock "1" *-- "0..*" PriceRecord

MarketAnalyzer ..> Stock : queries
MarketAnalyzer +-- Result
MarketAnalyzer ..> Result : returns
StockComparator ..> MarketAnalyzer
MarketScreener ..> MarketAnalyzer
MarketScreener ..> MarketDataManager
Watchlist ..> MarketDataManager

AiStockAnalyst --> AiClient
AiStockAnalyst --> AnalysisPromptBuilder
AiStockAnalyst ..> Result : explains
AnalysisPromptBuilder ..> Result : formats
OpenAiClient ..|> AiClient
AiClient ..> AiException : throws
```

Legend: solid arrow = "has / uses a reference to", dashed arrow = "depends on / creates / returns",
filled diamond = composition (the whole owns its parts), dashed arrow with hollow head = implements an interface.

## 2. Major classes and responsibilities

| Class | Layer | Responsibility |
|---|---|---|
| `PriceRecord` | Data | Immutable record of one trading day (date, open, high, low, close, volume). |
| `Stock` | Data | Owns one ticker's `PriceRecord`s (sorted by date). Answers date-range queries by binary search and serves each day's percentage change from a cache computed once by `finalizeData()`. |
| `MarketDataManager` | Data | Finds the CSV files, derives tickers from file names, loads valid rows into `Stock` objects (merging files of the same ticker), and returns a `LoadReport`. |
| `CsvRowParser` | Data | All validation rules for one CSV header/row; turns a valid row into a `PriceRecord` or throws `InvalidRowException` with the reason. |
| `LoadReport` | Data | Records what was loaded, which rows/files were rejected, and warnings, with file name and line number. |
| `MarketAnalyzer` | Analysis | One pass over a date range: highest/lowest/average close, period return, average volume, best/worst day, up/down days, daily volatility. Returns a `Result`. |
| `StockComparator` | Feature | Compares two or more stocks by running `MarketAnalyzer` on each and printing a side-by-side table. |
| `MarketScreener` | Feature | Builds one row per stock for a period, then filters and sorts the rows. |
| `Watchlist` | Feature | The user's watchlist (a `LinkedHashSet` of tickers), saved to `watchlist.txt`. |
| `ConsoleInput` | UI | Reads console lines, numbers and date ranges (accepts `yyyy-MM-dd` and `MM/dd/yyyy`). |
| `Main` | UI | Menu loop; connects user choices to the other classes. |
| `AiClient` | AI | Interface: `complete(instructions, input)` returns text. The only thing the AI feature depends on. |
| `OpenAiClient` | AI | Implements `AiClient` with the OpenAI Java library (Responses API). The only class that imports `com.openai.*`. Reads `OPENAI_API_KEY` / `OPENAI_MODEL` from the environment. |
| `AnalysisPromptBuilder` | AI | Decides exactly what the AI receives: fixed instructions and the formatted statistics block. |
| `AiStockAnalyst` | AI | The Option 1 feature: builds the input from a `MarketAnalyzer.Result`, calls the `AiClient`, returns the explanation. |
| `AiException` | AI | Single checked exception for every AI failure (no key, network, empty reply...). |

## 3. Relationships among the classes

- `MarketDataManager` **has many** `Stock`; each `Stock` **has many** `PriceRecord` (composition).
- `MarketDataManager` **uses** `CsvRowParser` to validate rows and **produces** a `LoadReport`.
- `MarketAnalyzer` **reads** a `Stock` and **returns** a `Result`. `StockComparator`, `MarketScreener`, and the
  AI feature all reuse `MarketAnalyzer`, so there is one implementation of every calculation.
- `Watchlist` and `MarketScreener` read stocks through `MarketDataManager`.
- `Main` creates and calls the feature classes; it is the only class that talks to the user.
- `AiStockAnalyst` **depends on the `AiClient` interface**, not on OpenAI. `OpenAiClient` implements it, so the
  provider can be replaced (or faked in tests) without touching the feature.

### How the AI feature flows (Option 1)

```
user picks ticker + dates
        |
        v
MarketAnalyzer.analyze()            <- ALL numbers are calculated here, in Java
        |  Result
        v
AnalysisPromptBuilder               <- formats the statistics; fixed "explain only, no advice" instructions
        |  (instructions, input text)
        v
AiStockAnalyst -> AiClient -> OpenAiClient -> OpenAI Responses API
        |  plain-text explanation
        v
Main prints "AI ANALYSIS" (clearly labelled as AI output)
```

The user sees the exact statistics block before it is sent and must confirm. Nothing else is sent.

## 4. Classes modified or refactored, and why

Each entry gives at least one reason the change improved the application.

| Class | Change | Why it is better |
|---|---|---|
| `Stock` | Daily percentage changes are computed once in `finalizeData()` and cached. Date ranges use `lowerBound`/`upperBound` (binary search) instead of a loop over all records. `getRecords()` now returns a read-only view. | **(1) Simpler and no repeated work:** a daily change is calculated one time per record instead of being recomputed (with a scan of the whole history) on every analysis, comparison, and screen. **(2) Safer:** callers can no longer modify the internal list by accident. **(3) One definition:** "latest change" and "daily change" now use the same cached numbers, so they cannot disagree. *(Honest note: with 250 rows per stock the speed difference is tiny; the gain is mainly simpler logic and scaling to larger data sets.)* |
| `MarketAnalyzer` | Single pass over only the selected slice; best/worst day read cached changes; `Result` gained `tradingDays`, `upDays`, `downDays`, `dailyVolatility`. | **(1) Less code and one loop** instead of two passes plus a scan of the entire history. **(2) Gives the AI feature real "price variation" data** calculated in Java, so the AI interprets numbers instead of guessing. Output for all Milestone 1/2 statistics is unchanged (verified by running old and new code on identical input). |
| `MarketDataManager` | Loading moved from "skip anything odd" to a validated pipeline that returns a `LoadReport`; tickers derived correctly (`NVDA_2025.csv` gives `NVDA`); same-ticker files are merged; row parsing moved out to `CsvRowParser`. | **(1) Fixes a real bug:** Milestone 2 produced tickers like `NVDA_2025`, contradicting its own README. **(2) Single responsibility:** the manager organizes files and stocks; `CsvRowParser` owns the validation rules; `LoadReport` owns the reporting. **(3) Bad data is visible** instead of silently dropped, which matters when AI text is built on the numbers. |
| `Main` | Input helpers moved to `ConsoleInput`; startup uses the `LoadReport`; menu gained options 8 and 9. | **(1) Smaller, focused class:** `Main` now deals with menu choices only. **(2) Dates are parsed in one place** and accept both `yyyy-MM-dd` and `MM/dd/yyyy` (the project description uses the US format). |
| `StockComparator`, `MarketScreener`, `Watchlist`, `PriceRecord` | Unchanged in code. They benefit automatically because they use `Stock` and `MarketAnalyzer`. | Shows the refactoring kept the public behaviour stable. |

New classes: `CsvRowParser`, `LoadReport`, `ConsoleInput`, `AiClient`, `OpenAiClient`, `AiException`,
`AnalysisPromptBuilder`, `AiStockAnalyst`.

### Design decision: why an `AiClient` interface?

The assignment requires the OpenAI library, but the rest of the program should not depend on it. Putting it
behind a one-method interface (1) keeps the library in one file, (2) lets `SelfCheck` test the whole AI feature
with a fake client and no network or API key, and (3) means Options 2-4 could be added later by writing new
prompt builders while reusing the same client.

## 5. Components that could still benefit from refactoring

These are known weaknesses we chose not to change in this milestone:

1. **Display code lives inside model/feature classes.** `StockComparator.compare`, `MarketScreener.display`, and
   `Watchlist.display` print directly with `System.out`. They should return data (or formatted strings) so that
   a GUI could reuse them.
2. **`Main` still uses static fields and static methods.** An instance-based `TerminalApp` (with dependencies
   passed in the constructor) would be easier to test and extend.
3. **`MarketAnalyzer.Result` has public mutable fields.** Making it an immutable class (or a Java `record`)
   would prevent accidental changes.
4. **`MarketScreener.buildRows` runs a full analysis per stock** just to get the period return. A lighter
   "period return" method on `Stock` would avoid computing statistics that are not used.
5. **No unit-test framework.** `test/SelfCheck.java` is a dependency-free substitute; moving to JUnit would
   integrate with Maven (`mvn test`).
