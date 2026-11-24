package org.ywzj.vehicle.api.custom;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.Optional;

public interface IStructureModelManager {
    Map<Identifier, BedrockModel> getStructureModels();

    Optional<BedrockModel> getStructureModel(Identifier location);
}
