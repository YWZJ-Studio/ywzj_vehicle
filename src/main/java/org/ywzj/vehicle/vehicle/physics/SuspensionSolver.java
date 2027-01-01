package org.ywzj.vehicle.vehicle.physics;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class SuspensionSolver {

    private static final int SUBSTEPS = 8;
    private static final int ITERATIONS = 16;
    private static final double DT = 1.0 / SUBSTEPS;
    private final double inverseMass;
    private final Vec3 inverseInertia;
    private final List<Contact> contacts = new ArrayList<>();
    private final List<VelocityChange> changes = new ArrayList<>();
    public double friction;
    public final Motion velocity = new Motion();
    public final Motion displacement = new Motion();
    private final Motion correction = new Motion();
    public boolean bodyGrounded;

    private record VelocityChange(Vec3 linear, Vec3 angular, double duration) {}

    public SuspensionSolver(double inverseMass, Vec3 inverseInertia) {
        this.inverseMass = inverseMass;
        this.inverseInertia = inverseInertia;
    }

    public void addImpulse(Vec3 impulse, Vec3 angularImpulse, double duration) {
        changes.add(new VelocityChange(impulse.scale(inverseMass), angularImpulse.multiply(inverseInertia), duration));
    }

    public void addSpring(double verticalArm, double pitchArm, double rollArm, double height, double compression,
                          double minCompression, double maxCompression, double stiffness, double damping) {
        Contact contact = new Contact(verticalArm, pitchArm, rollArm, height, maxCompression - compression);
        contact.spring = true;
        contact.compression = compression;
        contact.minCompression = minCompression;
        contact.maxCompression = maxCompression;
        contact.stiffness = stiffness;
        contact.velocityResponse = DT * (damping + DT * stiffness);
        contact.denominator = 1 + contact.velocityResponse * contact.inverseEffectiveMass;
        contacts.add(contact);
    }

    public void addBody(double pitchArm, double rollArm, double height, double gap) {
        contacts.add(new Contact(1, pitchArm, rollArm, height, gap));
    }

    public void solve(double gravity, double pitchAcceleration, double rollAcceleration, double slop) {
        for (int step = 0; step < SUBSTEPS; step++) {
            velocity.y -= gravity * DT;
            velocity.pitch = Mth.clamp(velocity.pitch + pitchAcceleration * DT, -0.08, 0.08);
            velocity.roll = Mth.clamp(velocity.roll + rollAcceleration * DT, -0.08, 0.08);
            applyImpulses(step * DT);
            for (Contact contact : contacts) {
                contact.prepare();
            }
            iterate(velocity);
            if (applyFriction()) {
                iterate(velocity);
            }

            // 穿透修正不计入回弹速度
            correction.y = correction.pitch = correction.roll = 0;
            for (Contact contact : contacts) {
                bodyGrounded |= !contact.spring && contact.limitImpulse > 1.0E-8;
                contact.prepareCorrection(slop);
            }
            iterate(correction);
            displacement.y += (velocity.y + correction.y) * DT;
            displacement.pitch += (velocity.pitch + correction.pitch) * DT;
            displacement.yaw += velocity.yaw * DT;
            displacement.roll += (velocity.roll + correction.roll) * DT;
        }
    }

    private void applyImpulses(double elapsed) {
        for (int i = 0; i < changes.size(); i++) {
            VelocityChange change = changes.get(i);
            double remaining = change.duration - elapsed;
            if (remaining <= 0) {
                continue;
            }
            // 最后一个子步只施加剩余时间对应的冲量
            double fraction = Math.min(DT, remaining) / change.duration;
            velocity.x += change.linear.x * fraction;
            velocity.y += change.linear.y * fraction;
            velocity.z += change.linear.z * fraction;
            velocity.pitch += change.angular.x * fraction;
            velocity.yaw += change.angular.y * fraction;
            velocity.roll += change.angular.z * fraction;
        }
    }

    private boolean applyFriction() {
        if (friction <= 0 || velocity.x == 0 && velocity.z == 0) {
            return false;
        }
        // 按本子步的支撑冲量分配摩擦，穿透修正不参与承力
        double load = 0;
        double x = 0;
        double y = 0;
        double z = 0;
        for (Contact contact : contacts) {
            double impulse = contact.springImpulse + contact.limitImpulse;
            load += impulse * contact.verticalArm;
            x += impulse * contact.rollArm;
            y += impulse * contact.verticalArm * contact.height;
            z -= impulse * contact.pitchArm;
        }
        if (load <= 0) {
            return false;
        }
        double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        double limit = friction * load;
        double required = speed / inverseMass;
        double scale = Math.min(1, limit / required);
        double impulseX = -velocity.x * scale / inverseMass;
        double impulseZ = -velocity.z * scale / inverseMass;
        velocity.x *= 1 - scale;
        velocity.z *= 1 - scale;
        velocity.pitch += y / load * impulseZ * inverseInertia.x;
        velocity.yaw += (z * impulseX - x * impulseZ) / load * inverseInertia.y;
        velocity.roll -= y / load * impulseX * inverseInertia.z;
        if (limit > required && velocity.yaw != 0) {
            resistYaw(x / load, z / load, (limit - required) / load);
        }
        return true;
    }

    // 剩余摩擦力按载荷和到承力中心的距离分配，只抵消偏航
    private void resistYaw(double centerX, double centerZ, double remaining) {
        double moment = 0;
        double radiusSqr = 0;
        for (Contact contact : contacts) {
            double load = (contact.springImpulse + contact.limitImpulse) * contact.verticalArm;
            if (load <= 0) {
                continue;
            }
            double x = contact.rollArm / contact.verticalArm - centerX;
            double z = -contact.pitchArm / contact.verticalArm - centerZ;
            double distanceSqr = x * x + z * z;
            moment += load * distanceSqr;
            radiusSqr = Math.max(radiusSqr, distanceSqr);
        }
        if (radiusSqr > 0) {
            double limit = remaining * moment * inverseInertia.y / Math.sqrt(radiusSqr);
            velocity.yaw -= Mth.clamp(velocity.yaw, -limit, limit);
        }
    }

    private void iterate(Motion motion) {
        for (int iteration = 0; iteration < ITERATIONS; iteration++) {
            boolean changed = false;
            for (int i = 0; i < contacts.size(); i++) {
                Contact contact = contacts.get(i);
                if (motion == velocity && contact.engaged) {
                    changed |= contact.applySpring();
                }
                changed |= contact.applyLimit(motion);
            }
            if (!changed) {
                break;
            }
        }
    }

    public static class Motion {
        public double x;
        public double y;
        public double z;
        public double pitch;
        public double yaw;
        public double roll;
    }

    private class Contact {

        final double verticalArm;
        final double pitchArm;
        final double rollArm;
        final double gap;
        final double inverseEffectiveMass;
        final double height;
        boolean spring;
        boolean engaged;
        double compression;
        double minCompression;
        double maxCompression;
        double stiffness;
        double velocityResponse;
        double denominator;
        double springDrive;
        double springImpulse;
        double minimumVelocity;
        double limitImpulse;

        Contact(double verticalArm, double pitchArm, double rollArm, double height, double gap) {
            this.verticalArm = verticalArm;
            this.pitchArm = pitchArm;
            this.rollArm = rollArm;
            this.height = height;
            this.gap = gap;
            inverseEffectiveMass = verticalArm * verticalArm * inverseMass
                    + pitchArm * pitchArm * inverseInertia.x + rollArm * rollArm * inverseInertia.z;
        }

        double project(Motion motion) {
            return verticalArm * motion.y + pitchArm * motion.pitch + rollArm * motion.roll;
        }

        void prepare() {
            limitImpulse = 0;
            if (spring) {
                double current = compression - verticalArm * displacement.y
                        - pitchArm * displacement.pitch - rollArm * displacement.roll;
                engaged = current >= minCompression;
                springImpulse = 0;
                springDrive = DT * stiffness * Mth.clamp(current, minCompression, maxCompression);
                minimumVelocity = Math.min(0, (current - maxCompression) / DT);
            } else {
                double distance = gap + displacement.y + pitchArm * displacement.pitch + rollArm * displacement.roll;
                minimumVelocity = distance >= 0 ? -distance / DT : 0;
            }
        }

        void prepareCorrection(double slop) {
            limitImpulse = 0;
            double distance = gap + verticalArm * (displacement.y + velocity.y * DT)
                    + pitchArm * (displacement.pitch + velocity.pitch * DT)
                    + rollArm * (displacement.roll + velocity.roll * DT);
            minimumVelocity = distance >= 0 ? -distance / DT
                    : Math.min(spring ? 0.05 : 0.03, Math.max(0, -distance - slop) * 0.2 / DT);
        }

        boolean applySpring() {
            double residual = springDrive - velocityResponse * project(velocity) - springImpulse;
            double next = Math.max(0, springImpulse + residual / denominator);
            double delta = next - springImpulse;
            springImpulse = next;
            return apply(velocity, delta);
        }

        boolean applyLimit(Motion motion) {
            double next = Math.max(0, limitImpulse + (minimumVelocity - project(motion)) / inverseEffectiveMass);
            double delta = next - limitImpulse;
            limitImpulse = next;
            return apply(motion, delta);
        }

        boolean apply(Motion motion, double impulse) {
            motion.y += impulse * verticalArm * inverseMass;
            motion.pitch += impulse * pitchArm * inverseInertia.x;
            motion.roll += impulse * rollArm * inverseInertia.z;
            return impulse != 0;
        }

    }

}
