function updateBones(context) {
    const pitchInput = context.getPitchInput()
    const rollInput = context.getRollInput()

    const tailL = Math.min(1, Math.max(-1, pitchInput + rollInput)) * 16;
    const tailR = Math.min(1, Math.max(-1, pitchInput - rollInput)) * 16;

    const builder = createPoseBuilder()
    builder.setRotation("ctr_tail_l", tailL, 0, 0)
    builder.setRotation("ctr_tail_r", tailR, 0, 0)

    rollWheel(context, builder, "suspension_nose", "ctr_front_wheel", 5.62, 1)
    rollWheel(context, builder, "suspension_left_1", "wheel_left_1", 9.01, 1)
    rollWheel(context, builder, "suspension_left_2", "ctr_wheel_back_l3", 9.01, 1)
    rollWheel(context, builder, "suspension_right_1", "ctr_wheel_back_r1", 9.01, 1)
    rollWheel(context, builder, "suspension_right_2", "ctr_wheel_back_r2", 9.01, 1)
    return builder
}
