function tick() {
    const braking = context.getControlUnit().backward && context.getForwardSpeed() > 0
    context.setPartOn("taillight_left", braking)
    context.setPartOn("taillight_right", braking)
}
