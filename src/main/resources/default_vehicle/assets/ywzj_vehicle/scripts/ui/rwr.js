let rwrPanel
let lastAlert
let sourceLength = 0

function setupRwr(ui) {
    const doc = ui.getDocument()
    const body = doc.body
    const sourceStyle = doc.getElementById("source").getComputedStyle()
    const width = ui.getWidth()
    const height = ui.getHeight()
    const size = Math.min(width, height)
    const scale = size / 320
    const x = (width - size) / 2
    const y = (height - size) / 2
    ui.setStyle("readouts", "transform", "translate(" + x + "px," + y + "px) scale(" + scale + ")")
    const ink = String(body.getCustomProperty("--ink"))
    return {
        width, height, scale, ink,
        sourceWidth: parseFloat(sourceStyle.width),
        sourceFont: parseFloat(sourceStyle.fontSize),
        screen: String(body.getCustomProperty("--screen")),
        grid: body.getCustomProperty("--grid"),
        frame: body.getCustomProperty("--frame"),
        alerts: {
            RADAR_SEARCH: { level: 1, label: "SCAN", style: "search", color: ink },
            RADAR_LOCK: { level: 2, label: "LOCK", style: "lock", color: String(body.getCustomProperty("--lock")) },
            MISSILE_LAUNCH: { level: 3, label: "MSL", style: "missile", color: String(body.getCustomProperty("--missile")) }
        }
    }
}

function updateReadouts(ui, primary) {
    const alert = primary ? primary.alert : null
    if (alert !== lastAlert) {
        ui.getDocument().body.setClassName(alert ? alert.style : "idle")
        ui.setText("alert", alert ? alert.label : "")
        lastAlert = alert
    }
    const bearing = primary ? (Math.round(primary.bearing) + 360) % 360 : 0
    ui.setText("bearing", primary ? ("00" + bearing).slice(-3) + "°" : "")
    const source = primary && primary.info !== alert.label ? primary.info : ""
    ui.setText("source", source)
    if (source && source.length !== sourceLength) {
        sourceLength = source.length
        const limit = rwrPanel.sourceWidth
        const width = sourceLength * rwrPanel.sourceFont * 2 / 3
        const scale = Math.min(1, limit / width)
        const offset = (Math.min(width, limit) - limit) / 2 + rwrPanel.sourceFont / 18 * scale
        ui.setStyle("source", "transform", "translateX(" + offset + "px) scaleX(" + scale + ")")
    }
}

function rwrScope(g) {
    g.setStrokeStyle(rwrPanel.grid)
    g.setLineWidth(2)
    g.beginPath()
    g.arc(0, 0, 66, 0, Math.PI * 2)
    for (let i = 0; i < 4; i++) {
        let x = Math.cos(i * Math.PI / 2)
        let y = Math.sin(i * Math.PI / 2)
        g.moveTo(x * 28, y * 28)
        g.lineTo(x * 128, y * 128)
    }
    g.stroke()
    g.setStrokeStyle(rwrPanel.frame)
    g.setLineWidth(3)
    g.beginPath()
    g.arc(0, 0, 128, 0, Math.PI * 2)
    for (let i = 0; i < 36; i++) {
        let x = Math.cos(i * Math.PI / 18)
        let y = Math.sin(i * Math.PI / 18)
        let outer = i % 3 === 0 ? 141 : 133
        g.moveTo(x * 128, y * 128)
        g.lineTo(x * outer, y * outer)
    }
    g.stroke()

    // 机头朝上，方位随本机姿态变化，不跟随视角。
    g.setFillStyle(rwrPanel.ink)
    g.beginPath()
    g.moveTo(-9, -143)
    g.lineTo(9, -143)
    g.lineTo(0, -126)
    g.fill()
    g.beginPath()
    for (let side = -1; side <= 1; side += 2) {
        g.moveTo(0, -21)
        g.lineTo(side * 4, -8)
        g.lineTo(side * 19, 1)
        g.lineTo(side * 19, 6)
        g.lineTo(side * 4, 3)
        g.lineTo(side * 3, 12)
        g.lineTo(side * 9, 16)
        g.lineTo(side * 9, 19)
        g.lineTo(0, 17)
        g.closePath()
    }
    g.fill()
}

function rwrSymbol(g, contact) {
    const alert = contact.alert
    const x = contact.x
    const y = contact.y
    g.setStrokeStyle(alert.color)
    g.setLineWidth(4)
    g.beginPath()
    if (alert.level === 3) {
        g.arc(x, y, 27, 0, Math.PI * 2)
        g.setFillStyle(rwrPanel.screen)
        g.fill()
        g.beginPath()
        g.moveTo(x, y - 22)
        g.lineTo(x + 22, y + 17)
        g.lineTo(x - 22, y + 17)
        g.closePath()
        g.setFillStyle(alert.color)
        g.fill()
        return
    }
    if (alert.level === 2) {
        g.moveTo(x, y - 24)
        g.lineTo(x + 24, y)
        g.lineTo(x, y + 24)
        g.lineTo(x - 24, y)
        g.closePath()
    } else {
        g.arc(x, y, 18, 0, Math.PI * 2)
    }
    g.setFillStyle(rwrPanel.screen)
    g.fill()
    g.stroke()
}

function render(context, ui) {
    const rwr = context.getRwr()
    if (!rwr) return false
    if (!rwrPanel) rwrPanel = setupRwr(ui)
    const targets = rwr.targets()
    if (!targets && lastAlert === null) return
    const g = ui.getContext2D("rwr")
    function label(text, x, y, height, color, maxWidth) {
        // 原版数字在 9 像素行高下占 6 像素，长代号只压缩横向。
        const width = text.length * height * 2 / 3
        const fit = maxWidth && width > maxWidth
        if (fit) {
            g.save()
            g.translate(x, y)
            g.scale(maxWidth / width, 1)
            x = y = 0
        }
        ui.drawMinecraftText("rwr", text, x + height / 18, y + height / 9, height, parseInt(color.slice(1), 16))
        if (fit) g.restore()
    }
    const contacts = []
    for (let target = targets; target; target = target.next()) {
        let alert = rwrPanel.alerts[String(target.type())]
        if (!alert) continue
        let bearing = target.azimuth()
        let angle = bearing * Math.PI / 180
        // 沿用屏幕 RWR 的 512 格量程，给中心机标和外圈留出空间。
        let distance = target.distance()
        let radius = Math.max(54, Math.min(102, distance * 102 / 512))
        contacts.push({
            alert: alert, info: String(target.info() || "").trim() || "?", bearing: bearing, distance: distance,
            x: Math.sin(angle) * radius, y: -Math.cos(angle) * radius
        })
    }
    // 同方向重叠时，优先显示级别高、距离近的告警。
    contacts.sort((a, b) => a.alert.level - b.alert.level || b.distance - a.distance)
    updateReadouts(ui, contacts[contacts.length - 1])
    g.reset()
    g.setFillStyle(rwrPanel.screen)
    g.fillRect(0, 0, rwrPanel.width, rwrPanel.height)
    g.save()
    g.translate(rwrPanel.width / 2, rwrPanel.height / 2)
    g.scale(rwrPanel.scale, rwrPanel.scale)
    rwrScope(g)
    for (let i = 0; i < contacts.length; i++) {
        let c = contacts[i]
        if (c.alert.level === 1) continue
        g.setStrokeStyle(c.alert.color)
        g.setLineWidth(3)
        g.beginPath()
        let start = 24 / Math.hypot(c.x, c.y)
        g.moveTo(c.x * start, c.y * start)
        g.lineTo(c.x, c.y)
        g.stroke()
    }
    for (let i = 0; i < contacts.length; i++) {
        let c = contacts[i]
        rwrSymbol(g, c)
        // 原版文字在画布上方统一绘制，不给被高优先级符号遮住的目标叠字。
        let covered = false
        for (let j = i + 1; j < contacts.length; j++) {
            if (Math.hypot(contacts[j].x - c.x, contacts[j].y - c.y) < 36) {
                covered = true
                break
            }
        }
        if (covered) continue
        if (c.alert.level === 3) {
            label("!", c.x, c.y + 4, 22, rwrPanel.screen)
        } else {
            let code = c.info.slice(c.info.lastIndexOf("-") + 1) || "?"
            label(code, c.x, c.y, 18, c.alert.color, 26)
        }
    }
    g.restore()
}
