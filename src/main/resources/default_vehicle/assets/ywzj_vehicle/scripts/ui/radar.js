// 横轴为方位角，纵轴为斜距，向上递增
function radarGrid(g, radar, zero) {
    g.setLineWidth(2)
    g.setStrokeStyle("#215f49")
    g.beginPath()
    for (let i = 1; i < 4; i++) {
        let p = 32 + i * 64
        g.moveTo(p, 32)
        g.lineTo(p, 288)
        g.moveTo(32, p)
        g.lineTo(288, p)
    }
    g.stroke()

    g.setStrokeStyle("#4dbc79")
    g.strokeRect(32, 32, 256, 256)
    g.setFillStyle("#4dbc79")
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
    g.setFillStyle("#67ff96")
    g.fillRect(11, top, 3, bottom - top)
    g.fillRect(11, top, 12, 3)
    g.fillRect(11, bottom - 3, 12, 3)
    g.fillRect(11, center - 2, 16, 4)
}

function radarEcho(g, target, x, y) {
    g.setFillStyle("#9affb5")
    if (target.missile()) {
        g.fillRect(x - 4, y - 4, 8, 8)
    } else {
        g.fillRect(x - 10, y - 2, 20, 5)
        if (target.allied()) g.fillRect(x - 10, y - 9, 20, 3)
    }
    if (target.locked()) {
        g.setStrokeStyle("#d6ffdc")
        g.setLineWidth(3)
        g.strokeRect(x - 16, y - 14, 32, 28)
    }
}

function drawRadar(ui, id, radar, x, y, size) {
    const g = ui.getContext2D(id)
    function label(text, x, y) {
        ui.drawMinecraftText(id, String(text), x, y, 22, 0x67ff96)
    }
    const min = radar.minAzimuth()
    const max = radar.maxAzimuth()
    const range = radar.maxDistance()
    function azimuthX(angle) {
        return 32 + (angle - min) * 256 / (max - min)
    }

    g.save()
    g.translate(x, y)
    g.scale(size / 320, size / 320)
    g.setFillStyle("#041710")
    g.fillRect(0, 0, 320, 320)
    if (!radar.active() || !(max > min) || !(range > 0)) {
        label("OFF", 160, 160)
        g.restore()
        return
    }

    radarGrid(g, radar, azimuthX(0))
    const locked = radar.lockedTarget()
    if (!locked) {
        const scan = azimuthX(radar.azimuth())
        g.setFillStyle("#67ff96")
        if (scan >= 32 && scan <= 288) g.fillRect(scan - 2, 32, 4, 256)
    }

    g.save()
    g.beginPath()
    g.rect(28, 28, 264, 264)
    g.clip()
    for (let target = radar.targets(); target; target = target.next()) {
        let px = azimuthX(target.azimuth())
        let py = 288 - target.distance() * 256 / range
        if (px >= 32 && px <= 288 && py >= 32 && py <= 288) radarEcho(g, target, px, py)
    }
    g.restore()

    label(Math.round(min) + "°", 42, 16)
    label(Math.round(range) + "M", 160, 16)
    label(Math.round(max) + "°", 278, 16)
    if (locked) {
        const speed = Math.round(locked.closingSpeed() * 20)
        label("TRK", 40, 307)
        label(Math.round(locked.distance()) + "M", 130, 307)
        label((speed > 0 ? "+" : "") + speed + "M/S", 245, 307)
    } else {
        label("SRC", 40, 307)
        label(radar.type(), 160, 307)
        label("0M", 278, 307)
    }
    g.restore()
}

function render(context, ui) {
    const radar = context.getRadar()
    if (!radar) {
        return false
    }
    ui.getContext2D("radar").reset()
    drawRadar(ui, "radar", radar, 0, 0, Math.min(ui.getWidth(), ui.getHeight()))
}
