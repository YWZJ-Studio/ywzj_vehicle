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
    return builder
}
