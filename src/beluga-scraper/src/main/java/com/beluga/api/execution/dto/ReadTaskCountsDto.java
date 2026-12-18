package com.beluga.api.execution.dto;

public class ReadTaskCountsDto {

    private int planned;
    private int active;
    private int completed;
    private int failed;
    private int paused;
    private int stopped;

    public int getPlanned() {
        return planned;
    }

    public void setPlanned(final int planned) {
        this.planned = planned;
    }

    public int getActive() {
        return active;
    }

    public void setActive(final int active) {
        this.active = active;
    }

    public int getCompleted() {
        return completed;
    }

    public void setCompleted(final int completed) {
        this.completed = completed;
    }

    public int getFailed() {
        return failed;
    }

    public void setFailed(final int failed) {
        this.failed = failed;
    }

    public int getPaused() {
        return paused;
    }

    public void setPaused(final int paused) {
        this.paused = paused;
    }

    public int getStopped() {
        return stopped;
    }

    public void setStopped(final int stopped) {
        this.stopped = stopped;
    }
}
