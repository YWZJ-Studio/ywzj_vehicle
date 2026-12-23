const missiles = ["missile_left_1", "missile_right_1", "missile_left_2", "missile_right_2", "missile_left_3", "missile_right_3", "missile_left_4", "missile_right_4"]

function updateBones(context) {
    const previousPropellerRotation = context.getFloat("propellerRotation", 0)
    const propellerRotation = (previousPropellerRotation + context.getPower() / 5) % 360
    context.setFloat("propellerRotation", propellerRotation)

    const builder = createPoseBuilder()
    builder.setRotation("z10w_top", 0, -propellerRotation, 0)
    builder.setRotation("z10w_tail", -propellerRotation * 5, 0, 0)

    builder.setRotation("z10w_camera", context.getPartXRot("sighting_system"), context.getPartYRot("sighting_system"), 0)
    builder.setRotation("z10w_canno", context.getPartXRot("auto_cannon"), context.getPartYRot("auto_cannon"), 0)

    let remainMissiles = context.getWeaponRemainAmmo("sighting_system", 1)
    for (let i = 0; i < missiles.length; i++) {
        if (i < missiles.length - remainMissiles) {
            builder.hideBone(missiles[i])
        }
    }

    // 保留悬挂父骨骼，位移由悬挂组件处理
    builder.setTranslation("strut_left", 0, 0, 0)
    builder.setTranslation("strut_right", 0, 0, 0)
    builder.setTranslation("strut_tail", 0, 0, 0)

    rollWheel(context, builder, "suspension_left", "wheel_left", 5.006, 1)
    rollWheel(context, builder, "suspension_right", "wheel_right", 5.006, 1)
    rollWheel(context, builder, "suspension_tail", "wheel_tail", 3.129, 1)
    return builder
}
