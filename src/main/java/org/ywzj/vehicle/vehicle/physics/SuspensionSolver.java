package org.ywzj.vehicle.vehicle.physics;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

public class SuspensionSolver {

    private static final int SUBSTEPS = 8;
    private static final int ITERATIONS = 16;
    private static final double DT = 1.0 / SUBSTEPS;
    private final double inverseMass;
    private final double inversePitchInertia;
    private final double inverseRollInertia;
    private final List<Contact> contacts = new ArrayList<>();
    public final Motion velocity = new Motion();
    public final Motion displacement = new Motion();
    private final Motion correction = new Motion();
    public boolean bodyGrounded;

    public SuspensionSolver(double inverseMass, double inversePitchInertia, double inverseRollInertia) {
        this.inverseMass = inverseMass;
        this.inversePitchInertia = inversePitchInertia;
        this.inverseRollInertia = inverseRollInertia;
    }

    public void addSpring(double verticalArm, double pitchArm, double rollArm, double compression, double minCompression,
                          double maxCompression, double stiffness, double damping) {
        Contact contact = new Contact(verticalArm, pitchArm, rollArm, maxCompression - compression);
        contact.spring = true;
        contact.compression = compression;
        contact.minCompression = minCompression;
        contact.maxCompression = maxCompression;
        contact.stiffness = stiffness;
        contact.velocityResponse = DT * (damping + DT * stiffness);
        contact.denominator = 1 + contact.velocityResponse * contact.inverseEffectiveMass;
        contacts.add(contact);
    }

    public void addBody(double pitchArm, double rollArm, double gap) {
        contacts.add(new Contact(1, pitchArm, rollArm, gap));
    }

    public void solve(double gravity, double pitchAcceleration, double rollAcceleration, double slop) {
        for (int step = 0; step < SUBSTEPS; step++) {
            velocity.y -= gravity * DT;
            velocity.pitch = Mth.clamp(velocity.pitch + pitchAcceleration * DT, -0.08, 0.08);
            velocity.roll = Mth.clamp(velocity.roll + rollAcceleration * DT, -0.08, 0.08);
            for (Contact contact : contacts) {
                contact.prepare();
            }
            iterate(velocity);

            // 穿透修正不计入回弹速度
            correction.y = correction.pitch = correction.roll = 0;
            for (Contact contact : contacts) {
                bodyGrounded |= !contact.spring && contact.limitImpulse > 1.0E-8;
                contact.prepareCorrection(slop);
            }
            iterate(correction);
            displacement.y += (velocity.y + correction.y) * DT;
            displacement.pitch += (velocity.pitch + correction.pitch) * DT;
            displacement.roll += (velocity.roll + correction.roll) * DT;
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
        public double y;
        public double pitch;
        public double roll;
    }

    private class Contact {

        final double verticalArm;
        final double pitchArm;
        final double rollArm;
        final double gap;
        final double inverseEffectiveMass;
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

        Contact(double verticalArm, double pitchArm, double rollArm, double gap) {
            this.verticalArm = verticalArm;
            this.pitchArm = pitchArm;
            this.rollArm = rollArm;
            this.gap = gap;
            inverseEffectiveMass = verticalArm * verticalArm * inverseMass
                    + pitchArm * pitchArm * inversePitchInertia + rollArm * rollArm * inverseRollInertia;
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
            motion.pitch += impulse * pitchArm * inversePitchInertia;
            motion.roll += impulse * rollArm * inverseRollInertia;
            return impulse != 0;
        }

    }

}
