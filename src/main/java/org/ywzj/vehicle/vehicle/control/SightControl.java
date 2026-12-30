package org.ywzj.vehicle.vehicle.control;

import net.minecraft.util.Mth;
import org.ywzj.vehicle.client.resource.vehicle.SightDisplay;
import org.ywzj.vehicle.client.resource.vehicle.SightDisplayPojo.ReticleScale;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;

import java.util.List;

public final class SightControl {

    public static final int ZEROING_STEP = 50;
    private static final int REPEAT_INTERVAL = 3;
    private static int zeroingDistance;
    public final SightDisplay display;
    public final Reticle reticle;
    public float zeroingOffset = Float.NaN;
    private double startDistance = zeroingDistance;
    private double startTick;

    public SightControl(SightDisplay display) {
        this.display = display;
        this.reticle = new Reticle(display == null ? List.of() : display.getReticleScales());
    }

    private void adjust(boolean increase, double tick) {
        int distance = zeroingDistance + (increase ? ZEROING_STEP : -ZEROING_STEP);
        if (distance < 0) {
            return;
        }
        startDistance = distanceAt(tick);
        startTick = tick;
        zeroingDistance = distance;
        reticle.updateScale();
        LocalVehiclePlayer.instance.sendMessage("tips.zeroing", distance);
    }

    private double distanceAt(double tick) {
        double progress = Math.max(0, (tick - startTick) / REPEAT_INTERVAL);
        return progress >= 1 ? zeroingDistance : Mth.lerp(progress, startDistance, zeroingDistance);
    }

    public void beginFrame(double frameTick) {
        reticle.displayZeroingDistance = distanceAt(frameTick);
    }

    public static final class Input {

        private static final int INITIAL_DELAY = 7;
        private SightControl target;
        private int ticksUntilRepeat;

        void press(SightControl sight, boolean increase, double frameTick) {
            if (sight == null) {
                return;
            }
            target = sight;
            target.adjust(increase, frameTick);
            ticksUntilRepeat = INITIAL_DELAY;
        }

        void tick(SightControl sight, boolean increase, boolean decrease, int tick) {
            if (target == null) {
                return;
            }
            if (target != sight || (!increase && !decrease)) {
                release();
            } else if (increase && decrease) {
                ticksUntilRepeat = INITIAL_DELAY;
            } else if (--ticksUntilRepeat == 0) {
                target.adjust(increase, tick);
                ticksUntilRepeat = REPEAT_INTERVAL;
            }
        }

        public void release() {
            target = null;
        }

    }

    public static final class Reticle {

        private final List<ReticleScale> scales;
        private double displayZeroingDistance = zeroingDistance;
        private int index;
        private int step;

        private Reticle(List<ReticleScale> scales) {
            this.scales = scales;
            updateScale();
        }

        private void updateScale() {
            index = 0;
            step = zeroingDistance / ZEROING_STEP;
            while (index < scales.size()) {
                int maxStep = scales.get(index).maxStep();
                if (step <= maxStep || index + 1 == scales.size()) {
                    step = Math.min(step, maxStep);
                    break;
                }
                step -= maxStep + 1;
                index++;
            }
        }

        public int getZeroingDistance() {
            return zeroingDistance;
        }

        public double getDisplayZeroingDistance() {
            return displayZeroingDistance;
        }

        public String getScaleId() {
            return scales.isEmpty() ? "" : scales.get(index).id();
        }

        public int getReticleStep() {
            return step;
        }

    }

}
