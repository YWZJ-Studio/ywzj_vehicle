package org.ywzj.vehicle.vehicle.context;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.ywzj.vehicle.api.scripts.math.ScriptVec3;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.vehicle.control.ControlUnit;
import org.ywzj.vehicle.vehicle.part.*;
import org.ywzj.vehicle.vehicle.weapon.AbstractVehicleWeapon;
import org.ywzj.vehicle.vehicle.weapon.VehicleWeaponAgent;

import java.util.List;
import java.util.Optional;

public class VehicleScriptContext<E extends AbstractVehicle> extends BaseScriptContext {

    protected final E entity;

    public VehicleScriptContext(E entity) {
        this.entity = entity;
    }

    public E getEntity() {
        return entity;
    }

    public ControlUnit getControlUnit() {
        return entity.controlUnit;
    }

    public int tickCount() {
        return entity.tickCount;
    }

    public double getStructureLength() {
        return entity.getStructureLength();
    }

    public boolean hasSuspension() {
        return entity.hasSuspension();
    }

    public double getSuspensionOffset(String id) {
        if (!(entity.getPartUnit(id).orElse(null) instanceof SuspensionUnit<?> suspension)) {
            return 0;
        }
        var group = suspension.getStructureGroup();
        return group == null ? 0 : Mth.lerp(getPartialTick(), group.offsetO.y, group.offset.y);
    }

    public int passengerCapacity() {
        return entity.passengerCapacity();
    }

    public double getContainerFillRate() {
        return entity.getContainerFillRate();
    }

    public boolean isDestroyed() {
        return entity.isDestroyed();
    }

    public void setDestroyed() {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setDestroyed();
    }

    public double getX() {
        return entity.getX();
    }

    public double getY() {
        return entity.getY();
    }

    public double getZ() {
        return entity.getZ();
    }

    public ScriptVec3 getPosition() {
        return ScriptVec3.of(entity.position());
    }

    public ScriptVec3 getDeltaMovement() {
        return ScriptVec3.of(entity.getDeltaMovement());
    }

    public double getSpeed() {
        return entity.getDeltaMovement().length();
    }

    public float getOverload() {
        return entity.getOverload();
    }

    public boolean isOnGround() {
        return entity.onGround();
    }

    public float getXRot() {
        return entity.getXRot();
    }

    public void setXRot(float rot) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setXRot(rot);
    }

    public float getYRot() {
        return entity.getYRot();
    }

    public void setYRot(float rot) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setYRot(rot);
    }

    public float getZRot() {
        return entity.getZRot();
    }

    public void setZRot(float rot) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setZRot(rot);
    }

    public float getViewXRot() {
        return entity.getViewXRot(getPartialTick());
    }

    public float getViewYRot() {
        return entity.getViewYRot(getPartialTick());
    }

    public float getViewZRot() {
        return entity.getViewZRot(getPartialTick());
    }

    public boolean isViewZoomed() {
        return entity.isViewZoomed();
    }

    public void toggleViewZoom() {
        entity.toggleViewZoom();
    }

    public float getEnergy() {
        return entity.getEnergy();
    }

    public void setEnergy(float amount) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setEnergy(amount);
    }

    public float addEnergy(float amount) {
        if (entity.level().isClientSide()) {
            return amount;
        }
        return entity.addEnergy(amount);
    }

    public boolean hasPower() {
        return entity.hasPower();
    }

    public float getPower() {
        return entity.getPower();
    }

    public void setPower(float power) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setPower(power);
    }

    public boolean isEngineOn() {
        return entity.isEngineOn();
    }

    public void toggleEngine() {
        toggleEngine(null);
    }

    public void toggleEngine(Boolean on) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.toggleEngine(on);
    }

    public float getEngineSpeed() {
        return entity.getEngineSpeed();
    }

    public void setEngineSpeed(float engineSpeed) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setEngineSpeed(engineSpeed);
    }

    public boolean hasConfiguredGears() {
        return entity.hasConfiguredGears();
    }

    public int getGear() {
        return entity.getGear();
    }

    public void setGear(int gear) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setGear(gear);
    }

    public void shiftGear(boolean up) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.shiftGear(up);
    }

    public boolean areAllLightsOn(String group) {
        return entity.areAllLightsOn(group);
    }

    public void setLightsOn(String group, boolean on) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.setLightsOn(group, on);
    }

    public void setLightColor(String id, double red, double green, double blue) {
        if (entity.level().isClientSide() || !(red >= 0 && red <= 1 && green >= 0 && green <= 1 && blue >= 0 && blue <= 1)) {
            return;
        }
        entity.getPartUnit(id).ifPresent(part -> {
            if (part instanceof LightUnit light) {
                light.setColor(new Vec3(red, green, blue));
            }
        });
    }

    public boolean hasOwner(String id) {
        return entity.getPartUnit(id).map(part -> part.getOwner() != null).orElse(false);
    }

    public boolean isPartDestroyed(String id) {
        return entity.getPartUnit(id).map(PartUnit::isDestroyed).orElse(false);
    }

    public boolean isPartDetached(String id) {
        return entity.getPartUnit(id).map(PartUnit::isDetached).orElse(false);
    }

    public float getPartXRot(String id) {
        return entity.getPartUnit(id).map(part -> {
            if (part instanceof RotatableUnit<?> rotatable) {
                return rotatable.getViewXRot(getPartialTick());
            }
            return 0f;
        }).orElse(0f);
    }

    public float getPartYRot(String id) {
        return entity.getPartUnit(id).map(part -> {
            if (part instanceof RotatableUnit<?> rotatable) {
                return rotatable.getViewYRot(getPartialTick());
            }
            return 0f;
        }).orElse(0f);
    }

    public boolean isPartOn(String id) {
        return entity.getPartUnit(id).map(part -> {
            if (part instanceof SwitchableUnit<?> switchableUnit) {
                return switchableUnit.isOn();
            }
            return false;
        }).orElse(false);
    }

    public void setPartOn(String id, boolean on) {
        if (entity.level().isClientSide()) {
            return;
        }
        entity.getPartUnit(id).ifPresent(part -> {
            if (part instanceof SwitchableUnit<?> switchableUnit && switchableUnit.isOn() != on) {
                switchableUnit.setOn(on);
            }
        });
    }

    public String getWeaponName(String id, int weaponIndex) {
        Optional<PartUnit<?>> partUnitOptional = entity.getPartUnit(id);
        if (partUnitOptional.isEmpty()) {
            return "";
        }
        if (partUnitOptional.get() instanceof WeaponUnit weaponUnit) {
            List<AbstractVehicleWeapon<?>> indexedWeapons = weaponUnit.getIndexedWeapons();
            if (weaponIndex >= 0 && weaponIndex < indexedWeapons.size()) {
                AbstractVehicleWeapon<?> weapon = indexedWeapons.get(weaponIndex);
                if (weapon instanceof VehicleWeaponAgent weaponAgent) {
                    return weaponAgent.getWeaponUnit().getCurrentWeapon().get().getDisplayName().getString();
                }
                return weapon.getDisplayName().getString();
            }
        }
        return "";
    }

    public int getWeaponRemainAmmo(String id, int weaponIndex) {
        Optional<PartUnit<?>> partUnitOptional = entity.getPartUnit(id);
        if (partUnitOptional.isEmpty()) {
            return 0;
        }
        if (partUnitOptional.get() instanceof WeaponUnit weaponUnit) {
            List<AbstractVehicleWeapon<?>> indexedWeapons = weaponUnit.getIndexedWeapons();
            if (weaponIndex >= 0 && weaponIndex < indexedWeapons.size()) {
                AbstractVehicleWeapon<?> weapon = indexedWeapons.get(weaponIndex);
                if (weapon instanceof VehicleWeaponAgent weaponAgent) {
                    return weaponAgent.getWeaponUnit().getCurrentWeapon().get().getRemainAmmo();
                }
                return weapon.getRemainAmmo();
            }
        }
        return 0;
    }

    public void playSound(String soundId, float volume, float pitch) {
        playSound(soundId, volume, pitch, false);
    }

    public void playSound(String soundId, float volume, float pitch, boolean loop) {
        playSound(soundId, volume, pitch, loop, 0, false, false);
    }

    public void playSound(String soundId, float volume, float pitch, int fadeTicks, boolean fadeIn, boolean fadeOut) {
        playSound(soundId, volume, pitch, false, fadeTicks, fadeIn, fadeOut);
    }

    public void playSound(String soundId, float volume, float pitch, boolean loop, int fadeTicks, boolean fadeIn, boolean fadeOut) {
        if (!Float.isFinite(volume) || volume <= 0 || !Float.isFinite(pitch) || pitch <= 0) {
            return;
        }
        SoundEvent sound = resolveSound(soundId);
        if (sound == null) {
            return;
        }
        entity.playVehicleSound(sound, Vec3.ZERO, volume, 1f, pitch, loop, Math.max(0, fadeTicks), fadeIn, fadeOut, true);
    }

    public void stopSound(String soundId) {
        SoundEvent sound = resolveSound(soundId);
        if (sound == null) {
            return;
        }
        entity.playVehicleSound(sound, false);
    }

    private static SoundEvent resolveSound(String soundId) {
        if (soundId == null || soundId.isBlank()) {
            return null;
        }
        ResourceLocation location = ResourceLocation.tryParse(soundId);
        if (location == null || location.getPath().isEmpty()) {
            return null;
        }
        return SoundEvent.createVariableRangeEvent(location);
    }

}
