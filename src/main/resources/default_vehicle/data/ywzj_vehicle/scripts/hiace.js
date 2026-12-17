function tick() {
    const backward = context.getControlUnit().backward
    const speed = context.getForwardSpeed()
    const braking = backward && speed > 0
    const reversing = backward && speed < 0
    context.setPartOn("taillight_left", braking)
    context.setPartOn("taillight_right", braking)
    context.setPartOn("reverse_light_left", reversing)
    context.setPartOn("reverse_light_right", reversing)
}
