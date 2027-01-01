package org.ywzj.vehicle.client.resource;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakerOptions;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.custom.serialize.GsonUtil;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * 客户端基岩模型烘焙器
 * 在工作线程中读取并烘焙模型，同一轮重载中复用相同资源路径和烘焙参数的烘焙结果
 */
public final class ModelBakery {

    private static final FileToIdConverter FILES = FileToIdConverter.json("models/bedrock");
    private static final AtomicInteger THREAD_ID = new AtomicInteger();
    private static final Executor MODEL_EXECUTOR = Executors.newFixedThreadPool(
            Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() / 2)),
            runnable -> {
                Thread thread = new Thread(runnable, "ywzj-model-baker-" + THREAD_ID.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            }
    );
    public static final Pattern ALL_BONES = Pattern.compile(".*");
    public static final BakerOptions PRESERVE_ALL_BONES = new BakerOptions(Set.of(), Set.of(), Set.of(ALL_BONES), true, false, false);
    private final ResourceManager resources;
    private final Map<BakeKey, CompletableFuture<BakedBedrockModel>> jobs = new HashMap<>();

    private record BakeKey(ResourceLocation modelPath, BakerOptions options) {}

    public ModelBakery(ResourceManager resources) {
        this.resources = resources;
    }

    /**
     * 同一资源的骨骼保留规则可能不同，只共享烘焙参数一致的静态模型
     */
    public CompletableFuture<BakedBedrockModel> bake(@Nullable ResourceLocation modelPath, BakerOptions options) {
        if (modelPath == null) {
            return CompletableFuture.completedFuture(null);
        }
        return jobs.computeIfAbsent(new BakeKey(modelPath, options), key ->
                loadModel(resources, key.modelPath(), pojo -> BakedBedrockModel.bake(pojo, key.options())));
    }

    public CompletableFuture<Void> completion() {
        return CompletableFuture.allOf(jobs.values().toArray(CompletableFuture[]::new));
    }

    static <T> CompletableFuture<T> loadModel(ResourceManager resources, ResourceLocation modelPath,
                                              Function<BedrockModelPOJO, T> mapper) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // SBM 的 deco() 会修改源数据，每个任务单独读取原始模型
                return mapper.apply(read(resources, modelPath));
            } catch (IOException | RuntimeException e) {
                YwzjVehicle.LOGGER.error("Failed to load Bedrock model {}", modelPath, e);
                return null;
            }
        }, MODEL_EXECUTOR);
    }

    static BedrockModelPOJO read(ResourceManager resources, ResourceLocation modelPath) throws IOException {
        try (var reader = resources.getResourceOrThrow(FILES.idToFile(modelPath)).openAsReader()) {
            return GsonHelper.fromJson(GsonUtil.GSON, reader, BedrockModelPOJO.class, true);
        }
    }

}
