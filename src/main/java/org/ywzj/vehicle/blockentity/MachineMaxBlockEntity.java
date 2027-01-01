package org.ywzj.vehicle.blockentity;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.TreeModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.tree.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.all.AllBlockEntities;
import org.ywzj.vehicle.client.resource.ClientAssetsManager;
import org.ywzj.vehicle.client.resource.vehicle.VehicleDisplay;
import org.ywzj.vehicle.custom.CommonAssetsManager;
import org.ywzj.vehicle.entity.vehicle.AbstractVehicle;
import org.ywzj.vehicle.recipe.VehiclePrintingRecipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class MachineMaxBlockEntity extends BlockEntity {

    public static final float PRINTING_YAW = (float) Math.toRadians(135);
    private static final ICube[] NO_CUBES = new ICube[0];
    private static final Vec3[] NO_POINTS = new Vec3[0];
    private boolean crafting;
    private boolean hasProduct;
    private List<ItemStack> materials = List.of();
    public float progress;
    public float step;
    public ResourceLocation craftingVehicleId;
    public VehicleDisplay<?, ?> vehicleDisplay;
    public TreeModelInstance printingModelInstance;
    private CompletableFuture<TreeBedrockModel> pendingPrintingModel;
    public PrintingLayout printingLayout;
    private Vec3[] printingPoints = NO_POINTS;
    public ICube[] staticPrintingCubes = NO_CUBES;
    public ICube[] visiblePrintingCubes = NO_CUBES;
    private float previousAnimationProgress;
    private float animationProgress;

    public record PrintingLayout(Vec3 origin, float scale, Vec3 meshTop, float diameter, float height) {
        public static final float BED_Y = 4.1F;
        public static final float PRINT_Y = 9.0F;
        private static final float PRINT_WIDTH = 8.75F;
        private static final float PRINT_DEPTH = 11.0F;
    }

    private record PrintingCube(ICube cube, Vec3 top) {}

    private static class PrintingBounds {

        private final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        private final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        private final Vector3f lower = new Vector3f();
        private final Vector3f upper = new Vector3f();
        private Vec3 meshTop;

        private Vec3 includeCube(ICube cube, Matrix4f transform) {
            transform.transformAab(cube.x(), cube.y(), cube.z(),
                    cube.x() + cube.width(), cube.y() + cube.height(), cube.z() + cube.depth(), lower, upper);
            min.min(lower);
            max.max(upper);

            // 沿各局部轴取更高的一端，水平轴取中点，使喷嘴落在最高的面、边或顶点上
            Vector3f top = new Vector3f(
                    topCoordinate(cube.x(), cube.width(), transform.m01()),
                    topCoordinate(cube.y(), cube.height(), transform.m11()),
                    topCoordinate(cube.z(), cube.depth(), transform.m21())
            ).mulPosition(transform);
            return new Vec3(top.x, upper.y, top.z);
        }

        private static float topCoordinate(float start, float size, float axisY) {
            if (Math.abs(axisY) < 1.0E-6F) {
                return start + size * 0.5F;
            }
            return axisY * size > 0 ? start + size : start;
        }

        private void includeMesh(PolyMesh mesh, Matrix4f transform) {
            Vector3f point = new Vector3f();
            for (PolyMesh.Triangle triangle : mesh.triangles()) {
                for (int i = 0; i < 3; i++) {
                    PolyMesh.Vertex vertex = triangle.vertex(i);
                    point.set(vertex.x(), vertex.y(), vertex.z()).mulPosition(transform);
                    min.min(point);
                    max.max(point);
                    if (meshTop == null || point.y > meshTop.y) {
                        meshTop = new Vec3(point.x, point.y, point.z);
                    }
                }
            }
        }

        private PrintingLayout build() {
            if (!min.isFinite() || !max.isFinite()) {
                return null;
            }
            Vec3 origin = new Vec3((min.x + max.x) * 0.5F, min.y, (min.z + max.z) * 0.5F);
            float width = (max.x - min.x) / PrintingLayout.PRINT_WIDTH;
            float height = (max.y - min.y) / (PrintingLayout.PRINT_Y - PrintingLayout.BED_Y);
            float depth = (max.z - min.z) / PrintingLayout.PRINT_DEPTH;
            float ratio = Math.max(height, Math.max(width, depth));
            float diameter = (float) Math.hypot(max.x - min.x, max.z - min.z);
            return new PrintingLayout(origin, ratio > 0 ? 1 / ratio : 1.0F, meshTop, diameter, max.y - min.y);
        }

    }

    public MachineMaxBlockEntity(BlockPos pos, BlockState state) {
        super(AllBlockEntities.MACHINE_MAX_BLOCK_ENTITY.get(), pos, state);
    }

    public void craft(ResourceLocation craftingVehicleId, VehiclePrintingRecipe vehiclePrintingRecipe, List<ItemStack> materials) {
        this.craftingVehicleId = craftingVehicleId;
        this.materials = materials;
        this.progress = 0;
        this.crafting = true;
        this.hasProduct = false;
        this.step = (float) 1 / vehiclePrintingRecipe.getPrintingTime();
        sync();
    }

    public void dropMaterials() {
        List<ItemStack> drops = materials;
        materials = List.of();
        for (ItemStack stack : drops) {
            Block.popResource(level, worldPosition, stack);
        }
    }

    public AbstractVehicle takeProduct() {
        if (!this.hasProduct) {
            return null;
        }
        AbstractVehicle vehicle = CommonAssetsManager.vehicleDataManager().getVehicleData()
                .get(craftingVehicleId).construct(level, Vec3.ZERO, 0, 0);
        vehicle.initData();
        this.craftingVehicleId = null;
        this.progress = 0;
        this.hasProduct = false;
        sync();
        return vehicle;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, MachineMaxBlockEntity blockEntity) {
        if (!level.isClientSide) {
            if (blockEntity.crafting) {
                blockEntity.progress = Math.min(1, blockEntity.progress + blockEntity.step);
                if (blockEntity.progress >= 1) {
                    blockEntity.crafting = false;
                    blockEntity.hasProduct = true;
                    blockEntity.materials = List.of();
                    level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.55F, 1.1F);
                }
                blockEntity.sync();
            }
        } else {
            blockEntity.tickAnimation();
            if (!blockEntity.crafting) {
                return;
            }
            // 错开相邻打印机的工作声，收尾时给完成音留出空隙
            if ((level.getGameTime() + pos.asLong()) % 14 == 0 && blockEntity.progress + blockEntity.step * 12 < 1) {
                float pitch = 1.2F + level.random.nextFloat() * 0.15F;
                level.playLocalSound(pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 0.22F, pitch, false);
            }
            if (level.random.nextFloat() < 0.2F) {
                Vec3 worldPos = pos.getCenter();
                double xOffset = (level.random.nextDouble() - 0.5D) * 0.5D;
                double zOffset = (level.random.nextDouble() - 0.5D) * 0.5D;
                level.addParticle(
                        ParticleTypes.POOF,
                        worldPos.x + xOffset, worldPos.y + 1D, worldPos.z + zOffset,
                        0.0D, 0.1D, 0.0D
                );
            }
        }
    }

    public void sync() {
        if (level != null && !level.isClientSide) {
            setChanged();
            level.sendBlockUpdated(
                    worldPosition,
                    getBlockState(),
                    getBlockState(),
                    3
            );
        }
    }

    public boolean isCrafting() {
        return crafting;
    }

    public boolean hasProduct() {
        return hasProduct;
    }

    public boolean hasPrintingPreview() {
        return crafting || hasProduct;
    }

    public Vec3 updatePrintingPreview(float partialTicks) {
        if (!hasPrintingPreview() || printingLayout == null) {
            return null;
        }
        if (printingPoints.length == 0) {
            return printingLayout.meshTop();
        }
        // 喷嘴沿相邻落点直线移动，到达时再显示对应零件
        float frameProgress = Mth.lerp(partialTicks, previousAnimationProgress, animationProgress);
        int last = printingPoints.length - 1;
        float position = Mth.clamp(frameProgress, 0, 1) * last;
        int index = (int) position;
        updateVisiblePrintingCubes(frameProgress > 0 ? index + 1 : 0);
        Vec3 from = printingPoints[index];
        return index == last ? from : from.lerp(printingPoints[index + 1], position - index);
    }

    @Override
    public void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        savePrintingState(tag);
        if (!materials.isEmpty()) {
            ListTag items = new ListTag();
            for (ItemStack stack : materials) {
                items.add(stack.save(new CompoundTag()));
            }
            tag.put("materials", items);
        }
    }

    private void savePrintingState(CompoundTag tag) {
        if (craftingVehicleId != null) {
            tag.putString("craftingVehicleId", craftingVehicleId.toString());
        }
        tag.putBoolean("crafting", crafting);
        tag.putBoolean("hasProduct", hasProduct);
        tag.putFloat("progress", progress);
        tag.putFloat("step", step);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        craftingVehicleId = tag.contains("craftingVehicleId")
                ? YwzjVehicle.resourceLocation(tag.getString("craftingVehicleId"))
                : null;
        crafting = tag.getBoolean("crafting");
        hasProduct = tag.getBoolean("hasProduct");
        progress = tag.getFloat("progress");
        step = tag.getFloat("step");
        materials = crafting && tag.contains("materials", Tag.TAG_LIST)
                ? tag.getList("materials", Tag.TAG_COMPOUND).stream().map(item -> ItemStack.of((CompoundTag) item)).toList()
                : List.of();

        if (level != null && level.isClientSide()) {
            if (hasPrintingPreview()) {
                prepareAnimation();
            } else {
                clearPrintingPreview();
            }
        }
    }

    private void tickAnimation() {
        if (!hasPrintingPreview()) {
            return;
        }
        prepareAnimation();
        previousAnimationProgress = animationProgress;
        animationProgress = hasProduct ? 1.0F : progress;
    }

    /**
     * Tree 模型与其绑定姿势实例仅由当前方块实体持有。cube 会在此处烘焙为模型空间静态几何
     */
    private void prepareAnimation() {
        var display = craftingVehicleId == null ? null : ClientAssetsManager.INSTANCE.getVehicleDisplay(craftingVehicleId).orElse(null);
        if (vehicleDisplay != display) {
            clearPrintingPreview();
            vehicleDisplay = display;
            if (display != null && display.getModelPath() != null) {
                pendingPrintingModel = ClientAssetsManager.INSTANCE.loadModel(display.getModelPath(), TreeBedrockModel::bake);
            }
        }
        if (pendingPrintingModel == null || !pendingPrintingModel.isDone()) {
            return;
        }

        TreeBedrockModel treeModel = pendingPrintingModel.join();
        pendingPrintingModel = null;
        if (treeModel == null) {
            return;
        }
        TreeModelInstance treeInstance = treeModel.createInstance();
        PrintingBounds bounds = new PrintingBounds();
        List<PrintingCube> cubes = new ArrayList<>();
        for (TreeBoneDefinition bone : treeModel.bones()) {
            Matrix4f boneTransform = treeInstance.getGlobalTransform(bone.index());
            for (ICube cube : bone.cubes()) {
                Matrix4f transform = cubeTransform(boneTransform, cube);
                ICube baked = bakeStaticCube(cube, transform);
                Vec3 top = bounds.includeCube(cube, transform.rotateLocalY(PRINTING_YAW));
                cubes.add(new PrintingCube(baked, top));
            }
            for (PolyMesh mesh : bone.polyMeshes()) {
                bounds.includeMesh(mesh, new Matrix4f(boneTransform).rotateLocalY(PRINTING_YAW));
            }
        }
        // 按顶面高度稳定排序，平台只随已打印部分的最高点下降
        cubes.sort(Comparator.comparingDouble(cube -> cube.top().y));

        printingLayout = bounds.build();
        printingModelInstance = treeInstance;
        staticPrintingCubes = new ICube[cubes.size()];
        printingPoints = new Vec3[cubes.size()];
        for (int i = 0; i < cubes.size(); i++) {
            PrintingCube part = cubes.get(i);
            staticPrintingCubes[i] = part.cube();
            printingPoints[i] = part.top();
        }
        // 网格随最后一块出现，喷嘴取两者中更高的落点
        int last = printingPoints.length - 1;
        if (last >= 0 && bounds.meshTop != null && bounds.meshTop.y > printingPoints[last].y) {
            printingPoints[last] = bounds.meshTop;
        }
        previousAnimationProgress = animationProgress = hasProduct ? 1.0F : progress;
    }

    private void updateVisiblePrintingCubes(int visibleCount) {
        if (visibleCount == visiblePrintingCubes.length) {
            return;
        }
        visiblePrintingCubes = visibleCount == 0
                ? NO_CUBES
                : visibleCount == staticPrintingCubes.length
                ? staticPrintingCubes
                : Arrays.copyOf(staticPrintingCubes, visibleCount);
    }

    public void clearPrintingPreview() {
        if (pendingPrintingModel != null) {
            pendingPrintingModel.cancel(false);
            pendingPrintingModel = null;
        }
        vehicleDisplay = null;
        printingLayout = null;
        printingModelInstance = null;
        printingPoints = NO_POINTS;
        staticPrintingCubes = NO_CUBES;
        visiblePrintingCubes = NO_CUBES;
        previousAnimationProgress = animationProgress = 0;
    }

    private static Matrix4f cubeTransform(Matrix4f boneTransform, ICube cube) {
        Matrix4f transform = new Matrix4f(boneTransform);
        if (cube.hasRotation()) {
            float[] pivot = cube.pivot();
            transform.translate(pivot[0], pivot[1], pivot[2])
                    .rotate(cube.rotation())
                    .translate(-pivot[0], -pivot[1], -pivot[2]);
        }
        return transform;
    }

    /**
     * Tree 的绑定姿势只有平移与旋转；将该刚体变换编码回 SBM 原生 cube，避免运行时骨骼变换
     */
    private static ICube bakeStaticCube(ICube cube, Matrix4f transform) {
        Quaternionf rotation = transform.getUnnormalizedRotation(new Quaternionf()).normalize();
        Vector3f offset = new Vector3f(transform.m30(), transform.m31(), transform.m32());
        new Quaternionf(rotation).invert().transform(offset);
        float x = cube.x() + offset.x;
        float y = cube.y() + offset.y;
        float z = cube.z() + offset.z;
        float[] pivot = new float[3];

        if (cube instanceof CubeBox box) {
            return new CubeBox(x, y, z, cube.width(), cube.height(), cube.depth(), cube.inflate(),
                    box.uvs(), box.uvOrder(), pivot, rotation);
        }
        if (cube instanceof CubePerFace perFace) {
            return new CubePerFace(x, y, z, cube.width(), cube.height(), cube.depth(), cube.inflate(),
                    perFace.uvs(), perFace.emptyFacesMask(), pivot, rotation);
        }
        throw new IllegalArgumentException("Unsupported Tree cube type: " + cube.getClass().getName());
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        savePrintingState(tag);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        load(tag);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket packet) {
        handleUpdateTag(packet.getTag());
    }

}
