package org.ywzj.vehicle.resource;

import com.google.gson.JsonIOException;
import com.google.gson.JsonSyntaxException;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.InclusiveRange;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.MarkerManager;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;
import org.jetbrains.annotations.NotNull;
import org.ywzj.vehicle.YwzjVehicle;
import org.ywzj.vehicle.client.resource.vehicle.BaseDisplayPojo;
import org.ywzj.vehicle.custom.serialize.GsonUtil;
import org.ywzj.vehicle.util.GetJarResources;
import org.ywzj.vehicle.util.ResourceScanner;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public enum VehiclePackLoader implements RepositorySource {

    INSTANCE;
    private static final Marker MARKER = MarkerManager.getMarker("VehiclePackFinder");
    public PackType packType;
    private static final Path VEHICLE_PACKS_PATH = FMLPaths.GAMEDIR.get().resolve("limitless_vehicle");
    private static final Path VEHICLE_PACKS_BACKUP_PATH = FMLPaths.GAMEDIR.get().resolve("limitless_vehicle_backup");
    private static final String DEFAULT_VEHICLE_PACK_PATH = "default_vehicle";
    private List<VehiclePack> vehiclePacks;
    private List<PackIssue> issues = List.of();
    public record VehiclePack(Path path, PackMeta meta) {}
    public record PackIssue(Path path, Component reason) {}
    static {
        try {
            File folder = VEHICLE_PACKS_PATH.toFile();
            if (!folder.isDirectory()) {
                Files.createDirectories(folder.toPath());
            }
            folder = VEHICLE_PACKS_BACKUP_PATH.toFile();
            if (!folder.isDirectory()) {
                Files.createDirectories(folder.toPath());
            }
        } catch (Exception e) {
            YwzjVehicle.LOGGER.warn(MARKER, "Failed to init vehicle resource directory...", e);
        }
    }

    @Override
    public void loadPacks(@NotNull Consumer<Pack> pOnLoad) {
        for (Pack pack : vehiclePacksAsResource()) {
            pOnLoad.accept(pack);
        }
    }

    public void scanVehiclePacks() {
        checkDefaultVehiclePack();
        YwzjVehicle.LOGGER.info(MARKER, "Start scanning for vehicle packs in {}", VEHICLE_PACKS_PATH);
        issues = buildVehiclePacks(VEHICLE_PACKS_PATH);
        for (PackIssue issue : issues) {
            YwzjVehicle.LOGGER.error(MARKER, "Vehicle pack {}: {}", issue.path(), issue.reason().getString());
        }
        if (!issues.isEmpty() && packType == PackType.SERVER_DATA) {
            throw new IllegalStateException("Vehicle pack validation failed; see the errors above.");
        }
        YwzjVehicle.LOGGER.info(MARKER, "Found {} possible vehicle pack(s)", vehiclePacks.size());
    }

    private void checkDefaultVehiclePack() {
        Path defaultVehiclePackPath = VEHICLE_PACKS_PATH.resolve(DEFAULT_VEHICLE_PACK_PATH);
        Path extractedPath = null;
        try {
            PackMeta packMetaJar;
            try (InputStream streamJar = GetJarResources.readModFile("/" + DEFAULT_VEHICLE_PACK_PATH + "/vehicle_pack.meta.json")) {
                if (streamJar == null) {
                    throw new IOException("Missing bundled default vehicle pack metadata");
                }
                packMetaJar = GsonUtil.GSON.fromJson(new InputStreamReader(streamJar, StandardCharsets.UTF_8), PackMeta.class);
                if (packMetaJar == null || packMetaJar.getVersion() == null) {
                    throw new IOException("Invalid bundled default vehicle pack metadata");
                }
            }
            if (Files.isDirectory(defaultVehiclePackPath)) {
                try (InputStream streamExist = Files.newInputStream(defaultVehiclePackPath.resolve("vehicle_pack.meta.json"))) {
                    PackMeta packMetaExist = GsonUtil.GSON.fromJson(new InputStreamReader(streamExist, StandardCharsets.UTF_8), PackMeta.class);
                    if (packMetaExist != null && packMetaExist.getVersion() != null
                            && new DefaultArtifactVersion(packMetaExist.getVersion()).compareTo(new DefaultArtifactVersion(packMetaJar.getVersion())) >= 0) {
                        return;
                    }
                } catch (IOException | JsonSyntaxException | JsonIOException exception) {
                    YwzjVehicle.LOGGER.warn(MARKER, "Failed to read existing default vehicle pack metadata; backing up and restoring it", exception);
                }
            }
            // 先完整释放新包，成功后再移动旧包到备份目录，避免失败时覆盖用户资源。
            extractedPath = Files.createTempDirectory(VEHICLE_PACKS_PATH, ".default_vehicle-");
            GetJarResources.copyModDirectory("/" + DEFAULT_VEHICLE_PACK_PATH, extractedPath);
            if (Files.exists(defaultVehiclePackPath)) {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
                String timestamp = LocalDateTime.now().format(formatter);
                Files.move(defaultVehiclePackPath, VEHICLE_PACKS_BACKUP_PATH.resolve(DEFAULT_VEHICLE_PACK_PATH + "_" + timestamp));
            }
            Files.move(extractedPath, defaultVehiclePackPath);
            YwzjVehicle.LOGGER.info(MARKER, "Extracted default vehicle pack {}", packMetaJar.getVersion());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to extract default vehicle pack", exception);
        } finally {
            if (extractedPath != null && Files.exists(extractedPath)) {
                try {
                    GetJarResources.deleteFiles(extractedPath);
                } catch (IOException exception) {
                    YwzjVehicle.LOGGER.warn(MARKER, "Failed to remove temporary vehicle pack {}", extractedPath, exception);
                }
            }
        }
    }

    private List<Pack> vehiclePacksAsResource() {
        List<Pack> packs = new ArrayList<>();
        List<PackResources> extensionPacks = new ArrayList<>();
        PackResources openPrimary;
        for (VehiclePack vehiclePack : vehiclePacks) {
            PackLocationInfo locationInfo = new PackLocationInfo(vehiclePack.meta.getNamespace(), Component.empty(), PackSource.BUILT_IN, Optional.empty());
            if (Files.isDirectory(vehiclePack.path)) {
                openPrimary = (PackResources) new PathPackResources.PathResourcesSupplier(vehiclePack.path).openMetadata(locationInfo);
            } else {
                openPrimary = (PackResources) new FilePackResources.FileResourcesSupplier(vehiclePack.path).openMetadata(locationInfo);
            }
            PackResources packResources = openPrimary;
            extensionPacks.add(packResources);
            PackMetadataSection metadataSection = new PackMetadataSection(Component.translatable(vehiclePack.meta.getDescription()), new InclusiveRange<>(SharedConstants.getCurrentVersion().packVersion(packType)));
            DelegatingPackResources delegatingPackResources = new DelegatingPackResources(locationInfo, metadataSection, extensionPacks) {
                @Override
                public IoSupplier<InputStream> getRootResource(String... paths) {
                    if (paths.length == 1 && paths[0].equals("pack.png")) {
                        return packResources.getRootResource("pack.png");
                    }
                    return null;
                }
            };
            Pack pack = Pack.readMetaAndCreate(locationInfo,
                    delegatingPackResources,
                    packType,
                    new PackSelectionConfig(true, Pack.Position.BOTTOM, false));
            packs.add(pack);
        }
        return packs;
    }

    private static PackMeta readMeta(Path path) throws IOException {
        String filename = "vehicle_pack.meta.json";
        if (Files.isDirectory(path)) {
            try (var reader = Files.newBufferedReader(path.resolve(filename), StandardCharsets.UTF_8)) {
                return GsonUtil.GSON.fromJson(reader, PackMeta.class);
            }
        }
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry entry = zip.getEntry(filename);
            if (entry == null) throw new IOException("Missing " + filename);
            try (var reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                return GsonUtil.GSON.fromJson(reader, PackMeta.class);
            }
        }
    }

    private List<PackIssue> buildVehiclePacks(Path path) {
        List<VehiclePack> validPacks = new ArrayList<>();
        List<PackIssue> issues = new ArrayList<>();
        Set<String> namespaces = new HashSet<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
            for (Path entry : stream) {
                if (Files.isDirectory(entry)) {
                    if (Files.notExists(entry.resolve("vehicle_pack.meta.json"))) {
                        continue;
                    }
                } else if (!entry.toString().endsWith(".zip")) {
                    continue;
                }
                try {
                    PackMeta meta = readMeta(entry);
                    if (meta == null || meta.getNamespace() == null || meta.getNamespace().isEmpty()
                            || !Identifier.isValidNamespace(meta.getNamespace())) {
                        issues.add(new PackIssue(entry, Component.translatableWithFallback("screen.vehicle_packs.namespace", "Invalid or missing namespace in vehicle_pack.meta.json.")));
                        continue;
                    }
                    List<Component> problems = checkDependencies(meta);
                    if (!problems.isEmpty()) {
                        problems.forEach(reason -> issues.add(new PackIssue(entry, reason)));
                        continue;
                    }
                    if (!namespaces.add(meta.getNamespace())) {
                        YwzjVehicle.LOGGER.error(MARKER, "- {}, Duplicated namespace: {}", entry.getFileName(), meta.getNamespace());
                        continue;
                    }
                    validPacks.add(new VehiclePack(entry, meta));
                    YwzjVehicle.LOGGER.info(MARKER, "- {}, Main namespace: {}", entry.getFileName(), meta.getNamespace());
                } catch (IOException | JsonSyntaxException | JsonIOException | InvalidVersionSpecificationException e) {
                    YwzjVehicle.LOGGER.warn(MARKER, "Skipping unreadable vehicle pack {}", entry, e);
                }
            }
        } catch (IOException ioException) {
            YwzjVehicle.LOGGER.error(MARKER, "Failed to scan vehicle packs from {}", path, ioException);
        }
        this.vehiclePacks = validPacks;
        return List.copyOf(issues);
    }

    private static List<Component> checkDependencies(PackMeta meta) throws InvalidVersionSpecificationException {
        List<Component> problems = new ArrayList<>();
        if (meta.getDependencies() == null) {
            return problems;
        }
        for (var dependency : meta.getDependencies().entrySet()) {
            String id = dependency.getKey();
            String spec = dependency.getValue();
            if (spec == null || spec.isBlank()) {
                throw new InvalidVersionSpecificationException("Missing version for " + id);
            }
            VersionRange range = VersionRange.createFromVersionSpec(spec);
            var installed = ModList.get().getModContainerById(id).map(mod -> mod.getModInfo().getVersion());
            if (installed.isPresent() && range.containsVersion(installed.get())) continue;
            Component required = Component.literal(spec);
            if (range.getRestrictions().size() == 1) {
                var bound = range.getRestrictions().get(0);
                if (bound.getLowerBound() != null && bound.isLowerBoundInclusive() && bound.getUpperBound() == null) {
                    required = Component.translatableWithFallback("screen.vehicle_packs.minimum", "%s or newer", bound.getLowerBound().toString());
                }
            }
            problems.add(installed.isEmpty()
                    ? Component.translatableWithFallback("screen.vehicle_packs.missing", "%s is not installed. Required: %s.", id, required)
                    : Component.translatableWithFallback("screen.vehicle_packs.version", "%s: installed %s; required %s.", id, installed.get().toString(), required));
        }
        return problems;
    }

    public List<PackIssue> getIssues() {
        return issues;
    }

    public Path getPacksDirectory() {
        return VEHICLE_PACKS_PATH;
    }

    public List<VehiclePack> getVehiclePacks() {
        return vehiclePacks;
    }

    public Map<Identifier, BaseDisplayPojo> scanVehicleDisplayDefinitions() {
        List<PackResources> resources = new ArrayList<>();
        for (VehiclePack vehiclePack : vehiclePacks) {
            String namespace = vehiclePack.meta().getNamespace();
            PackLocationInfo locationInfo = new PackLocationInfo(namespace, Component.empty(), PackSource.BUILT_IN, Optional.empty());
            resources.add(Files.isDirectory(vehiclePack.path())
                    ? (PackResources) new PathPackResources.PathResourcesSupplier(vehiclePack.path()).openMetadata(locationInfo)
                    : (PackResources) new FilePackResources.FileResourcesSupplier(vehiclePack.path()).openMetadata(locationInfo));
        }
        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, resources)) {
            return ResourceScanner.scanDirectory(manager, FileToIdConverter.json("display/vehicle"),
                    GsonUtil.GSON, BaseDisplayPojo.class);
        }
    }

}
