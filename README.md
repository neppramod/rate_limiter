# Java Rate Limiter Implementations

[![Java CI with Maven](https://github.com/neppramod/rate_limiter/actions/workflows/maven.yml/badge.svg)](https://github.com/neppramod/rate_limiter/actions/workflows/maven.yml)


A lightweight, thread-safe, in-memory Java implementation of five classic rate-limiting algorithms. Built with standard Java concurrency primitives (`ConcurrentHashMap` and per-key `synchronized` locks) with zero external dependencies.

## Implemented Algorithms

| Algorithm | Class | Time Complexity | Space Complexity | Best For |
| :--- | :--- | :--- | :--- | :--- |
| **Token Bucket** | `TokenBucket` | $O(1)$ | $O(1)$ per user | Allowing controlled bursts of traffic while maintaining a steady average rate. |
| **Leaky Bucket** | `LeakyBucket` | $O(1)$ | $O(1)$ per user | Enforcing a smooth, constant outflow rate and capping queue/bucket capacity. |
| **Sliding Window Counter** | `SlidingWindowCounter` | $O(1)$ | $O(1)$ per user | High-scale production systems balancing low memory usage with high accuracy (~99.997%). |
| **Sliding Window Log** | `SlidingWindowLog` | $O(N)$ amortized* | $O(N)$ per user | Strict, low-volume endpoints where 100% timestamp precision is required. |
| **Tumbling Window (Fixed Window)** | `TumblingWindow` | $O(1)$ | $O(1)$ per user | Simple rate limiting where occasional boundary traffic spikes are acceptable. |

*\*Where $N$ is the maximum request capacity per window.*

---

## Project Structure

```text
src/main/java/org/example/
├── Main.java                  # Entry point and sample simulation runner
├── TokenBucket.java           # Continuous token refill with initial burst capacity
├── LeakyBucket.java           # Constant-rate water leak meter with overflow protection
├── SlidingWindowCounter.java  # Weighted average across current and previous windows
├── SlidingWindowLog.java      # Exact request timestamp tracking via ArrayDeque
└── TumblingWindow.java        # Fixed-interval request counter with stale-request protection
```

---

## Usage Examples

All rate limiters expose a uniform `allowRequest(String id, long currentTimeMillis)` API, making it easy to swap strategies or inject deterministic timestamps during testing.

### 1. Token Bucket
Initializes each user with a full bucket equal to `capacity` to handle immediate bursts, then refills tokens continuously at `ratePerSec` up to `capacity`.

```java
// Capacity: 3 tokens (initial burst), Refill rate: 3.0 tokens/sec
TokenBucket rateLimiter = new TokenBucket(3, 3.0);

long now = System.currentTimeMillis();
boolean allowed = rateLimiter.allowRequest("user-1", now);
```

### 2. Leaky Bucket
Starts empty (`0` water), adds `1` unit per incoming request up to `capacity`, and drains continuously at `leakRatePerSec`.

```java
// Leak rate: 3.0 requests/sec, Capacity: 3 requests
LeakyBucket rateLimiter = new LeakyBucket(3.0, 3);

long now = System.currentTimeMillis();
boolean allowed = rateLimiter.allowRequest("user-1", now);
```

### 3. Sliding Window Counter
Smooths traffic across window boundaries by weighting the previous window's request count against the elapsed percentage of the current window.

```java
// Window size: 1000ms (1 second), Max requests: 3
SlidingWindowCounter rateLimiter = new SlidingWindowCounter(1000, 3);

long now = System.currentTimeMillis();
boolean allowed = rateLimiter.allowRequest("user-1", now);
```

### 4. Sliding Window Log
Maintains a rolling log of timestamps in an `ArrayDeque` and evicts expired entries on each request.

```java
// Window size: 1000ms, Max requests: 3
SlidingWindowLog rateLimiter = new SlidingWindowLog(1000, 3);

long now = System.currentTimeMillis();
boolean allowed = rateLimiter.allowRequest("user-1", now);
```

### 5. Tumbling Window (Fixed Window Counter)
Resets the counter cleanly at fixed time intervals (`currentTimeMillis / windowMillis`) and rejects stale requests arriving from past windows.

```java
// Window size: 1000ms, Max requests: 3
TumblingWindow rateLimiter = new TumblingWindow(1000, 3);

long now = System.currentTimeMillis();
boolean allowed = rateLimiter.allowRequest("user-1", now);
```

---

## Design & Concurrency Notes

* **Fine-Grained Locking:** Each implementation stores per-user state in a `ConcurrentHashMap` and synchronizes strictly on the individual user's state object (`Bucket`, `UserState`, `Deque`, or `Window`). Threads for different users never block one another.
* **Out-of-Order Timestamp Safety:** `LeakyBucket` and `TumblingWindow` guard against delayed threads with older timestamps so out-of-order scheduling cannot cause negative leak calculations or accidentally reset active window counters.
* **Deterministic Testing:** Passing `currentTimeMillis` explicitly into `allowRequest` decouples the rate-limiting logic from the system clock, making unit tests fast and deterministic.
* **Production Considerations:** Because state is stored in memory, these implementations are suited for single-node applications. For distributed environments, consider backing the logic with Redis (e.g., via atomic Lua scripts) and adding a background eviction policy (such as Caffeine cache or TTL cleanup) to prevent unbounded memory growth from inactive user IDs.

---

## Requirements

* **Java 21+** (uses `IO.println` in `Main.java`; core algorithm classes are compatible with **Java 8+**)
