function tick() {
    const on = context.isEngineOn()
    context.setPartOn("navigation_light_left", on)
    context.setPartOn("navigation_light_right", on)
}
