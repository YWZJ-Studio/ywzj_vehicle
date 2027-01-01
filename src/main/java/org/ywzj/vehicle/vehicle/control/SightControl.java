package org.ywzj.vehicle.vehicle.control;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.InternalAssets;
import org.ywzj.vehicle.client.resource.vehicle.SightDisplay;
import org.ywzj.vehicle.client.resource.vehicle.SightDisplayPojo.ReticleScale;
import org.ywzj.vehicle.custom.part.data.WeaponUnitData.OpticalSightType;
import org.ywzj.vehicle.vehicle.LocalVehiclePlayer;
import org.ywzj.vehicle.vehicle.part.WeaponUnit;

import java.util.List;

public final class SightControl {

    public static final int ZEROING_STEP = 50;
    private static final int REPEAT_INTERVAL = 3;
    private static int zeroingDistance;
    public final WeaponUnit weaponUnit;
    public final OpticalSightType type;
    public final SightDisplay display;
    public final Reticle reticle;
    public float zeroingOffset = Float.NaN;
    private double startDistance = zeroingDistance;
    private double startTick;
    private float zeroingAngleO;
    private float zeroingAngle;

    public SightControl(WeaponUnit weaponUnit, SightDisplay display) {
        this.weaponUnit = weaponUnit;
        this.type = weaponUnit.getOpticalSightType();
        this.display = display;
        this.reticle = new Reticle(display == null ? List.of() : display.getReticleScales());
        this.zeroingAngle = turretAngle(zeroingDistance);
        this.zeroingAngleO = zeroingAngle;
    }

    @Nullable
    public static SightDisplay resolveDisplay(WeaponUnit unit, LocalVehiclePlayer player) {
        var type = unit.getOpticalSightType();
        ResourceLocation id;
        if (type == OpticalSightType.OPTICAL_SCOPE) {
            id = InternalAssets.OPTICAL_SCOPE_DISPLAY;
        } else if (type == OpticalSightType.CUSTOM) {
            id = unit.getData().getOpticalSightDisplay();
        } else {
            return null;
        }
        return ClientAssetsManager.INSTANCE.getSightDisplay(id)
                .filter(sight -> sight.getUi().matches(unit.getVehicle(), player)).orElse(null);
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

    private boolean usesTurretZeroing() {
        return type == OpticalSightType.CRT || type == OpticalSightType.OPTICAL_SCOPE;
    }

    private float turretAngle(double distance) {
        if (!usesTurretZeroing() || distance <= 0) {
            return 0;
        }
        double sample = Math.max(ZEROING_STEP, distance);
        return (float) (reticle.getZeroingAngle(sample) * (distance / sample));
    }

    public float tickZeroing(int tick) {
        zeroingAngleO = zeroingAngle;
        zeroingAngle = turretAngle(distanceAt(tick));
        return zeroingAngle - zeroingAngleO;
    }

    public void beginFrame(int tick, float partialTick) {
        reticle.displayZeroingDistance = distanceAt(tick + (double) partialTick);
        reticle.displayZeroingAngle = Mth.lerp(partialTick, zeroingAngleO, zeroingAngle);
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

    public final class Reticle {

        private final List<ReticleScale> scales;
        private double displayZeroingDistance = zeroingDistance;
        private float displayZeroingAngle;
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

        public String getWeaponId() {
            var weapon = weaponUnit.getCurrentWeapon().orElse(null);
            var id = weapon == null ? null : weapon.getData().getWeaponId();
            return id == null ? "" : id.toString();
        }

        // 当前主武器在指定距离的归零仰角（度）
        public double getZeroingAngle(double distance) {
            var weapon = weaponUnit.getCurrentWeapon().orElse(null);
            double angle = weapon == null ? 0 : weapon.getZeroingAngle(distance);
            return Double.isFinite(angle) ? angle : 0;
        }

        // 横线和横向分划使用相同的投影及镜缘限位
        public double getZeroingOffset(double focalLength, double shortSide) {
            double angle = displayZeroingAngle;
            double scale = 1;
            if (!usesTurretZeroing()) {
                if (displayZeroingDistance == 0) {
                    return 0;
                }
                double sample = Math.max(ZEROING_STEP, displayZeroingDistance);
                angle = getZeroingAngle(sample);
                scale = displayZeroingDistance / sample;
            }
            return Math.min(Math.tan(Math.toRadians(angle)) * focalLength, shortSide * 0.4) * scale;
        }

        public String getScaleId() {
            return scales.isEmpty() ? "" : scales.get(index).id();
        }

        public int getReticleStep() {
            return step;
        }

    }

}
