# ⚡ Asynchronous Programming in Java

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.x-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Concurrency](https://img.shields.io/badge/Topic-Concurrency-blue.svg)]()
[![Executor Framework](https://img.shields.io/badge/Executor-Framework-red.svg)]()
[![CompletableFuture](https://img.shields.io/badge/CompletableFuture-Non--Blocking-6DB33F.svg)]()
[![Virtual Threads](https://img.shields.io/badge/Virtual%20Threads-Java%2021-purple.svg)]()
[![Scheduling](https://img.shields.io/badge/Spring-@Scheduled%20%7C%20@Async-yellowgreen.svg)]()
[![Tomcat](https://img.shields.io/badge/Tomcat-Threading%20Model-F8DC75.svg)](https://tomcat.apache.org/)

> "Don't make your threads wait — make your work wait for the result, and let the threads get on with living."

A hands-on, notes-style guide to **asynchronous programming in Java** — from the very first `Thread` all the way to **virtual threads**, the **Executor Framework**, **CompletableFuture**, **Spring Boot scheduling and `@Async`**, and what actually happens to your request inside **Tomcat**. Every section is short, code-first, and built to be revised quickly.

---

## 📚 Table of Contents

1. [Threads in Java](#1--what-are-threads-in-java)
2. [Java Executor Framework](#2--java-executor-framework)
3. [Future and CompletableFuture](#3--future-and-completablefuture)
4. [Task Scheduling in Spring Boot](#4--task-scheduling-in-spring-boot)
5. [Async Tasks in Spring Boot](#5--async-tasks-in-spring-boot)
6. [Tomcat Server Threading Model](#6--tomcat-server-threading-model)
7. [Most Important: Singleton Beans & Thread Safety](#7--most-important-singleton-beans--thread-safety)
8. [Quick Cheat Sheet](#-quick-cheat-sheet)

---

## 1. 🧵 What Are Threads in Java?

A **thread** is the smallest unit of execution inside a process. A Java application starts with one thread (`main`), and can create more so that independent pieces of work run **concurrently** — downloading a file while the UI stays responsive, handling many HTTP requests at once, sending an email without making the user wait.

```java
Thread t = new Thread(() -> System.out.println("Hello from " + Thread.currentThread().getName()));
t.start();   // start() creates a new call stack; calling run() directly would NOT
```

> ⚠️ Always call `start()`, never `run()`. `run()` is just a normal method call on the *current* thread.

### 🔄 Thread States in Java

A Java thread is always in exactly one of the states defined in `Thread.State`:

| State | Meaning | How a thread gets here |
|-------|---------|------------------------|
| **NEW** | Created, but not started yet | `new Thread(...)` |
| **RUNNABLE** | Running, or ready to run and waiting for CPU time | `start()` |
| **BLOCKED** | Waiting to acquire a monitor lock held by another thread | Entering a `synchronized` block that is already locked |
| **WAITING** | Waiting indefinitely for another thread's action | `Object.wait()`, `Thread.join()`, `LockSupport.park()` |
| **TIMED_WAITING** | Waiting for a bounded amount of time | `Thread.sleep(ms)`, `wait(ms)`, `join(ms)` |
| **TERMINATED** | Finished execution (normally or via exception) | `run()` returns or throws |

### 🖼️ Thread Life Cycle

<!-- Replace with your thread life cycle diagram -->
<img width="970" height="405" alt="image" src="https://github.com/user-attachments/assets/f0cd8c72-20fb-4007-9592-df23b18abce6" />


```text
NEW ──start()──▶ RUNNABLE ◀──────────────────────────────┐
                    │  │  │                               │
                    │  │  └─ lock unavailable ─▶ BLOCKED ─┘ (lock acquired)
                    │  └──── wait()/join() ────▶ WAITING ──┘ (notify / thread ends)
                    └─────── sleep(ms)/wait(ms) ▶ TIMED_WAITING ─┘ (time up / notify)
                    │
                run() ends
                    ▼
               TERMINATED
```

### ⏳ Java Threads — Before and After Java 21

| | **Before Java 21 — Platform Threads** | **Java 21 and later — Virtual Threads** |
|---|---|---|
| **What it is** | A thin wrapper over an **OS thread** (1:1 mapping) | A lightweight thread managed by the **JVM**, mounted on a small pool of carrier (platform) threads |
| **Cost** | Heavy — roughly 1 MB of stack reserved per thread | Tiny — stack lives on the heap and grows as needed |
| **How many?** | Thousands at most | **Millions** are practical |
| **Blocking I/O** | Blocks the OS thread — it sits idle, wasted | JVM *unmounts* the virtual thread while it waits, freeing the carrier thread |
| **Typical pattern** | Thread **pools** (threads are expensive, so reuse them) | **One virtual thread per task** — never pool them |
| **Programming style** | Callbacks / `CompletableFuture` chains / reactive to avoid blocking | Plain, readable **blocking code** that still scales |

```java
// Before Java 21 — platform thread (expensive, usually pooled)
Thread platform = new Thread(() -> doWork());
platform.start();

// Java 21+ — virtual threads (JEP 444, final in Java 21)
Thread v1 = Thread.ofVirtual().name("worker-1").start(() -> doWork());
Thread v2 = Thread.startVirtualThread(() -> doWork());

// One virtual thread per task, using the Executor Framework
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    for (int i = 0; i < 10_000; i++) {
        executor.submit(() -> {
            Thread.sleep(Duration.ofSeconds(1));   // blocks cheaply!
            return "done";
        });
    }
} // close() waits for all tasks (ExecutorService is AutoCloseable since Java 19)
```

**Spring Boot 3.2+** can run on virtual threads with a single property:

```properties
spring.threads.virtual.enabled=true
```

**Good to know**

- ✅ Virtual threads shine for **I/O-bound** work (DB calls, REST calls, file/network I/O).
- ❌ They do **not** speed up **CPU-bound** work — that is still limited by CPU cores.
- ⚠️ In Java 21, a virtual thread blocked inside a `synchronized` block can **pin** its carrier thread. Prefer `ReentrantLock` for long blocking sections (this limitation was removed in Java 24).
- ⚠️ Be careful with `ThreadLocal` — with millions of threads, per-thread data adds up.

---

### 🏃 Runnable and Callable

`Runnable` and `Callable` are **functional interfaces** used to define a **task** that can be executed concurrently by a thread. Both are designed for classes whose instances are supposed to be executed by *another* thread.

| | **Runnable** | **Callable<V>** |
|---|---|---|
| **Package** | `java.lang` (Java 1.0) | `java.util.concurrent` (Java 5) |
| **Method** | `void run()` | `V call() throws Exception` |
| **Returns a result?** | ❌ No | ✅ Yes — wrapped in a `Future` |
| **Checked exceptions?** | ❌ Cannot throw | ✅ Can throw |
| **Run via** | `Thread`, `Executor.execute()`, `ExecutorService.submit()` | `ExecutorService.submit()` (not directly by `Thread`) |

#### Runnable — a task with no return value

When a `Runnable` is implemented, the object needs a thread to run it. It has a single method, `run()`, that takes no parameters and returns nothing.

```java
public class EmailTask implements Runnable {

    @Override
    public void run() {
        System.out.println("Sending email on: " + Thread.currentThread().getName());
    }
}

public class RunnableDemo {
    public static void main(String[] args) {
        Thread thread = new Thread(new EmailTask());
        thread.start();

        // or, as a lambda
        new Thread(() -> System.out.println("Hello Runnable!")).start();
    }
}
```

#### Callable — a task that returns a result

`Callable` came in `java.util.concurrent` in **Java 5**. It has a single abstract method: `V call() throws Exception`. It returns a value wrapped in a **`Future`** when submitted to an executor. Use it whenever the task produces a result the caller needs — typically run via `ExecutorService`.

```java
import java.util.concurrent.*;

public class CallableDemo {
    public static void main(String[] args) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Callable<Integer> sumTask = () -> {
            int sum = 0;
            for (int i = 1; i <= 100; i++) sum += i;
            return sum;                              // returns a result
        };

        Future<Integer> future = executor.submit(sumTask);
        System.out.println("Sum = " + future.get());   // blocks until result is ready

        executor.shutdown();
    }
}
```

---

## 2. 🏭 Java Executor Framework

Java provides its own multithreading framework called the **Java Executor Framework**, introduced in **JDK 5** in the `java.util.concurrent` package.

It provides a **high-level abstraction for managing concurrent tasks**. It simplifies multi-threading by handling thread creation, management and task scheduling. One of its key features is the **thread pool**, which **reuses existing threads** instead of creating new ones — improving efficiency and resource management.

### 🖼️ Executor Framework Hierarchy

<!-- Replace with your executor framework hierarchy diagram -->
<img width="1441" height="808" alt="image" src="https://github.com/user-attachments/assets/7cc2efae-7ce7-47bd-8ce0-85f12502e8c3" />


```

### 🔹 `Executor` — the core interface

The `Executor` interface is at the core of the framework. It provides the `execute(Runnable)` method, which takes the task and submits it to the thread pool for execution.

`execute(Runnable object)` schedules the given command to run sometime in the future. The command might run in a **new thread, a pooled thread, or the calling thread**, depending on how the executor is implemented.

```java
executor.execute(threadObject);
```

### 🔹 `ExecutorService`

`ExecutorService` extends `Executor` and offers a more versatile method, **`submit`**, which is similar to `execute`. In addition to `Runnable`, `submit` also accepts **`Callable`** objects, allowing tasks to **return values**.

```java
Future<Integer> result = executorService.submit(callableTask);
```

### 🔹 `ThreadPoolExecutor`

One of the most commonly used implementations of `ExecutorService`. It manages a **pool of worker threads** and gives fine-grained control over thread management — **core pool size**, **maximum pool size**, and various **queueing strategies**.

A Java thread pool manages the pool of worker threads and contains a **queue** that keeps tasks waiting to be executed.

```java
ThreadPoolExecutor executor = new ThreadPoolExecutor(
        2,                                  // corePoolSize     – threads always kept alive
        4,                                  // maximumPoolSize  – upper limit when queue is full
        60, TimeUnit.SECONDS,               // keepAliveTime    – idle time for extra threads
        new ArrayBlockingQueue<>(10),       // workQueue        – bounded queue (safer!)
        Executors.defaultThreadFactory(),
        new ThreadPoolExecutor.CallerRunsPolicy()   // rejection policy
);
```

**How a task flows through a `ThreadPoolExecutor`:**

## Working Internally 
<img width="880" height="521" alt="image" src="https://github.com/user-attachments/assets/b211027a-d017-45b5-bedb-4e671536a4f8" />


1. Fewer than `corePoolSize` threads running → **create a new thread**.
2. Core threads busy → put the task in the **queue**.
3. Queue full and threads < `maximumPoolSize` → **create an extra thread**.
4. Queue full and max threads reached → apply the **rejection policy**.

| Rejection Policy | Behaviour |
|---|---|
| `AbortPolicy` (default) | Throws `RejectedExecutionException` |
| `CallerRunsPolicy` | The submitting thread runs the task itself (natural back-pressure) |
| `DiscardPolicy` | Silently drops the task |
| `DiscardOldestPolicy` | Drops the oldest queued task and retries |

### 🔹 Create pools via the `Executors` class

```java
ExecutorService executor = Executors.newFixedThreadPool(5);
ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
ExecutorService single = Executors.newSingleThreadExecutor();
```

> ⚠️ `newFixedThreadPool` and `newSingleThreadExecutor` use an **unbounded queue**, and `newCachedThreadPool` can create an **unbounded number of threads**. In production, prefer a hand-built `ThreadPoolExecutor` with a bounded queue.

### 🔹 `ScheduledExecutorService`

Extends the Executor framework to support **scheduling tasks** to run at specific times or with fixed time intervals. Particularly useful for tasks that execute periodically, such as cleanup tasks or periodic data updates.

```java
ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);

scheduler.schedule(() -> System.out.println("Runs once after 5s"), 5, TimeUnit.SECONDS);
scheduler.scheduleAtFixedRate(() -> System.out.println("Every 10s"), 0, 10, TimeUnit.SECONDS);
scheduler.scheduleWithFixedDelay(() -> System.out.println("10s after last finish"), 0, 10, TimeUnit.SECONDS);
```

### 🛑 Always shut your executor down

```java
executor.shutdown();                                   // no new tasks, finish queued ones
if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
    executor.shutdownNow();                            // interrupt running tasks
}
```

---

## 3. 🎫 Future and CompletableFuture

### `Future` — a ticket for a value that will exist later

When you submit a `Callable` to an `ExecutorService`, you get a **`Future`** back immediately. The `Future` is basically a **ticket** — it represents a value that will exist at some point.

```java
Future<String> future = executor.submit(() -> fetchFromApi());

future.isDone();                  // poll
future.get();                     // block until done
future.get(2, TimeUnit.SECONDS);  // block, but with a timeout
future.cancel(true);              // try to cancel
```

**The fundamental problem:** `Future` has no way to say *"when the result is ready, do this next thing."* You either **block and wait**, or you **poll in a loop**. Neither is good. You can't write:

```java
future.whenDone(result -> process(result));   // ❌ doesn't exist on Future
```

### `CompletableFuture` — chain without blocking

`CompletableFuture` **implements `Future`** (so it's backwards compatible) but adds the ability to **chain operations without blocking**. It was introduced in **Java 8**.

| Capability | What it gives you |
|---|---|
| 🔗 **Chaining & Pipelining** | Attach callbacks: `thenApply`, `thenAccept`, `thenRun`, `thenCompose` |
| 🚫 **Non-Blocking Operations** | Process results asynchronously without idling the calling thread |
| 🤝 **Combining Multiple Futures** | `thenCombine()` for two tasks, `allOf()` / `anyOf()` for many |
| 🛟 **Robust Exception Handling** | Built-in `.exceptionally()`, `.handle()`, `.whenComplete()` |
| ✋ **Manual Completion** | Complete it yourself with `.complete(value)` or `.completeExceptionally(ex)` |

```java
// Chaining — nothing blocks until the very end
CompletableFuture<String> pipeline = CompletableFuture
        .supplyAsync(() -> fetchUserId())                       // runs in ForkJoinPool.commonPool()
        .thenApply(id -> "user-" + id)                          // transform
        .thenCompose(name -> CompletableFuture.supplyAsync(() -> loadProfile(name)))  // chain another async call
        .exceptionally(ex -> "default-profile");                // recover from any failure above

pipeline.thenAccept(profile -> System.out.println("Got: " + profile));   // callback — no blocking
```

```java
// Combining independent futures
CompletableFuture<String> user   = CompletableFuture.supplyAsync(() -> "Rohan");
CompletableFuture<Integer> posts = CompletableFuture.supplyAsync(() -> 42);

// two tasks → thenCombine
CompletableFuture<String> summary = user.thenCombine(posts, (u, p) -> u + " has " + p + " posts");

// many tasks → allOf / anyOf
CompletableFuture<Void> all = CompletableFuture.allOf(user, posts);
all.join();      // waits for every future to finish
```

```java
// Manual completion
CompletableFuture<String> manual = new CompletableFuture<>();
new Thread(() -> manual.complete("done manually")).start();
// or: manual.completeExceptionally(new RuntimeException("failed"));
```

> 💡 **Pro tip:** by default, `*Async` methods run on `ForkJoinPool.commonPool()`, which is sized for CPU work. For blocking I/O tasks, **pass your own executor**: `CompletableFuture.supplyAsync(task, myExecutor)`.

### ⚔️ Future vs CompletableFuture — in short

| Feature | `Future` (Java 5) | `CompletableFuture` (Java 8) |
|---|---|---|
| Get the result | `get()` — **blocks** | `get()` / `join()`, **or** attach callbacks |
| Callbacks / chaining | ❌ No | ✅ `thenApply`, `thenAccept`, `thenCompose` … |
| Combine multiple tasks | ❌ Manual | ✅ `thenCombine`, `allOf`, `anyOf` |
| Exception handling | Only via `ExecutionException` on `get()` | ✅ `exceptionally`, `handle`, `whenComplete` |
| Manual completion | ❌ No | ✅ `complete()`, `completeExceptionally()` |
| Non-blocking pipelines | ❌ No | ✅ Yes |

---

## 4. ⏰ Task Scheduling in Spring Boot

**Task scheduling** in Spring Boot is the process of executing tasks or methods at **specified times or intervals**, either once or repeatedly, **without manual intervention**. Spring Boot provides built-in support through the **`@Scheduled`** annotation and **`TaskScheduler`**.

### 🎯 Task Use Cases

- 📝 Logging user activity in a separate thread
- 📧 Sending emails or SMS notifications asynchronously after a user action
- 🖼️ Processing multiple image uploads, database queries, or API calls in parallel
- 🧹 Cleaning up expired records in the database
- 🗄️ Archiving logs
- 🌍 Fetching data from external APIs regularly
- ❤️‍🩹 Performing regular health checks on external systems or services

### ⚙️ How It Works

**Step 1 — Enable scheduling** by adding `@EnableScheduling` to a configuration class:

```java
@Configuration
@EnableScheduling
public class SchedulerConfig { }
```

**Step 2 — Annotate methods** with `@Scheduled`. The method must:

- Be `void`
- Take **no arguments**

```java
@Component
public class CleanupJob {

    @Scheduled(fixedRate = 5000)
    public void cleanExpiredRecords() {
        System.out.println("Cleaning at " + LocalDateTime.now()
                + " on " + Thread.currentThread().getName());
    }
}
```

### 🧩 `@Scheduled` Attributes

| Attribute | Meaning |
|---|---|
| **`fixedRate`** | Interval between the **start** of consecutive executions (ms). Ignores how long the task itself takes. |
| **`fixedDelay`** | Delay between the **end** of one execution and the **start** of the next (ms). |
| **`initialDelay`** | Delay (ms) before the **first** execution. Combine with `fixedRate` or `fixedDelay`. |
| **`cron`** | A cron expression for complex schedules. |

```java
@Scheduled(fixedRate = 5000)                         // start every 5s
@Scheduled(fixedDelay = 5000)                        // 5s after the previous run finishes
@Scheduled(initialDelay = 10000, fixedRate = 5000)   // wait 10s, then every 5s
@Scheduled(cron = "0 0 2 * * *")                     // every day at 2:00 AM
```

### 🔬 What Spring Does Behind the Scenes

When you annotate a method with `@Scheduled`, Spring:

1. **Registers** the method as a scheduled task.
2. **Delegates** task execution to a `TaskScheduler` implementation.
3. Uses a **thread pool** to run tasks (by default, a `ScheduledExecutorService` under the hood).

```text
@Scheduled
    └─▶ TaskScheduler                  (Spring's interface)
            └─▶ ThreadPoolTaskScheduler    (Spring's implementation)
                    └─▶ ScheduledExecutorService   (Java's own)
```

> ⚠️ **By default, `@Scheduled` uses a single-threaded executor**, so all scheduled tasks run **sequentially** — a slow job delays every other job. For concurrent execution, define a custom `TaskScheduler` with a thread pool (`ThreadPoolTaskScheduler`).

```java
@Configuration
public class SchedulerPoolConfig {

    @Bean
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(5);
        scheduler.setThreadNamePrefix("my-scheduler-");
        scheduler.initialize();
        return scheduler;
    }
}
```

Or simply, in `application.properties`:

```properties
spring.task.scheduling.pool.size=5
```

### 🛠️ `TaskScheduler` — programmatic scheduling

`TaskScheduler` is an interface in Spring's scheduling framework, used for scheduling tasks to be executed **at a specific time or periodically**. Spring Boot provides a default implementation, `ThreadPoolTaskScheduler`, built on top of Java's `ScheduledExecutorService`.

- 🔄 **Dynamic scheduling** — schedule tasks programmatically (fixed rate, fixed delay, cron, etc.)
- 🎛️ **Fine-grained control** — create, cancel, or reschedule tasks dynamically
- 🕐 **Supports cron expressions**
- 🧵 **Thread pooling** — usually used with `ThreadPoolTaskScheduler` for efficient thread management

```java
@Service
public class DynamicScheduler {

    private final TaskScheduler taskScheduler;
    private ScheduledFuture<?> scheduledTask;

    public DynamicScheduler(TaskScheduler taskScheduler) {
        this.taskScheduler = taskScheduler;
    }

    public void start() {
        scheduledTask = taskScheduler.scheduleAtFixedRate(
                () -> System.out.println("Dynamic task running"), Duration.ofSeconds(5));
    }

    public void stop() {
        if (scheduledTask != null) scheduledTask.cancel(false);
    }
}
```

### 🕰️ Cron Jobs Explained

A **cron job** is a task scheduled to run automatically at times described by a **cron expression** — a compact string of fields, each representing a unit of time. Spring's cron format has **6 fields** (note: classic Unix cron has 5 — Spring adds *seconds* at the front).

```text
┌───────────── second        (0 - 59)
│ ┌─────────── minute        (0 - 59)
│ │ ┌───────── hour          (0 - 23)
│ │ │ ┌─────── day of month  (1 - 31)
│ │ │ │ ┌───── month         (1 - 12 or JAN-DEC)
│ │ │ │ │ ┌─── day of week   (0 - 7 or MON-SUN; 0 and 7 are Sunday)
│ │ │ │ │ │
* * * * * *
```

<!-- Optional: replace with a cron cheat-sheet image -->

| Field | Allowed Values | Allowed Special Characters |
|---|---|---|
| **Second** | 0–59 | `, - * /` |
| **Minute** | 0–59 | `, - * /` |
| **Hour** | 0–23 | `, - * /` |
| **Day of Month** | 1–31 | `, - * / ? L W` |
| **Month** | 1–12 or JAN–DEC | `, - * /` |
| **Day of Week** | 0–7 or MON–SUN | `, - * / ? L #` |

| Symbol | Meaning | Example |
|---|---|---|
| `*` | Every value | `* * * * * *` → every second |
| `,` | List of values | `0 0 9,17 * * *` → at 9 AM and 5 PM |
| `-` | Range | `0 0 9-17 * * *` → every hour from 9 AM to 5 PM |
| `/` | Step | `0 */15 * * * *` → every 15 minutes |
| `?` | No specific value (day-of-month / day-of-week) | `0 0 0 ? * MON` |
| `L` | Last | `0 0 0 L * ?` → last day of every month |

**Common cron examples**

| Expression | When it runs |
|---|---|
| `0 * * * * *` | Every minute (at second 0) |
| `0 */5 * * * *` | Every 5 minutes |
| `0 0 * * * *` | Every hour, on the hour |
| `0 0 2 * * *` | Every day at 2:00 AM |
| `0 0 9 * * MON-FRI` | Weekdays at 9:00 AM |
| `0 30 23 * * SUN` | Every Sunday at 11:30 PM |
| `0 0 0 1 * *` | First day of every month at midnight |
| `0 0 0 1 1 *` | Every New Year's Day at midnight |

```java
@Scheduled(cron = "0 0 9 * * MON-FRI", zone = "Asia/Kolkata")   // always pin the time zone!
public void sendDailyReport() { ... }

@Scheduled(cron = "${jobs.cleanup.cron}")                       // externalise it in properties
public void cleanup() { ... }
```

---

## 5. 🚀 Async Tasks in Spring Boot

By default, scheduled tasks are **blocking**. In the example below, `task1()` will **NOT** run every 5 seconds, because it is held up by the long-running `task2()` on the same thread:

```java
@Scheduled(fixedRate = 5000)
public void task1() { System.out.println("Task 1"); }

@Scheduled(fixedRate = 5000)
public void task2() throws InterruptedException {
    Thread.sleep(20000);     // long-running — blocks the scheduler thread
}
```

To avoid blocking `task1()` due to the potentially long-running `task2()`, run them in **separate threads** by putting the **`@Async`** annotation on the methods. You also need **`@EnableAsync`** to use it.

```java
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig { }

@Component
public class Jobs {

    @Async
    @Scheduled(fixedRate = 5000)
    public void task1() { System.out.println("Task 1 on " + Thread.currentThread().getName()); }

    @Async
    @Scheduled(fixedRate = 5000)
    public void task2() throws InterruptedException { Thread.sleep(20000); }
}
```

### ⚠️ The Default Executor Trap

When using `@Async`, Spring by default may use an executor with **no limit on the number of threads it can create**. If your job is triggered **more frequently than it completes**, it can lead to **memory problems** from continuously created threads.

You can specify a **custom `Executor` bean** and reference it by **bean name** in `@Async`:

```java
@Configuration
@EnableAsync
public class AsyncExecutorConfig {

    @Bean(name = "taskExecutor")
    public Executor taskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(5);
        executor.setMaxPoolSize(10);
        executor.setQueueCapacity(50);                       // bounded queue!
        executor.setThreadNamePrefix("async-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}

@Service
public class NotificationService {

    @Async("taskExecutor")                                   // use our bounded pool
    public void sendEmail(String to) {
        // runs in a separate thread, caller returns immediately
    }

    @Async("taskExecutor")
    public CompletableFuture<String> fetchReport() {         // return a result asynchronously
        return CompletableFuture.completedFuture("report-ready");
    }
}
```

### 🪤 `@Async` Gotchas

| Gotcha | Why it happens | Fix |
|---|---|---|
| `@Async` seems to do nothing | Forgot `@EnableAsync` | Add it to a `@Configuration` class |
| **Self-invocation** — calling an `@Async` method from the *same class* runs synchronously | Spring uses **proxies**; an internal `this.method()` call bypasses the proxy | Move the method into **another bean** |
| Method is `private` | The proxy can only intercept public methods | Make it `public` |
| Exceptions vanish | A `void` `@Async` method's exception isn't seen by the caller | Return `CompletableFuture`, or configure an `AsyncUncaughtExceptionHandler` |
| `SecurityContext` / `MDC` / `@Transactional` missing in the async thread | They are thread-bound (`ThreadLocal`) | Propagate them with a `TaskDecorator` |

---

## 6. 🐱 Tomcat Server Threading Model

**Tomcat** is a popular open-source **servlet container** in the Java ecosystem. It is the **default container for Spring Boot web applications** (Spring Boot also supports other containers). The web server uses a **thread pool** to process incoming HTTP requests.

### How It Works

1. When a request arrives, a thread is taken from the **HTTP thread pool** (the "worker threads").
2. The thread processes the request (e.g., executes the controller logic).
3. Once completed, the thread is **returned to the pool**.

If the application logic is **slow** (waiting on a database call, or processing a long task), the thread remains **blocked**, unable to handle new requests.

If the request involves an **asynchronous operation** (e.g., `@Async` or `DeferredResult`), the work is handed off to a **callback thread** (from an executor or thread pool). The Tomcat web-server thread is **freed up** at this point to handle other requests.

### 🖼️ Flow Diagrams

**1. Tomcat Blocking Flow**

<!-- Replace with your Tomcat blocking flow diagram -->
<img width="1227" height="545" alt="image" src="https://github.com/user-attachments/assets/fee02801-0f2f-40a5-8b5f-26e918e28246" />


```text
Request ─▶ [Tomcat worker thread] ─▶ Controller ─▶ Service ─▶ DB / slow call
                  ▲                                               │
                  └──────── thread is BLOCKED the whole time ◀────┘
                            then Response is written, thread returns to pool
```

**2. Tomcat Async (Non-blocking) Flow**

<!-- Replace with your Tomcat async flow diagram -->
<img width="1021" height="542" alt="image" src="https://github.com/user-attachments/assets/40f76588-1e5f-40a5-9e3c-1decac006989" />


```text
Request ─▶ [Tomcat worker thread] ─▶ Controller ─▶ hands work to executor ─▶ thread RELEASED ✅
                                                          │
                                                [async executor thread]
                                                          │ result ready
                                                          ▼
                                         Response written via callback thread
```

```java
@GetMapping("/report")
public CompletableFuture<String> report() {
    return reportService.generateAsync();     // Tomcat thread is freed immediately
}
```

### ⚙️ Default Configurations for Tomcat

| Setting | Default | Property |
|---|---|---|
| Maximum threads | **200** | `server.tomcat.threads.max` |
| Minimum idle threads | **10** | `server.tomcat.threads.min-spare` |
| Accept queue (backlog) | **100** | `server.tomcat.accept-count` |
| Max simultaneous connections | 8192 | `server.tomcat.max-connections` |

```properties
server.tomcat.threads.max=200
server.tomcat.threads.min-spare=10
server.tomcat.accept-count=100
# accept-count: how many connections may queue once all worker threads are busy.
# When this limit is exceeded, new connections are refused/rejected.
```

> 💡 With 200 worker threads, at most 200 requests are *processed* at once. Request #201 waits in the accept queue; once that fills up too, new requests are turned away. This is exactly why blocking calls inside controllers are dangerous — **slow code quietly eats your thread pool**.

> 🚀 With `spring.threads.virtual.enabled=true` (Spring Boot 3.2+ on Java 21), Tomcat handles each request on a **virtual thread**, so blocking I/O no longer exhausts a small pool.

---

## 7. 🔥 Most Important: Singleton Beans & Thread Safety

Spring Beans default to **Singleton scope**, which means there will only ever be **one instance** of them while your application is running. All of your **Controllers, Services, Repositories**, etc. are **shared by multiple threads** — which means they are shared by **multiple user requests running at the same time**.

- ✅ You should design all of these components to be **stateless**.
- ✅ **User state should only exist in parameters, and inside functions** (local variables).
- ✅ It's totally fine for your Repository class to store state about the **database URL, username, and password** — these values are **not user-specific**.

```java
// ❌ BAD — a singleton holding per-user state. Two concurrent requests will overwrite each other!
@Service
public class ProfileService {
    private User currentUser;                      // shared by ALL threads

    public String greet(User user) {
        this.currentUser = user;
        return "Hello " + currentUser.getName();   // may greet the WRONG user
    }
}

// ✅ GOOD — stateless; state lives in parameters and local variables
@Service
public class ProfileService {
    public String greet(User user) {
        return "Hello " + user.getName();
    }
}
```

**If you truly need shared mutable state**, make it safe: `AtomicInteger`, `ConcurrentHashMap`, immutable objects, or proper locking — never a plain `HashMap` or a plain `int` counter in a singleton.

---

## 🧾 Quick Cheat Sheet

| I want to… | Use |
|---|---|
| Run a task, don't need a result | `Runnable` + `executor.execute()` |
| Run a task and get a result | `Callable` + `executor.submit()` → `Future` |
| Chain async steps without blocking | `CompletableFuture` |
| Combine several async results | `thenCombine()` / `allOf()` / `anyOf()` |
| Reuse threads efficiently | `ThreadPoolExecutor` (bounded queue!) |
| Millions of concurrent blocking I/O tasks | Virtual threads (Java 21+) |
| Run something every N ms | `@Scheduled(fixedRate / fixedDelay)` |
| Run at a calendar time | `@Scheduled(cron = "...")` |
| Offload a method from the caller's thread | `@Async("customExecutor")` + `@EnableAsync` |
| Free Tomcat threads on slow endpoints | Return `CompletableFuture` / `DeferredResult` |
| Keep controllers, services & repositories safe | Stay **stateless** |

---

## 🎯 Learning Outcomes

This guide covers:

- ✅ **Thread fundamentals** — states, life cycle, platform vs virtual threads (Java 21)
- ✅ **Runnable vs Callable** — fire-and-forget vs result-producing tasks
- ✅ **Executor Framework** — thread pools, `ThreadPoolExecutor`, `ScheduledExecutorService`
- ✅ **Future vs CompletableFuture** — from blocking tickets to non-blocking pipelines
- ✅ **Task scheduling** in Spring Boot with `@Scheduled`, `TaskScheduler` and cron
- ✅ **`@Async`** with custom, bounded executors
- ✅ **Tomcat's threading model** — blocking vs async request handling
- ✅ **Thread-safe design** — stateless singleton beans

## 🚀 Further Reading

- [ ] `ForkJoinPool` and parallel streams
- [ ] Structured concurrency (`StructuredTaskScope`, preview in Java 21+)
- [ ] `ReentrantLock`, `Semaphore`, `CountDownLatch`, `CyclicBarrier`
- [ ] Reactive programming with Spring WebFlux / Project Reactor
- [ ] `@Scheduled` in a cluster — distributed locks with ShedLock
- [ ] Monitoring thread pools with Micrometer metrics

---

## 💬 A Few Thoughts on Learning This

> "A thread that waits is a thread wasted — give it something else to do, or give it back to the pool."

> "A Future is a promise you can only wait on. A CompletableFuture is a promise you can build on."

> "Singletons are shared by everyone — so the moment you store one user's data in them, you've stored it for all."

> "Slow code doesn't crash your server. It just quietly uses up every thread until nothing is left to answer the next request."

> "Concurrency isn't about doing many things at once — it's about never making the next thing wait for no reason."

---

## 👨‍💻 Author

**Rohan Uke**
Backend Developer | Java & Spring Boot Enthusiast

[![LinkedIn](https://img.shields.io/badge/LinkedIn-0077B5?style=for-the-badge&logo=linkedin&logoColor=white)](https://www.linkedin.com/in/aronagent/)
[![GitHub](https://img.shields.io/badge/GitHub-100000?style=for-the-badge&logo=github&logoColor=white)](https://github.com/ARONAGENT)
[![Portfolio](https://img.shields.io/badge/Portfolio-000000?style=for-the-badge&logo=vercel&logoColor=white)](https://portfolio-aronagent.onrender.com/)

---

## ⭐ Show your support

Give a ⭐️ if this guide helped you understand asynchronous, non-blocking, thread-safe Java!

## 📞 Support

If you have any questions or need help with the project, please:
1. Check the **Issues** page
2. Create a new issue if your question isn't already answered
3. Contact me via [LinkedIn](https://www.linkedin.com/in/aronagent/) or check out my [Portfolio](https://portfolio-aronagent.onrender.com/)

---

*Built with ❤️ using Java, Spring Boot, the Executor Framework, CompletableFuture & a lot of well-managed threads*
