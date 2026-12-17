package org.ywzj.vehicle.client.render.animation.context;

import com.maydaymemory.mae.basic.Keyframe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import org.ywzj.vehicle.vehicle.context.BaseScriptContext;

public class EntityContext<T extends Entity, S extends BaseScriptContext> extends BaseAnimationContext {

    protected final T entity;
    protected final S scriptContext;

    public EntityContext(T entity, S scriptContext) {
        this.entity = entity;
        this.scriptContext = scriptContext;
        this.getAnimationRunners().setSoundProcessor(this::processSounds);
    }

    @Override
    public S getScriptContext() {
        return scriptContext;
    }

    public void processSounds(Iterable<Keyframe<ResourceLocation>> sounds) {
        for (Keyframe<ResourceLocation> keyframe : sounds) {
            ResourceLocation soundLocation = keyframe.getValue();
            SoundEvent soundEvent = SoundEvent.createVariableRangeEvent(soundLocation);
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), soundEvent, entity.getSoundSource(), 1.0F, 1.0F);
        }
    }

    public T getEntity() {
        return entity;
    }

}
