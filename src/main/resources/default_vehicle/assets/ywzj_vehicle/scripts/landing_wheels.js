// 半径用模型单位，按游戏时间累计转角
function rollWheel(context, builder, id, bone, radius, axis) {
    const tick = context.tickCount()
    const partial = context.getPartialTick()
    const previous = context.getInt(id + ".tick", tick)
    const elapsed = tick - previous + partial - context.getFloat(id + ".partial", partial)
    let angle = context.getFloat(id + ".angle", 0)
    if (elapsed > 0) {
        const contact = context.isSuspensionGrounded(id)
        const target = contact ? context.getLongitudinalSpeed() : 0
        // 接地带转，离地滑转
        const rate = contact ? 0.7 : 0.025
        const speed = context.getFloat(id + ".speed", 0)
        const next = target + (speed - target) * Math.exp(-rate * elapsed)
        const distance = target * elapsed + (speed - next) / rate
        angle = (angle + distance * 16 / radius * 180 / Math.PI) % 360
        context.setFloat(id + ".angle", angle)
        context.setFloat(id + ".speed", Math.abs(next) < 0.0001 ? 0 : next)
    }
    if (elapsed >= 0) {
        context.setInt(id + ".tick", tick)
        context.setFloat(id + ".partial", partial)
    }
    builder.setRotation(bone, axis * angle, 0, 0)
}
