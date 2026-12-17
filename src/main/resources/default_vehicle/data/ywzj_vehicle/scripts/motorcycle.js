function tick() {
    const braking = context.getControlUnit().backward && context.getForwardSpeed() > 0
    context.setPartOn("taillight", braking)
}
