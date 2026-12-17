function tick() {
    const reversing = context.getControlUnit().backward && context.getForwardSpeed() < 0
    context.setPartOn("reverse_light_left", reversing)
    context.setPartOn("reverse_light_right", reversing)
}
