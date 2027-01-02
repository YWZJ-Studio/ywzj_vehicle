let radarPanel
let radarMode

function setupRadar(ui) {
    const body = ui.getDocument().body
    const width = ui.getWidth()
    const height = ui.getHeight()
    const size = Math.min(width, height) * (height > width ? 0.96 : 1)
    const x = (width - size) / 2
    const y = (height - size) / 2
    const scale = size / 320
    ui.setStyle("readouts", "transform", "translate(" + x + "px," + y + "px) scale(" + scale + ")")
    return {
        width, height, x, y, scale,
        screen: body.getCustomProperty("--screen"),
        grid: body.getCustomProperty("--grid"),
        frame: body.getCustomProperty("--frame"),
        ink: body.getCustomProperty("--ink"),
        echo: body.getCustomProperty("--echo"),
        lock: body.getCustomProperty("--lock")
    }
}

// 横轴为方位角，纵轴为斜距，向上递增
function radarGrid(g, radar, zero) {
    g.setLineWidth(2)
    g.setStrokeStyle(radarPanel.grid)
    g.beginPath()
    for (let i = 1; i < 4; i++) {
        let p = 32 + i * 64
        g.moveTo(p, 32)
        g.lineTo(p, 288)
        g.moveTo(32, p)
        g.lineTo(288, p)
    }
    g.stroke()

    g.setStrokeStyle(radarPanel.frame)
    g.strokeRect(32, 32, 256, 256)
    g.setFillStyle(radarPanel.frame)
    for (let i = 0; i <= 8; i++) {
        let p = 32 + i * 32
        let length = i % 2 === 0 ? 12 : 6
        g.fillRect(288, p - 1, length, 2)
        g.fillRect(p - 1, 288, 2, length / 2)
    }
    if (zero >= 32 && zero <= 288) {
        for (let y = 32; y < 288; y += 16) g.fillRect(zero - 1, y, 2, 8)
    }

    const center = 160 - radar.elevation() * 128 / 90
    const half = radar.scanSectorAngle() * 64 / 90
    const top = Math.max(32, center - half)
    const bottom = Math.min(288, center + half)
    g.fillRect(6, 159, 22, 2)
    g.setFillStyle(radarPanel.ink)
    g.fillRect(11, top, 3, bottom - top)
    g.fillRect(11, top, 12, 3)
    g.fillRect(11, bottom - 3, 12, 3)
    g.fillRect(11, center - 2, 16, 4)
}

function radarEcho(g, target, x, y) {
    g.setFillStyle(radarPanel.echo)
    if (target.missile()) {
        g.fillRect(x - 4, y - 4, 8, 8)
    } else {
        g.fillRect(x - 10, y - 2, 20, 5)
        if (target.allied()) g.fillRect(x - 10, y - 9, 20, 3)
    }
    if (target.locked()) {
        g.setStrokeStyle(radarPanel.lock)
        g.setLineWidth(3)
        g.strokeRect(x - 16, y - 14, 32, 28)
    }
}

function render(context, ui) {
    const radar = context.getRadar()
    if (!radar) return false
    if (!radarPanel) radarPanel = setupRadar(ui)

    const min = radar.minAzimuth()
    const max = radar.maxAzimuth()
    const range = radar.maxDistance()
    const active = radar.active() && max > min && range > 0
    const locked = active && radar.lockedTarget()
    const mode = !active ? "off" : locked ? "track" : "search"
    if (mode === "off" && radarMode === mode) return

    if (mode !== radarMode) {
        ui.getDocument().body.setClassName(mode)
        radarMode = mode
    }

    const g = ui.getContext2D("radar")
    g.reset()
    g.setFillStyle(radarPanel.screen)
    g.fillRect(0, 0, radarPanel.width, radarPanel.height)
    if (!active) return

    ui.setText("min-angle", Math.round(min) + "°")
    ui.setText("range", Math.round(range) + "M")
    ui.setText("max-angle", Math.round(max) + "°")
    if (locked) {
        const speed = Math.round(locked.closingSpeed() * 20)
        ui.setText("distance", Math.round(locked.distance()) + "M")
        ui.setText("closing", (speed > 0 ? "+" : "") + speed + "M/S")
    } else {
        ui.setText("type", String(radar.type()))
    }

    function azimuthX(angle) {
        return 32 + (angle - min) * 256 / (max - min)
    }

    g.save()
    g.translate(radarPanel.x, radarPanel.y)
    g.scale(radarPanel.scale, radarPanel.scale)
    radarGrid(g, radar, azimuthX(0))
    if (!locked) {
        const scan = azimuthX(radar.azimuth())
        g.setFillStyle(radarPanel.ink)
        if (scan >= 32 && scan <= 288) g.fillRect(scan - 2, 32, 4, 256)
    }

    g.beginPath()
    g.rect(28, 28, 264, 264)
    g.clip()
    for (let target = radar.targets(); target; target = target.next()) {
        let px = azimuthX(target.azimuth())
        let py = 288 - target.distance() * 256 / range
        if (px >= 32 && px <= 288 && py >= 32 && py <= 288) radarEcho(g, target, px, py)
    }
    g.restore()
}
