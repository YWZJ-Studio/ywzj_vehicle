const ATTITUDE_RAD = Math.PI / 180
const BANK_TICKS = [10, 20, 30, 60]

const PITCH_SCALE = 2.3
// 在原主刻度换档位置（距中心 25°）裁剪，取整让上下边缘对称。
const PITCH_HALF_HEIGHT = Math.floor(25 * PITCH_SCALE)
let pitchLadder = null
let attitudeColors
let lastPitch
let lastRoll

// drawMinecraftText 在画布上方单独绘制，不受 clip 影响。用 5×7 点阵把数字和刻度放到同一路径。
const PITCH_DIGITS = [
    ".###. ..#.. .###. ####. ...#. ##### .###. ##### .###. .###.",
    "#...# .##.. #...# ....# ..##. #.... #.... ....# #...# #...#",
    "#..## ..#.. ....# ....# .#.#. ####. #.... ...#. #...# #...#",
    "#.#.# ..#.. ..##. .###. #..#. ....# ####. ..#.. .###. .####",
    "##..# ..#.. .#... ....# ##### ....# #...# .#... #...# ....#",
    "#...# ..#.. #...# ....# ...#. #...# #...# .#... #...# ....#",
    ".###. ##### ##### ####. ...#. .###. .###. .#... .###. .###."
]

function addPitchLabel(path, angle, x, y) {
    const text = String(angle)
    let left = x + 1 - text.length * 6
    for (let i = 0; i < text.length; i++, left += 12) {
        if (text[i] === "-") {
            path.rect(left, y - 1, 10, 2)
            continue
        }
        let start = Number(text[i]) * 6
        for (let row = 0; row < 7; row++) {
            for (let col = 0; col < 5; col++) {
                if (PITCH_DIGITS[row][start + col] === "#") {
                    path.rect(left + col * 2, y - 7 + row * 2, 2, 2)
                }
            }
        }
    }
}

function createPitchLadder(g) {
    const path = g.createPath2D()
    for (let angle = -90; angle <= 90; angle += 5) {
        if (angle === 0) continue
        let y = -angle * PITCH_SCALE
        if (angle % 10 !== 0) {
            path.rect(-7, y - 1.5, 14, 3)
            continue
        }
        let halfWidth = Math.min(28, 10 + Math.abs(angle) * 0.9)
        path.rect(-halfWidth, y - 2, 2 * halfWidth, 4)
        let labelX = halfWidth + (angle < 0 ? 20 : 15)
        addPitchLabel(path, angle, -labelX, y)
        addPitchLabel(path, angle, labelX, y)
    }
    return path
}

function drawPitchLadder(g, horizon, radius) {
    if (!pitchLadder) pitchLadder = createPitchLadder(g)
    g.save()
    g.beginPath()
    g.rect(-radius, -PITCH_HALF_HEIGHT, 2 * radius, 2 * PITCH_HALF_HEIGHT)
    g.clip()
    g.translate(0, horizon)
    g.fill(pitchLadder)
    g.restore()
}

function drawBankScale(g) {
    g.beginPath()
    for (let i = 0; i < BANK_TICKS.length; i++) {
        let angle = BANK_TICKS[i]
        let inner = angle % 30 === 0 ? 93 : 98
        let x = Math.sin(angle * ATTITUDE_RAD)
        let y = -Math.cos(angle * ATTITUDE_RAD)
        for (let side = -1; side <= 1; side += 2) {
            g.moveTo(side * x * inner, y * inner)
            g.lineTo(side * x * 104, y * 104)
        }
    }
    g.setLineWidth(4)
    g.stroke()
    g.beginPath()
    g.moveTo(-7, -106)
    g.lineTo(7, -106)
    g.lineTo(0, -98)
    g.fill()
}

function drawAttitudeReference(g) {
    g.beginPath()
    g.moveTo(0, -96)
    g.lineTo(-7, -89)
    g.lineTo(7, -89)
    g.closePath()
    g.rect(-6, -6, 12, 12)
    for (let side = -1; side <= 1; side += 2) {
        g.moveTo(side * 146, -4)
        g.lineTo(side * 93, -4)
        g.lineTo(side * 93, 16)
        g.lineTo(side * 102, 16)
        g.lineTo(side * 102, 4)
        g.lineTo(side * 146, 4)
        g.closePath()
    }
    g.setStrokeStyle(attitudeColors.outline)
    g.setLineWidth(4)
    g.stroke()
    g.setFillStyle(attitudeColors.reference)
    g.fill()
}

// 俯仰以抬头为正，滚转以右倾为正，单位均为度。越过垂直姿态时翻转天地。
function drawAttitudeIndicator(ui, id, pitch, roll, x, y, width, height) {
    const g = ui.getContext2D(id)
    pitch = (pitch % 360 + 540) % 360 - 180
    if (Math.abs(pitch) > 90) {
        pitch = Math.sign(pitch) * 180 - pitch
        roll += 180
    }
    const scale = Math.min(width / 330, height / 216)
    const radius = Math.hypot(width, height) / (2 * scale) + 1
    g.save()
    g.beginPath()
    g.rect(x, y, width, height)
    g.clip()
    g.setFillStyle(attitudeColors.sky)
    g.fillRect(x, y, width, height)
    g.translate(x + width / 2, y + height / 2)
    g.scale(scale, scale)

    g.save()
    g.rotate(-roll * ATTITUDE_RAD)
    const horizon = pitch * PITCH_SCALE
    g.setFillStyle(attitudeColors.ground)
    g.fillRect(-radius, horizon, 2 * radius, Math.max(0, radius - horizon))
    g.setFillStyle(attitudeColors.scale)
    g.setStrokeStyle(attitudeColors.scale)
    g.fillRect(-radius, horizon - 2, 2 * radius, 4)
    drawPitchLadder(g, horizon, radius)
    drawBankScale(g)
    g.restore()

    drawAttitudeReference(g)
    g.restore()
}

function render(context, ui) {
    const pitch = -context.getViewXRot()
    const roll = context.getViewZRot()
    if (pitch === lastPitch && roll === lastRoll) return
    if (!attitudeColors) {
        const body = ui.getDocument().body
        attitudeColors = {
            sky: body.getCustomProperty("--sky"),
            ground: body.getCustomProperty("--ground"),
            scale: body.getCustomProperty("--scale"),
            reference: body.getCustomProperty("--reference"),
            outline: body.getCustomProperty("--outline")
        }
    }
    ui.getContext2D("attitude").reset()
    drawAttitudeIndicator(ui, "attitude", pitch, roll, 0, 0, ui.getWidth(), ui.getHeight())
    lastPitch = pitch
    lastRoll = roll
}
