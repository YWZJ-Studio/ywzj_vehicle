function tick() {
    const on = context.isEngineOn()
    context.setPartOn("root_navigation_left", on)
    context.setPartOn("root_navigation_right", on)
    context.setPartOn("formation_front_left", on)
    context.setPartOn("formation_front_right", on)
    context.setPartOn("formation_rear_left", on)
    context.setPartOn("formation_rear_right", on)
    context.setPartOn("formation_fin_left", on)
    context.setPartOn("formation_fin_right", on)
    context.setPartOn("tail_navigation_left", on)
    context.setPartOn("tail_navigation_right", on)
}
