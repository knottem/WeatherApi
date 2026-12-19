package com.example.weatherapi.queue;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.*;

/**
 * This class handles the asynchronous saving of weather data to the database.<br>
 * Tasks are added to a queue and processed by a single background worker in the order
 * they were added, allowing weather requests to be returned without waiting for database writes.
 * <p>
 * Failed tasks are retried a limited number of times before being discarded.
 *
 * @author Erik Wallenius
 * @see <a href="https://github.com/knottem/WeatherApi">Repository Link</a>
 */
@Slf4j
@Component
public class WeatherSaveQueue {

    /**
     * The maximum number of tasks that can be waiting in the queue.
     */
    private static final int MAX_QUEUE_SIZE = 1000;

    /**
     * The number of milliseconds to wait between attempts.
     */
    private static final long RETRY_SLEEP_MS = 100;

    /**
     * The maximum number of execution attempts per task, including the initial attempt.
     */
    public static final int MAX_RETRY = 3;

    private final BlockingQueue<Runnable> taskQueue = new LinkedBlockingQueue<>(MAX_QUEUE_SIZE);
    private final ExecutorService executorService = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "SaveWorker");
        thread.setDaemon(true);
        return thread;
    });

    private volatile boolean running = true;

    /**
     * Starts the background worker when the application starts.<br>
     * The worker continuously checks the queue for new tasks and executes them
     * one at a time until the worker is shut down and the queue is empty.
     */
    @PostConstruct
    public void startWorker() {
        log.info("Starting SaveWorker");
        executorService.submit(() -> {
            while (running || !taskQueue.isEmpty()) {
                try {
                    Runnable task = taskQueue.poll(1, TimeUnit.SECONDS);
                    if (task != null) {
                        executeTaskWithRetry(task);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.warn("SaveWorker interrupted", e);
                    break;
                } catch (Exception e) {
                    log.error("Unexpected error in SaveWorker", e);
                }
            }
        });
    }

    /**
     * Adds a task to the queue to be executed by the background worker.<br>
     * If the queue is full, the task is dropped and an error is logged.
     * @param task the task to be added to the queue
     * @throws IllegalStateException if the worker has been shut down
     */
    public void addTask(Runnable task) {
        if (!running) {
            throw new IllegalStateException("Cannot add tasks after shutdown");
        }
        if (!taskQueue.offer(task)) {
            log.error("Task queue is full! Task dropped.");
        }
    }

    /**
     * Shuts down the background worker when the application shuts down.<br>
     * The worker is given up to 10 seconds to finish processing the remaining tasks
     * in the queue before a forced shutdown is requested.
     */
    @PreDestroy
    public void shutdownWorker() {
        running = false;
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(10, TimeUnit.SECONDS)) {
                log.warn("Worker did not terminate within the timeout, forcing shutdown");
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Shutdown interrupted", e);
        }
    }

    /**
     * Executes the specified task and retries it if an exception occurs.<br>
     * The worker waits between each attempt and discards the task if the maximum
     * number of attempts is reached or the wait is interrupted.
     * @param task the task to execute
     */
    private void executeTaskWithRetry(Runnable task) {
        int attempt = 1;
        while (true) {
            try {
                task.run();
                return;
            } catch (Exception e) {
                log.error("Task execution failed on attempt {}: {}", attempt, task, e);
                if (attempt >= MAX_RETRY) {
                    log.error("Max retries reached for task: {}", task);
                    return;
                }
                attempt++;
                try {
                    TimeUnit.MILLISECONDS.sleep(RETRY_SLEEP_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    log.warn("Retry sleep interrupted", ie);
                    return;
                }
            }
        }
    }

}
