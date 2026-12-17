function tick() {
    context.setPartOn("strobe_light", context.isEngineOn() && context.tickCount() % 20 < 2)
}
