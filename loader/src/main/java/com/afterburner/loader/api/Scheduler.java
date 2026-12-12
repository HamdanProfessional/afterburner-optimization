package com.afterburner.loader.api;

public interface Scheduler {
    Task runLater(int delayTicks, Runnable task);

    Task runRepeating(int delayTicks, int periodTicks, Runnable task);

    void runOnMainThread(Runnable task);

    void cancelAll();

    interface Task {
        void cancel();

        boolean isCancelled();
    }
}
