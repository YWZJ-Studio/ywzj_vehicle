package org.ywzj.vehicle.custom.part;

import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.custom.part.data.*;
import org.ywzj.vehicle.custom.serialize.GsonUtil;
import org.ywzj.vehicle.vehicle.part.*;

public class PartUnitTypes {

    public static final PartUnitType<PartUnit<PartUnitData>, PartUnitData> GENERIC =
            PartUnitType.Builder.of(YwzjVehicle.modLocation("generic"))
                    .setFactory(PartUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, PartUnitPojo.class);
                        return new PartUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<SwitchableUnit<SwitchableUnitData>, SwitchableUnitData> SWITCHABLE =
            PartUnitType.Builder.<SwitchableUnit<SwitchableUnitData>, SwitchableUnitData>of(YwzjVehicle.modLocation("switchable"))
                    .setFactory(SwitchableUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, SwitchableUnitPojo.class);
                        return new SwitchableUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<RotatableUnit<RotatableUnitData>, RotatableUnitData> ROTATABLE =
            PartUnitType.Builder.<RotatableUnit<RotatableUnitData>, RotatableUnitData>of(YwzjVehicle.modLocation("rotatable"))
                    .setFactory(RotatableUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, RotatableUnitPojo.class);
                        return new RotatableUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<DoorUnit, DoorUnitData> DOOR =
            PartUnitType.Builder.<DoorUnit, DoorUnitData>of(YwzjVehicle.modLocation("door"))
                    .setFactory(DoorUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, DoorUnitPojo.class);
                        return new DoorUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<LandingGearUnit, LandingGearUnitData> LANDING_GEAR =
            PartUnitType.Builder.<LandingGearUnit, LandingGearUnitData>of(YwzjVehicle.modLocation("landing_gear"))
                    .setFactory(LandingGearUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, LandingGearUnitPojo.class);
                        return new LandingGearUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<AirbrakeUnit, AirbrakeUnitData> AIRBRAKE =
            PartUnitType.Builder.<AirbrakeUnit, AirbrakeUnitData>of(YwzjVehicle.modLocation("airbrake"))
                    .setFactory(AirbrakeUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, AirbrakeUnitPojo.class);
                        return new AirbrakeUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<WeaponBayUnit, SwitchableUnitData> WEAPON_BAY =
            PartUnitType.Builder.<WeaponBayUnit, SwitchableUnitData>of(YwzjVehicle.modLocation("weapon_bay"))
                    .setFactory(WeaponBayUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, SwitchableUnitPojo.class);
                        return new SwitchableUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<WeaponUnit, WeaponUnitData> WEAPON =
            PartUnitType.Builder.<WeaponUnit, WeaponUnitData>of(YwzjVehicle.modLocation("weapon"))
                    .setFactory(WeaponUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, WeaponUnitPojo.class);
                        return new WeaponUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<AutoWeaponUnit, WeaponUnitData> AUTO_WEAPON =
            PartUnitType.Builder.<AutoWeaponUnit, WeaponUnitData>of(YwzjVehicle.modLocation("auto_weapon"))
                    .setFactory(AutoWeaponUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, WeaponUnitPojo.class);
                        return new WeaponUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<RadarUnit, RadarUnitData> RADAR =
            PartUnitType.Builder.<RadarUnit, RadarUnitData>of(YwzjVehicle.modLocation("radar"))
                    .setFactory(RadarUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, RadarUnitPojo.class);
                        return new RadarUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<ThrustUnit, RotatableUnitData> THRUST =
            PartUnitType.Builder.<ThrustUnit, RotatableUnitData>of(YwzjVehicle.modLocation("thrust"))
                    .setFactory(ThrustUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, RotatableUnitPojo.class);
                        return new RotatableUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<RopeUnit, RopeUnitData> ROPE =
            PartUnitType.Builder.<RopeUnit, RopeUnitData>of(YwzjVehicle.modLocation("rope"))
                    .setFactory(RopeUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, RopeUnitPojo.class);
                        return new RopeUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<HookUnit, PartUnitData> HOOK =
            PartUnitType.Builder.<HookUnit, PartUnitData>of(YwzjVehicle.modLocation("hook"))
                    .setFactory(HookUnit::new)
                    .setDataSerializer(json -> {
                        var pojo = GsonUtil.GSON.fromJson(json, PartUnitPojo.class);
                        if (!json.getAsJsonObject().has("is_seat")) {
                            pojo.isSeat = false;
                        }
                        return new PartUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<TrackUnit, TrackUnitData> TRACK =
            PartUnitType.Builder.<TrackUnit, TrackUnitData>of(YwzjVehicle.modLocation("track"))
                    .setFactory(TrackUnit::new)
                    .setDataSerializer((json) -> {
                        var pojo = GsonUtil.GSON.fromJson(json, TrackUnitPojo.class);
                        return new TrackUnitData(pojo);
                    })
                    .build();

    public static final PartUnitType<SuspensionUnit<SuspensionUnitData>, SuspensionUnitData> SUSPENSION =
            PartUnitType.Builder.<SuspensionUnit<SuspensionUnitData>, SuspensionUnitData>of(YwzjVehicle.modLocation("suspension"))
                    .setFactory(SuspensionUnit::new)
                    .setDataSerializer(json -> new SuspensionUnitData(GsonUtil.GSON.fromJson(json, SuspensionUnitPojo.class)))
                    .build();

    public static final PartUnitType<LightUnit, LightUnitData> LIGHT =
            PartUnitType.Builder.<LightUnit, LightUnitData>of(YwzjVehicle.modLocation("light"))
                    .setFactory(LightUnit::new)
                    .setDataSerializer(json -> new LightUnitData(GsonUtil.GSON.fromJson(json, LightUnitPojo.class)))
                    .build();

}
