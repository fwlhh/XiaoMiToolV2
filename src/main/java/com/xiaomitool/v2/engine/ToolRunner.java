package com.xiaomitool.v2.engine;

import com.xiaomitool.v2.adb.device.DeviceManager;
import com.xiaomitool.v2.engine.actions.ActionsStatic;
import com.xiaomitool.v2.gui.WindowManager;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.utility.RunnableMessage;
import com.xiaomitool.v2.utility.WaitSemaphore;
import javafx.application.Platform;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class ToolRunner {
    private static int last_msg = 0;
    private static ExecutorService runner = Executors.newSingleThreadExecutor();
    private static WaitSemaphore semaphore = new WaitSemaphore();

    /**
     * Generation of the current main flow. It is bumped whenever the user
     * goes back to the initial "how should we work" choice: threads of the
     * old flow are interrupted and any late UI update they try to make is
     * ignored (see {@link #isStaleFlowThread()}).
     */
    private static final AtomicInteger flowGeneration = new AtomicInteger(0);
    private static final Map<Thread, Integer> activeFlowThreads = new ConcurrentHashMap<>();
    private static final ThreadLocal<Integer> threadFlowGeneration = new ThreadLocal<>();

    public static void run(RunnableMessage runnableMessage) {
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                semaphore.setPermits(0);
                try {
                    last_msg = runnableMessage.run();
                } catch (InterruptedException e) {
                    Log.error("Executor runner thread interrutped :(");
                } catch (Throwable t) {
                    // Never leave the waiting thread hanging when the message
                    // fails unexpectedly.
                    Log.error("Tool runner message failed: " + t);
                } finally {
                    semaphore.increase();
                }
            }
        };
        runner.submit(runnable);
    }

    public static int runWait(RunnableMessage runnableMessage) {
        run(runnableMessage);
        return waitMessage();
    }

    public static int waitMessage() {
        try {
            semaphore.waitOnce();
        } catch (InterruptedException e) {
            Log.error("Main tool runner thread interrutped :(");
        }
        return last_msg;
    }

    public static void start() {
        startFlow(ActionsStatic.MAIN(), flowGeneration.get());
    }

    /**
     * Generation of the main flow; child threads that continue the flow
     * (for example the device-info thread) capture it to be cancellable too.
     */
    public static int flowGeneration() {
        Integer gen = threadFlowGeneration.get();
        return gen != null ? gen : flowGeneration.get();
    }

    /** True when called from a flow thread that was cancelled by going back. */
    public static boolean isStaleFlowThread() {
        Integer gen = threadFlowGeneration.get();
        return gen != null && gen != flowGeneration.get();
    }

    private static void startFlow(RunnableMessage flow, final int gen) {
        final Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                if (gen != flowGeneration.get()) {
                    activeFlowThreads.remove(Thread.currentThread());
                    return;
                }
                activeFlowThreads.put(Thread.currentThread(), gen);
                threadFlowGeneration.set(gen);
                try {
                    flow.run();
                } catch (InterruptedException e) {
                    if (gen == flowGeneration.get()) {
                        Log.warn("Main tool runner thread interrutped: " + e.getMessage());
                    }
                } catch (Throwable t) {
                    // The main flow used to die silently on any runtime error,
                    // leaving every later runWait() blocked forever.
                    if (gen == flowGeneration.get()) {
                        Log.error("Main flow failed unexpectedly: " + t);
                        t.printStackTrace();
                    }
                } finally {
                    activeFlowThreads.remove(Thread.currentThread());
                    threadFlowGeneration.remove();
                }
            }
        }, "XmtFlow");
        thread.setDaemon(true);
        activeFlowThreads.put(thread, gen);
        thread.start();
    }

    /**
     * Runs a continuation of the flow on a child thread. The body stops
     * immediately (or at its next {@link #isFlowActive(int)} check) when the
     * user went back to the start in the meantime.
     */
    public static void runAsFlowThread(final int gen, final Runnable body) {
        if (gen != flowGeneration.get()) {
            return;
        }
        Thread current = Thread.currentThread();
        activeFlowThreads.put(current, gen);
        threadFlowGeneration.set(gen);
        try {
            body.run();
        } catch (Throwable t) {
            if (gen == flowGeneration.get()) {
                Log.error("Flow thread failed unexpectedly: " + t);
                t.printStackTrace();
            }
        } finally {
            activeFlowThreads.remove(current);
            threadFlowGeneration.remove();
        }
    }

    public static boolean isFlowActive(int gen) {
        return gen == flowGeneration.get();
    }

    /**
     * Cancels the current flow (including child threads that continue it),
     * resets the main content and starts a fresh flow at the initial
     * "how should we work" choice. Must be called on the JavaFX thread.
     */
    public static void backToStart() {
        final int gen = flowGeneration.incrementAndGet();
        final List<Thread> threads = new ArrayList<>();
        for (Map.Entry<Thread, Integer> entry : activeFlowThreads.entrySet()) {
            if (entry.getKey() != null) {
                threads.add(entry.getKey());
            }
        }
        activeFlowThreads.clear();
        for (Thread thread : threads) {
            if (thread != Thread.currentThread()) {
                thread.interrupt();
            }
        }
        Thread restart = new Thread(new Runnable() {
            @Override
            public void run() {
                // Give the cancelled flow a moment to unwind so its cleanup
                // cannot interfere with the fresh root screen.
                for (Thread thread : threads) {
                    try {
                        thread.join(1500);
                    } catch (InterruptedException ignored) {
                    }
                }
                Platform.runLater(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != flowGeneration.get()) {
                            return;
                        }
                        WindowManager.resetMainContent();
                        DeviceManager.clearMessageReceivers();
                        startFlow(ActionsStatic.MOD_CHOOSE_SCREEN(), gen);
                    }
                });
            }
        }, "XmtBackToStart");
        restart.setDaemon(true);
        restart.start();
    }
}
