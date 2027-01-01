const RAD = Math.PI / 180
const RADIUS = 430
const RULER_X = -218
let lastWeapon = null
let lastScale = 0
let lastFocal = 0
let lastOffset = 0
let lastDistance = 0

function line(g, x1, y1, x2, y2) {
    g.moveTo(x1, y1)
    g.lineTo(x2, y2)
}

function drawReticle(g, sight, focal, offset) {
    g.save()
    g.clearRect(0, 0, 720, 864)
    g.translate(360, 432)
    g.setStrokeStyle("#000000")
    g.setFillStyle("#000000")
    g.setLineWidth(1.6)
    g.setFont("bold 18px SansSerif")
    g.setTextAlign("right")
    g.setTextBaseline("middle")
    g.beginPath()

    // 横向每小格 4 密位，低倍率时合并刻度
    let spacing = focal * 0.004
    while (spacing < 12) spacing *= 2
    for (let i = 1; i * spacing <= 165; i++) {
        let x = i * spacing
        let h = i % 2 === 0 ? 13 : 8
        line(g, -x, offset - h, -x, offset + h)
        line(g, x, offset - h, x, offset + h)
    }

    // 左尺和中线共用弹道，按前 400 米的间距选择刻度密度
    const span = focal * Math.tan(sight.getZeroingAngle(400) * RAD)
    const step = span >= 64 ? 50 : span >= 32 ? 100 : 200
    let lastY = -Infinity
    let lastLabel = -Infinity
    for (let distance = 0; distance <= 6000; distance += step) {
        let angle = sight.getZeroingAngle(distance) * RAD
        let y = focal * Math.tan(angle)
        if (y > RADIUS || (angle > 0 && y <= lastY)) break
        if (y - lastY < 5) continue
        lastY = y
        let major = distance % (2 * step) === 0
        let half = major ? 9 : 5
        line(g, -half, y, half, y)
        if (y > 350) continue
        let length = major ? 32 : 18
        line(g, RULER_X - length, y, RULER_X + length, y)
        if (major && y > 10 && y - lastLabel >= 20 && y < 315) {
            g.fillText(String(distance / 100), RULER_X - 39, y)
            lastLabel = y
        }
    }
    g.stroke()
    if (span > 0 && sight.getZeroingDistance() > 0) {
        g.fillText(sight.getZeroingDistance() + " m", RULER_X + 28, -20)
    }
    g.restore()
}

function render(context, ui, sight) {
    const scale = Math.min(ui.getWidth(), ui.getHeight()) / 1000
    const focal = ui.getFocalLength() / scale
    if (!(scale > 0 && focal > 0 && isFinite(focal))) return false
    const offset = sight.getZeroingOffset(focal, 1000)
    const weapon = String(sight.getWeaponId())
    const distance = sight.getZeroingDistance()
    if (scale === lastScale && focal === lastFocal && offset === lastOffset
        && weapon === lastWeapon && distance === lastDistance) return true
    if (scale !== lastScale) {
        ui.setStyle("reticle", "transform", "scale(" + scale + ")")
        lastScale = scale
    }

    drawReticle(ui.getContext2D("reticle"), sight, focal, offset)
    lastFocal = focal
    lastOffset = offset
    lastWeapon = weapon
    lastDistance = distance
    return true
}
