var previousDrive = 0;
var serviceBrake = false;
var applied = false;

function tick() {
    if (context.isDestroyed() || !context.isEngineOn() || !context.hasDriver()) {
        previousDrive = 0;
        serviceBrake = false;
        applied = false;
        return;
    }

    var control = context.getControlUnit();
    var drive = control.holdGear ? 0 : control.forward ? 1 : control.backward ? -1 : 0;
    // A held direction can brake through zero and then accelerate in reverse.
    // Keep the initial braking decision until the input changes.
    if (drive !== previousDrive) {
        serviceBrake = drive * context.getForwardSpeed() < -0.01;
        previousDrive = drive;
    }
    var braking = control.up || serviceBrake;
    if (braking === applied) {
        return;
    }
    applied = braking;
    if (braking) {
        context.stopSound("ywzj_vehicle:air_brake_release");
        context.playSound("ywzj_vehicle:air_brake_apply", 0.8, 0.92, 2, false, true);
    } else {
        context.stopSound("ywzj_vehicle:air_brake_apply");
        context.playSound("ywzj_vehicle:air_brake_release", 0.9, 1.0, 2, false, true);
    }
}
