package com.fiply.shared;

public interface JobRuns {

    void record(String jobName, Runnable run);
}
