function updateBones(context) {
    context.setBoneIlluminated("illum_wingLB", context.isPartOn("navigation_light_left"))
    context.setBoneIlluminated("illum_wingRB", context.isPartOn("navigation_light_right"))
    context.setBoneIlluminated("tail_strobe", context.isPartOn("strobe_light"))

    const pitchInput = context.getPitchInput()
    const yawInput = context.getYawInput()
    const rollInput = context.getRollInput()

    const builder = createPoseBuilder()
    builder.setRotation("wingLR", -pitchInput * 16, 0, 0)
    builder.setRotation("wingRR", -pitchInput * 16, 0, 0)
    builder.setRotation("wingLB", rollInput * 16, 0, 0)
    builder.setRotation("wingRB", -rollInput * 16, 0, 0)
    builder.setRotation("weiyiR2", 0, -yawInput * 16, 0)
    builder.setRotation("ctrl", -8 * pitchInput, 0, -8 * rollInput)

    // 保留悬挂父骨骼，位移由悬挂组件处理
    builder.setTranslation("strut_nose", 0, 0, 0)
    builder.setTranslation("strut_left", 0, 0, 0)
    builder.setTranslation("strut_right", 0, 0, 0)

    rollWheel(context, builder, "suspension_nose", "wheel_nose", 3.44, -1)
    rollWheel(context, builder, "suspension_left", "wheel_left", 5.21, -1)
    rollWheel(context, builder, "suspension_right", "wheel_right", 5.21, -1)
    return builder
}
