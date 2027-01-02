function updateBones(context) {
    const previousPropellerRotation = context.getFloat("propellerRotation", 0)
    const propellerRotation = (previousPropellerRotation + context.getPower() / 5) % 360
    context.setFloat("propellerRotation", propellerRotation)

    const builder = createPoseBuilder()
    if (!context.isPartOn("navigation_light_front_left")) builder.hideBone("illum_front_left")
    if (!context.isPartOn("navigation_light_front_right")) builder.hideBone("illum_front_right")
    if (!context.isPartOn("navigation_light_rear_left")) builder.hideBone("illum_rear_left")
    if (!context.isPartOn("navigation_light_rear_right")) builder.hideBone("illum_rear_right")

    builder.setRotation("wing1_up", 0, -propellerRotation, 0)
    builder.setRotation("wing4_up", 0, -propellerRotation, 0)
    builder.setRotation("wing2_down", 0, -propellerRotation, 0)
    builder.setRotation("wing3_down", 0, -propellerRotation, 0)
    builder.setRotation("wing1_down", 0, propellerRotation, 0)
    builder.setRotation("wing4_down", 0, propellerRotation, 0)
    builder.setRotation("wing2_up", 0, propellerRotation, 0)
    builder.setRotation("wing3_up", 0, propellerRotation, 0)
    if (context.getCargoRopeLength() > 0) {
        builder.hideBone("rope")
        builder.hideBone("rope_connect")
    }
    return builder
}
