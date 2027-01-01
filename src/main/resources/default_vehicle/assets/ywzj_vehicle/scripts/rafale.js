const magic = ["mod_migic_l", "mod_migic_r"]
const mica = ["mod_mica_em_l", "mod_mica_em_r"]
const gbu12 = ["missile_gbu12", "missile_gbu4", "missile_gbu3", "missile_gbu6", "missile_gbu2", "missile_gbu5"]

function updateBones(context) {
    context.setBoneIlluminated("illum_wing_l", context.isPartOn("navigation_light_left"))
    context.setBoneIlluminated("illum_wing_r", context.isPartOn("navigation_light_right"))
    context.setBoneIlluminated("illum_flash_mid", context.isPartOn("strobe_light"))
    context.setBoneIlluminated("illum_root_l", context.isPartOn("root_navigation_left"))
    context.setBoneIlluminated("illum_root_r", context.isPartOn("root_navigation_right"))
    context.setBoneIlluminated("illum_front_l", context.isPartOn("formation_front_left"))
    context.setBoneIlluminated("illum_front_r", context.isPartOn("formation_front_right"))
    context.setBoneIlluminated("illum_rear_l", context.isPartOn("formation_rear_left"))
    context.setBoneIlluminated("illum_rear_r", context.isPartOn("formation_rear_right"))
    context.setBoneIlluminated("illum_fin_l", context.isPartOn("formation_fin_left"))
    context.setBoneIlluminated("illum_fin_r", context.isPartOn("formation_fin_right"))
    context.setBoneIlluminated("illum_tail_l", context.isPartOn("tail_navigation_left"))
    context.setBoneIlluminated("illum_tail_r", context.isPartOn("tail_navigation_right"))

    const pitchInput = context.getPitchInput()
    const yawInput = context.getYawInput()
    const rollInput = context.getRollInput()

    const builder = createPoseBuilder()
    builder.setRotation("s_wing_l", pitchInput * 16, 0, 0)
    builder.setRotation("s_wing_r", pitchInput * 16, 0, 0)
    builder.setRotation("wing_back1_l", -rollInput * 16, 0, 0)
    builder.setRotation("wing_back1_r", rollInput * 16, 0, 0)
    builder.setRotation("tail3", 0, -yawInput * 16, 0)
    builder.setRotation("ctrl", 8 * pitchInput, 0, 8 * rollInput)
    for (let i = 0; i < magic.length; i++) {
        if (i < magic.length - context.getWeaponRemainAmmo("sighting_system", 1)) {
            builder.hideBone(magic[i])
        }
    }
    for (let i = 0; i < mica.length; i++) {
        if (i < mica.length - context.getWeaponRemainAmmo("sighting_system", 2)) {
            builder.hideBone(mica[i])
        }
    }
    for (let i = 0; i < gbu12.length; i++) {
        if (i < gbu12.length - context.getWeaponRemainAmmo("sighting_system", 3)) {
            builder.hideBone(gbu12[i])
        }
    }

    // 保留悬挂父骨骼，位移由悬挂组件处理
    builder.setTranslation("front_lander2", 0, 0, 0)
    builder.setTranslation("strut_left", 0, 0, 0)
    builder.setTranslation("strut_right", 0, 0, 0)

    rollWheel(context, builder, "suspension_nose", "wheel", 2.875, 1)
    rollWheel(context, builder, "suspension_left", "wheel_left", 6.25, 1)
    rollWheel(context, builder, "suspension_right", "wheel_right", 6.25, 1)
    return builder
}
