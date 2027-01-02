function tick() {
    const running = context.isEngineOn() && !context.isDestroyed() && context.getPower() > 0
    const starting = !context.hasPower()
    const on = running && (starting ? context.tickCount() % 8 < 4 : context.tickCount() % 20 < 7)
    context.setPartOn("navigation_light_front_left", on)
    context.setPartOn("navigation_light_front_right", on)
    context.setPartOn("navigation_light_rear_left", on)
    context.setPartOn("navigation_light_rear_right", on)
}
