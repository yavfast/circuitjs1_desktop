package com.lushprojects.circuitjs1.client;

/**
 * Measures how fast the simulation runs compared to real time ([SP_EDI_02_04]). The result is
 * updated every {@link #INTERVAL} ms and averaged over the last {@link #WINDOW} ms to keep it
 * steady, or over less when the speed settings changed since then, so it follows the speed bar.
 */
final class SpeedMeter {

    private static final int INTERVAL = 200;
    private static final int WINDOW = 1000;

    /** Real time (ms) and simulated time (s) of the updates in the window, oldest first. */
    private final double[] wall = new double[WINDOW / INTERVAL + 3];
    private final double[] time = new double[wall.length];
    private int count;

    private double speed;
    private double lastTime;
    private double lastStepRate, lastTimeStep;
    /** The settings changed since the last sample. */
    private boolean changed;

    /** @return simulated seconds per real second, or 0 while it is not known */
    double getSpeed() {
        return speed;
    }

    void reset() {
        speed = 0;
        count = 0;
        changed = false;
    }

    /**
     * Called once per frame.
     *
     * @param running  the simulation runs freely (paced by the speed bar)
     * @param now      real time, ms
     * @param t        simulated time, s
     * @param stepRate the speed setting
     * @param timeStep the longest time step, s
     */
    void update(boolean running, double now, double t, double stepRate, double timeStep) {
        if (!running) {
            reset();
            return;
        }
        if (t < lastTime) {
            reset(); // the circuit was reset, or another one was loaded
        }
        lastTime = t;
        if (stepRate != lastStepRate || timeStep != lastTimeStep) {
            lastStepRate = stepRate;
            lastTimeStep = timeStep;
            changed = true;
        }
        if (count > 0 && now - wall[count - 1] < INTERVAL) {
            return;
        }
        // after a change only the interval that holds it counts
        int first = changed && count > 0 ? count - 1 : 0;
        while (count - first > 1 && now - wall[first + 1] >= WINDOW) {
            first++;
        }
        if (count > 0) {
            speed = (t - time[first]) * 1000 / (now - wall[first]);
        }
        // that interval mixes the old speed with the new one: the next result starts after it
        if (changed) {
            first = count;
            changed = false;
        }
        count -= first;
        for (int i = 0; i < count; i++) {
            wall[i] = wall[first + i];
            time[i] = time[first + i];
        }
        wall[count] = now;
        time[count++] = t;
    }
}
