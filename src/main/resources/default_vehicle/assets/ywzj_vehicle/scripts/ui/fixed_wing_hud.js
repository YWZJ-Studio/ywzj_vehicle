const RAD = Math.PI / 180
const INK = "#0cda20"
const RGB = parseInt(INK.slice(1), 16)
let hudInk
const DIRECTIONS = ["S", "SW", "W", "NW", "N", "NE", "E", "SE"]
const FIELD = { x: 130, y: 170 }
const MARKER = { halfWidth: 27, top: 24, bottom: 15 }

function line(g, x1, y1, x2, y2) {
    g.moveTo(x1, y1)
    g.lineTo(x2, y2)
}

function stroke(g, width) {
    g.setLineWidth(width)
    g.stroke()
}

function clipRect(g, x, y, w, h) {
    g.beginPath()
    g.rect(x, y, w, h)
    g.clip()
}

function headingTape(g, label, yaw) {
    const halfWidth = 132
    const halfRange = 30
    g.save()
    clipRect(g, 240 - halfWidth, 4, halfWidth * 2, 60)
    g.beginPath()
    for (let tick = Math.ceil((yaw - halfRange) / 5) * 5; tick <= yaw + halfRange; tick += 5) {
        let x = 240 + (tick - yaw) * halfWidth / halfRange
        let major = tick % 15 === 0
        line(g, x, 38, x, major ? 50 : 44)
        if (major && Math.abs(x - 240) <= halfWidth - 32) {
            let angle = (tick % 360 + 360) % 360
            if (angle % 45 === 0) label(DIRECTIONS[angle / 45], x, 22, 24)
            else label(angle > 180 ? angle - 360 : angle, x, 22, 21)
        }
    }
    line(g, 234, 61, 240, 52)
    g.lineTo(246, 61)
    stroke(g, 3)
    g.restore()
}

function scaleTape(g, label, x, yCenter, side, value, step) {
    g.save()
    g.translate(x, yCenter)
    clipRect(g, side < 0 ? -91 : -15, -92, 106, 184)
    g.beginPath()
    line(g, 0, -92, 0, 92)
    const center = Math.floor(value / step)
    for (let i = center - 4; i <= center + 4; i++) {
        if (side < 0 && i < 0) {
            continue
        }
        let y = (value / step - i) * 29
        let major = i % 2 === 0
        line(g, 0, y, side * (major ? 13 : 7), y)
        if (major && Math.abs(y) <= 80) label(i * step, side * 49, y, 22)
    }
    line(g, -side * 12, -7, -side * 2, 0)
    g.lineTo(-side * 12, 7)
    stroke(g, 3)
    g.restore()
}

// 逐个裁剪，避免 evenodd 规则使重叠区域重新可见
function reserve(g, gaps, gap) {
    gaps.push(gap)
    g.beginPath()
    g.rect(-FIELD.x, -FIELD.y, FIELD.x * 2, FIELD.y * 2)
    g.rect(gap.x - gap.w, gap.y - gap.h, gap.w * 2, gap.h * 2)
    g.clip("evenodd")
}

function attitude(g, label, focal, pitch, roll, gaps) {
    g.save()
    g.rotate(-roll)
    g.beginPath()
    const range = Math.atan(Math.hypot(FIELD.x, FIELD.y) / focal) / RAD
    for (let angle = Math.ceil((pitch - range) / 5) * 5; angle <= pitch + range; angle += 5) {
        if (Math.abs(angle) > 90) {
            continue
        }
        let y = focal * Math.tan((pitch - angle) * RAD)
        for (let side = -1; side <= 1; side += 2) {
            if (angle === 0) {
                line(g, side * 26, y, side * 115, y)
            } else {
                if (angle > 0) {
                    line(g, side * 26, y, side * 72, y)
                } else {
                    for (let x = 26; x < 72; x += 17) line(g, side * x, y, side * (x + 12), y)
                }
                line(g, side * 72, y, side * 72, y + (angle > 0 ? 10 : -10))
                let tx = side * 96 * Math.cos(roll) + y * Math.sin(roll)
                let ty = -side * 96 * Math.sin(roll) + y * Math.cos(roll)
                if (gaps.some(gap => Math.abs(tx - gap.x) < gap.w + 19 && Math.abs(ty - gap.y) < gap.h + 14)) {
                    continue
                }
                if (Math.abs(tx) < FIELD.x - 21 && Math.abs(ty) < FIELD.y - 14) label(angle, side * 96, y, 22)
            }
        }
    }
    stroke(g, 3)
    g.restore()
}

const motion = { tick: null, previous: null, current: null }

function flightVelocity(context, velocity) {
    const tick = context.tickCount()
    if (tick !== motion.tick) {
        motion.previous = motion.current && tick === motion.tick + 1 ? motion.current : velocity
        motion.current = velocity
        motion.tick = tick
    }
    const t = context.getPartialTick()
    const a = motion.previous
    const b = motion.current
    return {
        x: a.x + (b.x - a.x) * t,
        y: a.y + (b.y - a.y) * t,
        z: a.z + (b.z - a.z) * t
    }
}

function flightPath(g, focal, v, yaw, pitch, roll) {
    // 机体坐标系中 +Z 向前，-X 向右
    const forward = v.z * Math.cos(yaw) - v.x * Math.sin(yaw)
    const right = -v.x * Math.cos(yaw) - v.z * Math.sin(yaw)
    const up = v.y * Math.cos(pitch) - forward * Math.sin(pitch)
    const depth = forward * Math.cos(pitch) + v.y * Math.sin(pitch)
    if (depth < 0.05) {
        return
    }
    const dx = focal * (right * Math.cos(roll) - up * Math.sin(roll)) / depth
    const dy = focal * (-right * Math.sin(roll) - up * Math.cos(roll)) / depth
    const limit = Math.max(1, Math.abs(dx) / (FIELD.x - MARKER.halfWidth), Math.abs(dy) / (FIELD.y - MARKER.top))
    const x = dx / limit
    const y = dy / limit
    g.beginPath()
    g.arc(x, y, 10, 0, Math.PI * 2)
    line(g, x - 24, y, x - 10, y)
    line(g, x + 10, y, x + 24, y)
    line(g, x, y - 22, x, y - 10)
    if (limit > 1) line(g, x - 9, y + 9, x + 9, y - 9)
    stroke(g, 3.4)
    return { x: x, y: y }
}

function targetBox(g, x, y, r, locked, allied) {
    g.beginPath()
    if (locked) {
        g.rect(x - r, y - r, r * 2, r * 2)
        line(g, x - r - 7, y, x - r, y)
        line(g, x + r, y, x + r + 7, y)
    } else {
        for (let dx = -1; dx <= 1; dx += 2) {
            for (let dy = -1; dy <= 1; dy += 2) {
                line(g, x + dx * (r - 7), y + dy * r, x + dx * r, y + dy * r)
                g.lineTo(x + dx * r, y + dy * (r - 7))
            }
        }
    }
    if (allied) line(g, x - 9, y - r - 7, x + 9, y - r - 7)
    stroke(g, locked ? 3.5 : 2.5)
}

function targetPointer(g, x, y, marker) {
    const sx = Math.abs(x) / (FIELD.x - 15)
    const sy = Math.abs(y) / (FIELD.y - 15)
    const scale = Math.max(sx, sy)
    let px = x / scale
    let py = y / scale
    if (marker && Math.abs(px - marker.x) < MARKER.halfWidth + 16 && Math.abs(py - marker.y) < MARKER.top + 16) {
        if (sx > sy) py = marker.y + (marker.y > 0 ? -MARKER.top - 16 : MARKER.bottom + 16)
        else px = marker.x + (marker.x > 0 ? -1 : 1) * (MARKER.halfWidth + 16)
    }
    g.save()
    g.translate(px, py)
    g.rotate(Math.atan2(y, x))
    g.beginPath()
    line(g, -13, 0, 11, 0)
    line(g, 0, -9, 11, 0)
    g.lineTo(0, 9)
    stroke(g, 3.5)
    g.restore()
    return { x: px, y: py, w: 18, h: 18 }
}

function radarTargets(g, ui, radar, marker, gaps) {
    if (!radar) {
        return
    }
    function draw(target, locked) {
        const p = ui.projectWorld(target.position())
        if (!p) {
            return
        }
        let r = locked ? 21 : 13
        if (marker && Math.hypot(p.x - marker.x, p.y - marker.y) < 16) r = 31
        const w = r + (locked ? 10 : 4)
        const h = r + (target.allied() ? 10 : 4)
        if (Math.abs(p.x) + w > FIELD.x || Math.abs(p.y) + h > FIELD.y) {
            if (locked) reserve(g, gaps, targetPointer(g, p.x, p.y, marker))
            return
        }
        targetBox(g, p.x, p.y, r, locked, target.allied())
        reserve(g, gaps, { x: p.x, y: p.y, w: w, h: h })
    }

    let track = null
    let weapon = null
    const candidates = []
    for (let target = radar.targets(); target; target = target.next()) {
        if (target.locked()) track = target
        else if (target.weaponLocked()) weapon = target
        else if (target.lockable()) candidates.push(target)
    }
    if (track) draw(track, true)
    if (weapon) draw(weapon, true)
    for (let target of candidates) draw(target, false)
    return track || weapon
}

function signed(value) {
    return (value > 0 ? "+" : "") + value
}

function render(context, ui) {
    if (!hudInk) {
        const doc = ui.getDocument()
        const color = String(doc.body.getCustomProperty("--ink") || INK)
        hudInk = { color, rgb: parseInt(color.slice(1), 16) }
        doc.getElementById("readouts").setClassName("active")
    }
    const g = ui.getContext2D("flight")
    const focal = ui.getFocalLength()
    function label(text, x, y, size) {
        ui.drawMinecraftText("flight", String(text), x, y, size, hudInk.rgb)
    }
    const yaw = context.getViewYRot()
    const pitch = -context.getViewXRot()
    const roll = context.getViewZRot() * RAD
    const v = context.getDeltaMovement()
    const speed = context.getSpeed() * 72
    const altitude = context.getY()

    g.reset()
    g.setStrokeStyle(hudInk.color)
    g.setLineCap("round")
    g.setLineJoin("round")

    const centerY = ui.getHeight() / 2
    headingTape(g, label, ui.getCameraYRot())
    scaleTape(g, label, 92, centerY, -1, speed, 20)
    scaleTape(g, label, 388, centerY, 1, altitude, 50)
    g.save()
    g.translate(ui.getWidth() / 2, centerY)
    clipRect(g, -FIELD.x, -FIELD.y, FIELD.x * 2, FIELD.y * 2)
    const marker = flightPath(g, focal, flightVelocity(context, v), yaw * RAD, pitch * RAD, roll)
    const gaps = []
    if (marker) reserve(g, gaps, {
        x: marker.x, y: marker.y + (MARKER.bottom - MARKER.top) / 2,
        w: MARKER.halfWidth, h: (MARKER.top + MARKER.bottom) / 2
    })
    const track = radarTargets(g, ui, context.getRadar(), marker, gaps)
    attitude(g, label, focal, pitch, roll, gaps)
    g.restore()

    ui.setText("speed", String(Math.round(speed)))
    ui.setText("altitude", String(Math.round(altitude)))
    ui.setText("mach", "M " + (speed / 1224).toFixed(2))
    ui.setText("overload", "G " + context.getOverload().toFixed(1))
    ui.setText("range", track ? "R " + Math.round(track.distance()) : "")
    ui.setText("closing", track ? "VC " + signed(Math.round(track.closingSpeed() * 20)) : "")
    ui.setText("throttle", "THR " + Math.round(context.getThrottleLevel()) + "%")
    ui.setText("climb", signed(Math.round(v.y * 20)) + " M/S")
}
